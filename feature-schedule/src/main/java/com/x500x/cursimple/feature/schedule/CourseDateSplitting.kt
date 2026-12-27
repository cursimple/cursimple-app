package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import java.time.LocalDate

internal data class CourseDateSplit(
    val dayOfWeek: Int,
    val time: CourseTimeSlot,
    val weeks: List<Int>,
)

internal fun recurringCourseTimings(
    days: List<Int>,
    defaultTime: CourseTimeSlot,
    weeks: List<Int>?,
): List<CourseDateSplit> {
    // An empty stored list means every week. Only null indicates an incomplete range.
    if (weeks == null) return emptyList()
    return days.sorted().map { day -> CourseDateSplit(day, defaultTime.copy(dayOfWeek = day), weeks) }
}

internal fun List<CourseDateSplit>.dateWeeks(): List<Int>? =
    flatMap { it.weeks }.distinct().sorted().takeIf { it.isNotEmpty() }

internal fun splitCourseDates(
    dates: List<LocalDate>,
    dateTimes: Map<Long, CourseTimeSlot>,
    defaultTime: CourseTimeSlot,
    termStart: LocalDate?,
    maxWeekCount: Int,
): List<CourseDateSplit> {
    return dates.distinct().sorted()
        .map { date ->
            // A temporarily invalid selection must not leave a partial batch available to save.
            val week = courseWeekForDate(termStart, date, maxWeekCount) ?: return emptyList()
            val time = (dateTimes[date.toEpochDay()] ?: defaultTime)
                .copy(dayOfWeek = date.dayOfWeek.value)
            date.dayOfWeek.value to time to week
        }
        .groupBy { (dayAndTime, _) -> dayAndTime }
        .map { (dayAndTime, occurrences) ->
            CourseDateSplit(
                dayOfWeek = dayAndTime.first,
                time = dayAndTime.second,
                weeks = occurrences.map { it.second }.distinct().sorted(),
            )
        }
        .sortedWith(compareBy({ it.dayOfWeek }, { it.time.startNode }, { it.time.endNode }))
}
