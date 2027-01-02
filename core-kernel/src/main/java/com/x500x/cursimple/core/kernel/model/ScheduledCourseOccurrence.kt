package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate
import java.time.LocalTime
import java.util.IdentityHashMap

data class ScheduledCourseOccurrence(
    val course: CourseItem,
    val date: LocalDate,
    val sourceDate: LocalDate,
    val sourceWeek: Int?,
    val start: LocalTime?,
    val end: LocalTime?,
) {
    val title: String get() = course.titleForWeek(sourceWeek)
    val location: String get() = course.locationForWeek(sourceWeek)
    val teacher: String get() = course.teacherForWeek(sourceWeek)
    val hasTime: Boolean get() = start != null && end != null
}

private val occurrenceOrder = compareBy<ScheduledCourseOccurrence> { it.start == null }
    .thenBy { it.start }.thenBy { it.course.time.startNode }.thenBy { it.course.id }

/** Reuse weekday buckets only for the lifetime of a multi-day query. */
class CourseOccurrenceIndex(
    courses: List<CourseItem>,
    private val timingProfile: TermTimingProfile?,
    private val termStartDate: LocalDate?,
    private val overrides: List<TemporaryScheduleOverride>,
    private val holidayCalendar: HolidayCalendarSettings,
) {
    private val visible = courses.visibleForOccurrences()
    private val scan = ScheduleScan(visible, overrides)
    private val needsDeduplication = overrides.any { it.type == TemporaryScheduleOverrideType.MoveCourse } ||
        run {
            val ids = HashSet<String>(visible.size)
            visible.any { !ids.add(it.id) }
        }
    private val timingCache = IdentityHashMap<CourseItem, OccurrenceClock>()
    private val seenSlots: HashSet<SeenCourseSlot>? = if (needsDeduplication) HashSet() else null

    fun on(date: LocalDate): List<ScheduledCourseOccurrence> =
        occurrences(
            date, visible, timingProfile, termStartDate, overrides, holidayCalendar,
            needsDeduplication, timingCache, scan, seenSlots,
        )

    fun resolve(date: LocalDate): ScheduleDayResolution = scan.resolve(date, holidayCalendar)
}

private data class SeenCourseSlot(val id: String, val nodes: Long)

private fun List<CourseItem>.visibleForOccurrences() =
    if (any { it.hidden || it.reminderOnly }) filterNot { it.hidden || it.reminderOnly } else this

fun scheduledCourseOccurrencesOn(
    date: LocalDate,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): List<ScheduledCourseOccurrence> {
    val visible = courses.visibleForOccurrences()
    val needsDeduplication = visible.size > 1 || overrides.any { it.type == TemporaryScheduleOverrideType.MoveCourse }
    return occurrences(
        date, visible, timingProfile, termStartDate, overrides, holidayCalendar,
        needsDeduplication, null,
    )
}

private fun occurrences(
    date: LocalDate,
    visible: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    needsDeduplication: Boolean,
    timingCache: IdentityHashMap<CourseItem, OccurrenceClock>?,
    scan: ScheduleScan? = null,
    reuseSeen: MutableSet<SeenCourseSlot>? = null,
): List<ScheduledCourseOccurrence> {
    if (visible.isEmpty()) return emptyList()
    val day = scan?.resolve(date, holidayCalendar) ?: resolveScheduleDay(date, overrides, holidayCalendar)
    if (scan != null && !scan.changesOn(date) && (day.isHoliday || day.makeUpNodeRange == null &&
            scan.coursesForWeekday(day.sourceDate.dayOfWeek.value).isEmpty())
    ) {
        return emptyList()
    }
    val seen = if (needsDeduplication) reuseSeen ?: HashSet() else null
    seen?.clear()
    val result = ArrayList<ScheduledCourseOccurrence>()
    forEachScheduledCourse(day, visible, overrides, termStartDate, false, scan) { course, source, week ->
        if (seen != null && !seen.add(SeenCourseSlot(course.id, slotKey(course.time.startNode, course.time.endNode)))) {
            return@forEachScheduledCourse
        }
        val clock = if (timingCache == null) {
            resolveOccurrenceClock(course, timingProfile)
        } else {
            timingCache[course] ?: resolveOccurrenceClock(course, timingProfile).also {
                timingCache[course] = it
            }
        }
        val valid = clock.start != null && clock.end != null && clock.start.isBefore(clock.end)
        result.add(ScheduledCourseOccurrence(
            course, date, source, week,
            clock.start.takeIf { valid }, clock.end.takeIf { valid },
        ))
    }
    if (result.isEmpty()) return emptyList()
    if (result.size > 1) result.sortWith(occurrenceOrder)
    return result
}

private data class OccurrenceClock(val start: LocalTime?, val end: LocalTime?)

private fun resolveOccurrenceClock(course: CourseItem, timingProfile: TermTimingProfile?): OccurrenceClock {
    val typed = course.typedClock()
    val startNode = course.time.startNode
    val endNode = course.time.endNode
    val profile = if (typed == null && endNode >= startNode) timingProfile else null
    val first = profile?.slotContaining(startNode)
    val last = if (startNode == endNode) first else profile?.slotContaining(endNode)
    return OccurrenceClock(
        typed?.first
            ?: first?.parsedStart ?: first?.startTime?.let(::occurrenceTime)
            ?: course.reminderStartTime?.let(::occurrenceTime),
        typed?.second
            ?: last?.parsedEnd ?: last?.endTime?.let(::occurrenceTime)
            ?: course.reminderEndTime?.let(::occurrenceTime),
    )
}

private fun occurrenceTime(raw: String): LocalTime? = runCatching { LocalTime.parse(raw.trim()) }.getOrNull()
