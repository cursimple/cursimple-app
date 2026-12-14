package com.x500x.cursimple.app.util

import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HarmonyWidgetExportTest {
    private val monday = LocalDate.of(2026, 9, 7)
    private val zone = ZoneId.of("Asia/Shanghai")
    private val course = CourseItem(
        id = "internal-id", title = "课堂", location = "原教室", teacher = "教师",
        weeks = listOf(1), time = CourseTimeSlot(1, 1, 2),
        reminderStartTime = "08:12:30", reminderEndTime = "09:40:30",
    )

    private fun export(
        courses: List<CourseItem>,
        overrides: List<TemporaryScheduleOverride> = emptyList(),
        profile: TermTimingProfile? = null,
        imported: TermSchedule? = null,
    ) = buildHarmonyWidgetExport(monday, imported, courses, profile, overrides, HolidayCalendarSettings.NONE, zone)

    @Test fun typedTimesAndOnlyVisibleFieldsReachTheFile() {
        val result = export(listOf(course, course.copy(id = "unresolved", reminderEndTime = null)))
        val json = Json.parseToJsonElement(result.bytes.decodeToString()).jsonObject
        assertEquals(setOf("format", "lessons"), json.keys)
        assertEquals("cursimple.widget.v1", json.getValue("format").jsonPrimitive.content)
        val entry = json.getValue("lessons").jsonArray.single().jsonObject
        assertEquals(setOf("title", "location", "start", "end"), entry.keys)
        assertEquals(monday.atTime(8, 12, 30).atZone(zone).toInstant().toEpochMilli(), entry.getValue("start").jsonPrimitive.long)
        assertEquals(1, result.skippedCourses)
    }

    @Test fun movedCourseKeepsOriginRoomAndUsesNewTime() {
        val move = TemporaryScheduleOverride(
            id = "move", type = TemporaryScheduleOverrideType.MoveCourse, targetDate = "2026-09-15",
            sourceDate = monday.toString(), moveCourseId = course.id, moveToStartNode = 3, moveToEndNode = 4,
        )
        val result = export(
            listOf(course.copy(reminderStartTime = null, reminderEndTime = null, weekLocations = mapOf(1 to "研讨室"))),
            listOf(move), TermTimingProfile(monday.toString(), listOf(ClassSlotTime(3, 4, "10:00", "11:40"))),
        )
        val entry = Json.parseToJsonElement(result.bytes.decodeToString()).jsonObject.getValue("lessons").jsonArray.single().jsonObject
        assertEquals("研讨室", entry.getValue("location").jsonPrimitive.content)
        assertEquals(monday.plusDays(8).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), entry.getValue("start").jsonPrimitive.long)
    }

    @Test fun deletedAndReminderOnlyCoursesStayOutOfExport() {
        val imported = TermSchedule("private", "", listOf(DailySchedule(1, listOf(course))))
        val result = export(listOf(course.copy(hidden = true), course.copy(id = "reminder", reminderOnly = true),
            course.copy(id = "kept", title = "周一")), imported = imported)
        assertEquals(1, result.count)
        val entry = Json.parseToJsonElement(result.bytes.decodeToString()).jsonObject.getValue("lessons").jsonArray.single().jsonObject
        assertEquals("周一", entry.getValue("title").jsonPrimitive.content)
    }

    @Test fun missingTermDoesNotMakeAFile() {
        val error = assertThrows(WidgetExportError::class.java) {
            buildHarmonyWidgetExport(null, null, listOf(course), null, emptyList(), HolidayCalendarSettings.NONE, zone)
        }
        assertEquals(R.string.ics_failure_no_term_start, error.messageRes)
    }

    @Test fun androidOutputMatchesWidgetFixtureAfterHolidayAndMove() {
        val move = TemporaryScheduleOverride(
            id = "move", type = TemporaryScheduleOverrideType.MoveCourse, targetDate = "2026-09-15",
            sourceDate = monday.toString(), moveCourseId = "lab", moveToStartNode = 3, moveToEndNode = 4,
        )
        val lab = course.copy(
            id = "lab", reminderStartTime = null, reminderEndTime = null,
            weekTitles = mapOf(1 to "实验"), weekLocations = mapOf(1 to "研讨室"),
        )
        val result = buildHarmonyWidgetExport(
            monday, null, listOf(lab, course.copy(weeks = listOf(1, 2))),
            TermTimingProfile(monday.toString(), listOf(ClassSlotTime(3, 4, "10:00", "11:40"))),
            listOf(move), HolidayCalendarSettings.NONE.copy(entries = listOf(HolidayCalendarEntry("2026-09-14"))), zone,
        )
        val fixture = checkNotNull(javaClass.getResource("/harmony-widget.json")).readText().trim()
        assertEquals(fixture, result.bytes.decodeToString())
    }

    @Test fun exportedSizeLimitCountsUtf8Bytes() {
        val error = assertThrows(WidgetExportError::class.java) {
            export(listOf(course.copy(title = "课".repeat(18_000), weeks = (1..20).toList())))
        }
        assertEquals(R.string.widget_harmony_large, error.messageRes)
    }
}
