package com.x500x.cursimple.app.util

import androidx.annotation.StringRes
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.coursesOfDay
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberActive
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.visibleScheduleCourses
import com.x500x.cursimple.core.kernel.model.typedClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.IdentityHashMap

/** One dated course occurrence; [displaced] denotes a temporary move. */
data class CourseOccurrence(
    val date: LocalDate,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val displaced: Boolean,
    val sourceDate: LocalDate = date,
)

data class PlannedCourse(
    val course: CourseItem,
    val slotLabel: String?,
    val occurrences: List<CourseOccurrence>,
)

/** Missing configuration sets [failureReason] and leaves [courses] empty. */
data class SchedulePlan(
    val courses: List<PlannedCourse>,
    val skipped: List<IcsSkippedCourse>,
    @StringRes val failureReason: Int?,
)

private class ExportTiming(val key: String, val label: String?, val start: LocalTime?, val end: LocalTime?)

private class ExportGroup(val course: CourseItem, val slotLabel: String?) {
    val occurrences = mutableListOf<CourseOccurrence>()
}

/** Expand the term into actual dates, skipping holidays and marking moved occurrences. */
fun planScheduleOccurrences(
    termStartDate: LocalDate?,
    schedule: TermSchedule?,
    manualCourses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    defaultWeekCount: Int = 20,
    allowPartialFileExport: Boolean = false,
): SchedulePlan {
    val importedByDay: Map<Int, List<CourseItem>> = (1..7).associateWith { day ->
        schedule?.coursesOfDay(day).orEmpty().visibleScheduleCourses()
    }
    val visibleManual = manualCourses.visibleScheduleCourses()
    val planningCourses = importedByDay.values.flatten() + visibleManual

    if (termStartDate == null) {
        return SchedulePlan(emptyList(), emptyList(), R.string.ics_failure_no_term_start)
    }
    if (timingProfile == null && (!allowPartialFileExport || planningCourses.none { it.typedClock() != null })) {
        return SchedulePlan(
            courses = emptyList(),
            skipped = planningCourses.map { it.toSkipped(R.string.ics_skip_no_timing) },
            failureReason = R.string.ics_failure_no_timing,
        )
    }

    val termStartMonday = termStartDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val weekCount = (planningCourses.mapNotNull { it.weeks.maxOrNull() }.maxOrNull() ?: defaultWeekCount)
        .coerceAtLeast(1)
    val termEnd = termStartMonday.plusDays(weekCount.toLong() * 7 - 1)

    val iterationStart = overrides.fold(termStartMonday) { first, rule -> minOf(first, rule.firstTarget ?: first) }
    val iterationEnd = overrides.fold(termEnd) { last, rule -> maxOf(last, rule.lastTarget ?: last) }

    val groups = LinkedHashMap<String, ExportGroup>()
    val timings = IdentityHashMap<CourseItem, ExportTiming>()
    val skippedKeys = LinkedHashMap<String, IcsSkippedCourse>()
    val coursesByDay = (1..7).associateWith { day ->
        (importedByDay[day].orEmpty() + visibleManual.filter { it.time.dayOfWeek == day }).distinct()
    }
    fun record(course: CourseItem, date: LocalDate, source: LocalDate) {
        val timing = timings.getOrPut(course) {
            val first = timingProfile?.coveringSlot(course.time.startNode)
            val typed = course.typedClock()
            ExportTiming(
                courseKey(course), first?.label?.takeIf { it.isNotBlank() },
                typed?.first ?: first?.startLocalTimeOrNull(),
                typed?.second ?: timingProfile?.coveringSlot(course.time.endNode)?.endLocalTimeOrNull(),
            )
        }
        if (timing.start == null || timing.end == null) {
            skippedKeys.getOrPut(timing.key) {
                course.toSkipped(if (timingProfile == null) R.string.ics_skip_no_timing else R.string.ics_skip_missing_period)
            }
            return
        }
        val endDate = if (timing.end > timing.start) date else date.plusDays(1)
        val group = groups.getOrPut(timing.key) { ExportGroup(course, timing.label) }
        group.occurrences.add(CourseOccurrence(date, date.atTime(timing.start), endDate.atTime(timing.end), source != date, source))
    }

    var date = iterationStart
    while (!date.isAfter(iterationEnd)) {
        val dayResolution = resolveScheduleDay(date, overrides, holidayCalendar)
        val movedIn = coursesMovedToWithOrigin(
            date = date,
            overrides = overrides,
            courseById = { id -> planningCourses.firstOrNull { it.id == id } },
            isOriginallyActive = { course, from ->
                isTermWeekNumberActive(resolveTermWeekNumber(termStartDate, from), course.weeks)
            },
        )
        if (!dayResolution.isHoliday) {
            val sourceDay = dayResolution.sourceDate.dayOfWeek.value
            val ownDay = date.dayOfWeek.value
            val pool = if (dayResolution.makeUpNodeRange == null || sourceDay == ownDay) {
                coursesByDay[sourceDay].orEmpty()
            } else {
                (importedByDay[sourceDay].orEmpty() + importedByDay[ownDay].orEmpty() +
                    visibleManual.filter { it.time.dayOfWeek == sourceDay || it.time.dayOfWeek == ownDay }).distinct()
            }
            val sourceWeek = resolveTermWeekNumber(termStartDate, dayResolution.sourceDate)
            for (course in pool) {
                val source = dayResolution.sourceDateFor(course) ?: continue
                val week = if (source == dayResolution.sourceDate) sourceWeek else resolveTermWeekNumber(termStartDate, source)
                if (!isTermWeekNumberActive(week, course.weeks)) continue
                if (isCourseMovedAwayFrom(date, course, overrides) || isCourseTemporarilyCancelled(date, course, overrides)) continue
                record(course, date, source)
            }
        }
        for ((course, origin) in movedIn) record(course, date, origin)
        date = date.plusDays(1)
    }

    val planned = groups.values.map { PlannedCourse(it.course, it.slotLabel, it.occurrences) }
    return SchedulePlan(planned, skippedKeys.values.toList(), failureReason = null)
}

internal fun courseKey(course: CourseItem): String =
    "${course.id}|${course.time.dayOfWeek}|${course.time.startNode}|${course.time.endNode}|${course.title}"

internal fun CourseItem.toSkipped(@StringRes reason: Int): IcsSkippedCourse =
    IcsSkippedCourse(
        title = title,
        dayOfWeek = time.dayOfWeek,
        startNode = time.startNode,
        endNode = time.endNode,
        reason = reason,
    )

private fun TermTimingProfile.coveringSlot(node: Int): ClassSlotTime? =
    slotTimes.firstOrNull { it.startNode <= node && node <= it.endNode }
