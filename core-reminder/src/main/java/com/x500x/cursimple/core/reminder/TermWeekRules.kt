package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduleDayResolution
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.changesIndividualCoursesOn
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberStarted
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.targetDates
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private const val MAX_TERM_WEEK = 60
private val fullTermWeeks = (1..MAX_TERM_WEEK).toList()

/** Resolve a weekday within the teaching week anchored to the term's first Monday. */
/** Use the same fixed Monday anchor as resolveTermWeekNumber. */
internal fun termWeekDate(termStart: LocalDate, termWeek: Int, dayOfWeek: Int): LocalDate =
    termStart
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .plusWeeks((termWeek - 1).toLong())
        .plusDays((dayOfWeek - 1).toLong())

internal fun resolveTermWeek(termStart: LocalDate, date: LocalDate): Int =
    resolveTermWeekNumber(termStart, date)

internal fun isTermWeekStarted(termWeek: Int): Boolean = isTermWeekNumberStarted(termWeek)

internal fun CourseItem.isActiveInTermWeek(termWeek: Int): Boolean =
    isActiveInTermWeekNumber(termWeek)

internal fun CourseItem.isActiveOnSourceDate(termStart: LocalDate, sourceDate: LocalDate): Boolean =
    isActiveInTermWeek(resolveTermWeek(termStart, sourceDate))

internal fun CourseItem.termWeekNumbers(): List<Int> = weeks.ifEmpty { fullTermWeeks }

internal fun CourseItem.atWeekLocation(week: Int): CourseItem {
    val resolved = locationForWeek(week)
    return if (location == resolved) this else copy(location = resolved)
}

internal class ReminderDay(
    private val resolution: ScheduleDayResolution,
    val courses: List<CourseItem>,
    val overrides: List<TemporaryScheduleOverride>,
    val termStart: LocalDate,
    private val overrideTarget: Boolean,
) {
    val date = resolution.date
    val week = resolveTermWeek(termStart, date)
    private val sourceWeek = if (date == resolution.sourceDate) week else resolveTermWeek(termStart, resolution.sourceDate)
    val hasMoves = overrides.any { it.type == TemporaryScheduleOverrideType.MoveCourse }

    fun regularWeek(course: CourseItem): Int? {
        val source = resolution.sourceDateFor(course) ?: return null
        val activeWeek = if (source == resolution.sourceDate) sourceWeek else week
        return activeWeek.takeIf { course.isActiveInTermWeek(it) }
    }

    fun withinCourseDates(course: CourseItem): Boolean = overrideTarget || course.weeks.isNotEmpty() || week <= MAX_TERM_WEEK
}

internal fun reminderDays(
    schedule: TermSchedule,
    termStart: LocalDate,
    fromDate: LocalDate,
    throughDate: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    holidays: HolidayCalendarSettings,
    policy: ReminderDayPolicy,
): List<ReminderDay> {
    val courses = schedule.dailySchedules.flatMap { it.courses }
    if (courses.isEmpty() || throughDate < fromDate) return emptyList()
    val byDay = courses.groupBy { it.time.dayOfWeek }
    val targets = overrides.flatMapTo(hashSetOf()) { it.targetDates(fromDate, throughDate) }
    val dates = targets.toMutableSet()
    val firstWeek = resolveTermWeek(termStart, fromDate)
    val lastWeek = if (throughDate == LocalDate.MAX) Int.MAX_VALUE else resolveTermWeek(termStart, throughDate)
    for ((weekday, items) in byDay) {
        val weeks = hashSetOf<Int>()
        for (course in items) {
            for (week in course.termWeekNumbers()) {
                if (week !in firstWeek..lastWeek || !weeks.add(week)) continue
                val date = termWeekDate(termStart, week, weekday)
                if (date >= fromDate && date <= throughDate) dates.add(date)
            }
        }
    }
    return dates.sorted().mapNotNull { date ->
        val day = resolveScheduleDay(date, overrides, holidays)
        if (policy.suppresses(date, day)) return@mapNotNull null
        val changes = overrides.filter { it.changesIndividualCoursesOn(date) }
        val candidates = if (day.makeUpNodeRange != null || changes.any { it.type == TemporaryScheduleOverrideType.MoveCourse }) {
            courses
        } else byDay[day.sourceDate.dayOfWeek.value].orEmpty()
        if (candidates.isEmpty()) null else ReminderDay(day, candidates, changes, termStart, date in targets)
    }
}

internal fun courseOccurrenceDates(
    course: CourseItem,
    termStart: LocalDate,
    fromDate: LocalDate,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    dayPolicy: ReminderDayPolicy = ReminderDayPolicy(),
): List<LocalDate> {
    val regularDates = course.termWeekNumbers().map { week ->
        termWeekDate(termStart, week, course.time.dayOfWeek)
    }
    val overrideTargetDates = temporaryScheduleOverrides.flatMap { it.targetDates(fromDate) }
    return (regularDates + overrideTargetDates)
        .distinct()
        .filterNot { it.isBefore(fromDate) }
        .filter { date ->
            val day = resolveScheduleDay(date, temporaryScheduleOverrides, holidayCalendar)
            if (dayPolicy.suppresses(date, day)) return@filter false
            if (isCourseTemporarilyCancelled(date, course, temporaryScheduleOverrides)) return@filter false
            if (isCourseMovedAwayFrom(date, course, temporaryScheduleOverrides)) return@filter false
            // Moved courses retain original-day coverage; explicit workdays override holidays, manual muting does not.
            val movedHere = coursesMovedToWithOrigin(
                date = date,
                overrides = temporaryScheduleOverrides,
                courseById = { id -> course.takeIf { it.id == id } },
            ).firstOrNull()
            if (movedHere != null) {
                return@filter course.isActiveOnSourceDate(termStart, movedHere.second)
            }
            // Partial swaps resolve source dates by each course's periods.
            val courseSource = day.sourceDateFor(course) ?: return@filter false
            course.isActiveOnSourceDate(termStart, courseSource)
        }
}
