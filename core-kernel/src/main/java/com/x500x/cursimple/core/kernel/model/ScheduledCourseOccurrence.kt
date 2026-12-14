package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate
import java.time.LocalTime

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

fun scheduledCourseOccurrencesOn(
    date: LocalDate,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): List<ScheduledCourseOccurrence> {
    val visible = if (courses.any { it.hidden || it.reminderOnly }) courses.filterNot { it.hidden || it.reminderOnly } else courses
    val seen = hashSetOf<Triple<String, Int, Int>>()
    return buildList {
        forEachScheduledCourse(date, visible, overrides, holidayCalendar, termStartDate, false) { course, source ->
            if (!seen.add(Triple(course.id, course.time.startNode, course.time.endNode))) return@forEachScheduledCourse
            val typed = course.typedClock()
            val slots = if (typed == null && course.time.endNode >= course.time.startNode) timingProfile?.orderedSlots else null
            val first = slots?.firstOrNull { course.time.startNode in it.value.startNode..it.value.endNode }?.value
            val last = if (course.time.startNode == course.time.endNode) first else
                slots?.firstOrNull { course.time.endNode in it.value.startNode..it.value.endNode }?.value
            val start = typed?.first
                ?: first?.parsedStart ?: first?.startTime?.let(::occurrenceTime)
                ?: course.reminderStartTime?.let(::occurrenceTime)
            val end = typed?.second
                ?: last?.parsedEnd ?: last?.endTime?.let(::occurrenceTime)
                ?: course.reminderEndTime?.let(::occurrenceTime)
            val valid = start != null && end != null && start.isBefore(end)
            add(ScheduledCourseOccurrence(
                course, date, source, termStartDate?.let { resolveTermWeekNumber(it, source) },
                start.takeIf { valid }, end.takeIf { valid },
            ))
        }
        sortWith(occurrenceOrder)
    }
}

private fun occurrenceTime(raw: String): LocalTime? = runCatching { LocalTime.parse(raw.trim()) }.getOrNull()
