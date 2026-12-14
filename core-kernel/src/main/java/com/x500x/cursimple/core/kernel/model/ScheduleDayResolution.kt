package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate

/** Resolved [sourceDate] for one day; holidays suppress classes and reminders. */
data class ScheduleDayResolution(
    val date: LocalDate,
    val sourceDate: LocalDate,
    val isHoliday: Boolean,
    val holidayName: String?,
    val holidayNameRes: Int? = null,
    /** Mark make-up workdays that replace otherwise nonworking days. */
    val isMakeUpWorkday: Boolean = false,
    val makeUpNodeRange: IntRange? = null,
) {
    fun sourceDateFor(course: CourseItem): LocalDate? = resolveCourseSource(date, course, sourceDate, makeUpNodeRange)
}

/**
 * Apply manual day declarations, then explicit make-up overrides, then downloaded or bundled
 * holidays. Course cancellations do not redefine the day's holiday status.
 */
fun resolveScheduleDay(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): ScheduleDayResolution {
    val userEntry = holidayCalendar.userEntryOn(date)
    val makeUp = matchingTemporaryScheduleOverride(date, overrides)
    val effectiveEntry = when {
        userEntry != null -> userEntry
        makeUp != null -> null
        else -> holidayCalendar.syncedEntryOn(date) ?: holidayCalendar.builtInEntryOn(date)
    }
    val holiday = effectiveEntry?.kind == HolidayEntryKind.Holiday
    // Only mark workday overrides when the original day was nonworking.
    val makeUpWorkday = effectiveEntry?.kind == HolidayEntryKind.Workday &&
        date.dayOfWeek.value >= 6
    return ScheduleDayResolution(
        date = date,
        sourceDate = if (holiday) date else makeUp?.sourceDateFor(date) ?: date,
        isHoliday = holiday,
        holidayName = if (holiday) effectiveEntry?.name?.takeIf { it.isNotBlank() } else null,
        holidayNameRes = when {
            !holiday || userEntry != null -> null
            else -> builtInHolidayNameResOn(date) ?: effectiveEntry?.name?.let(::holidayNameResOfName)
        },
        isMakeUpWorkday = makeUpWorkday,
        makeUpNodeRange = if (holiday) null else makeUp?.makeUpNodeRange(),
    )
}

/**
 * Resolve source-week course coverage, moves and cancellations. [includeCancelled] supports
 * restoration UI; null [termStartDate] disables week filtering.
 */
fun coursesScheduledOn(
    date: LocalDate,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    termStartDate: LocalDate?,
    includeCancelled: Boolean = false,
): List<CourseItem> {
    val result = mutableListOf<CourseItem>()
    forEachScheduledCourse(date, courses, overrides, holidayCalendar, termStartDate, includeCancelled) { course, _ ->
        result.add(course)
    }
    result.sortWith(compareBy({ it.time.startNode }, { it.time.endNode }))
    return result
}

internal fun forEachScheduledCourse(
    date: LocalDate,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    termStartDate: LocalDate?,
    includeCancelled: Boolean,
    visit: (CourseItem, LocalDate) -> Unit,
) {
    val day = resolveScheduleDay(date, overrides, holidayCalendar)
    if (!day.isHoliday) {
        val sourceWeek = termStartDate?.let { resolveTermWeekNumber(it, day.sourceDate) }
        val ownWeek = if (day.makeUpNodeRange == null) sourceWeek else termStartDate?.let { resolveTermWeekNumber(it, date) }
        for (course in courses) {
            val source = day.sourceDateFor(course) ?: continue
            val week = if (source == day.sourceDate) sourceWeek else ownWeek
            if (week != null && !course.isActiveInTermWeekNumber(week)) continue
            if (isCourseMovedAwayFrom(date, course, overrides)) continue
            if (includeCancelled || !isCourseTemporarilyCancelled(date, course, overrides)) visit(course, source)
        }
    }
    if (overrides.isEmpty()) return
    val movedIn = coursesMovedToWithOrigin(
        date, overrides, courseById = { id -> courses.firstOrNull { it.id == id } },
        isOriginallyActive = { course, from ->
            termStartDate == null || course.isActiveInTermWeekNumber(resolveTermWeekNumber(termStartDate, from))
        },
    )
    for ((course, from) in movedIn) {
        if (includeCancelled || !isCourseTemporarilyCancelled(date, course, overrides)) visit(course, from)
    }
}
