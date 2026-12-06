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

fun scheduledCourseOccurrencesOn(
    date: LocalDate,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): List<ScheduledCourseOccurrence> {
    val visible = courses.filterNot { it.hidden || it.reminderOnly }
    val coursesById = visible.distinctBy { it.id }.associateBy { it.id }
    val day = resolveScheduleDay(date, overrides, holidayCalendar)
    val movedSources = coursesMovedToWithOrigin(
        date, overrides, courseById = coursesById::get,
        isOriginallyActive = { course, from -> termStartDate == null || course.isActiveInTermWeekNumber(resolveTermWeekNumber(termStartDate, from)) },
    ).associate { it.first.id to it.second }
    return coursesScheduledOn(date, visible, overrides, holidayCalendar, termStartDate)
        .distinctBy { Triple(it.id, it.time.startNode, it.time.endNode) }
        .map { course ->
            val source = movedSources[course.id]
                ?: temporaryScheduleCourseSourceDate(date, course, day.sourceDate, overrides) ?: date
            val slots = timingProfile?.slotsCovering(course.time.startNode, course.time.endNode).orEmpty()
            val typed = course.typedClock()
            val start = typed?.first
                ?: slots.firstOrNull { course.time.startNode in it.value.startNode..it.value.endNode }?.value?.startTime?.let(::occurrenceTime)
                ?: course.reminderStartTime?.let(::occurrenceTime)
            val end = typed?.second
                ?: slots.firstOrNull { course.time.endNode in it.value.startNode..it.value.endNode }?.value?.endTime?.let(::occurrenceTime)
                ?: course.reminderEndTime?.let(::occurrenceTime)
            val valid = start != null && end != null && start.isBefore(end)
            ScheduledCourseOccurrence(
                course, date, source, termStartDate?.let { resolveTermWeekNumber(it, source) },
                start.takeIf { valid }, end.takeIf { valid },
            )
        }.sortedWith(compareBy<ScheduledCourseOccurrence> { it.start == null }.thenBy { it.start }.thenBy { it.course.time.startNode }.thenBy { it.course.id })
}

private fun occurrenceTime(raw: String): LocalTime? = runCatching { LocalTime.parse(raw.trim()) }.getOrNull()
