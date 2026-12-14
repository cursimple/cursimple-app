package com.x500x.cursimple.app.util

import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.titleForWeek
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId

@Serializable
private data class WidgetLesson(val title: String, val location: String, val start: Long, val end: Long)

@Serializable
private data class WidgetFile(val format: String, val lessons: List<WidgetLesson>)

internal data class HarmonyWidgetExport(
    val bytes: ByteArray,
    val count: Int,
    val skippedCourses: Int,
)

internal fun buildHarmonyWidgetExport(
    termStart: LocalDate?,
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    timing: TermTimingProfile?,
    overrides: List<TemporaryScheduleOverride>,
    holidays: HolidayCalendarSettings,
    zone: ZoneId,
): HarmonyWidgetExport {
    if (termStart == null) throw WidgetExportError(R.string.ics_failure_no_term_start)
    val plan = planScheduleOccurrences(
        termStart, null, schedule.allCoursesWith(manualCourses).filterNot { it.hidden }, timing,
        overrides, holidays, allowPartialFileExport = true,
    )
    plan.failureReason?.let { throw WidgetExportError(it) }
    val lessons = mutableListOf<WidgetLesson>()
    for (group in plan.courses) {
        for (meeting in group.occurrences) {
            val week = resolveTermWeekNumber(termStart, meeting.sourceDate)
            val lesson = WidgetLesson(
                group.course.titleForWeek(week).trim(),
                group.course.locationForWeek(week).trim(),
                meeting.start.atZone(zone).toInstant().toEpochMilli(),
                meeting.end.atZone(zone).toInstant().toEpochMilli(),
            )
            if (lesson.title.isEmpty() || lesson.end <= lesson.start) throw WidgetExportError(R.string.main_export_failed)
            lessons.add(lesson)
        }
    }
    if (lessons.isEmpty()) throw WidgetExportError(R.string.ics_no_exportable_courses)
    lessons.sortBy { it.start }
    val bytes = Json.encodeToString(WidgetFile("cursimple.widget.v1", lessons)).encodeToByteArray()
    if (bytes.size > 1024 * 1024) throw WidgetExportError(R.string.widget_harmony_large)
    return HarmonyWidgetExport(bytes, lessons.size, plan.skipped.size)
}

internal class WidgetExportError(val messageRes: Int) : IllegalArgumentException()
