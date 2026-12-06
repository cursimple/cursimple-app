package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import java.time.LocalDate

internal data class CourseDateSplit(
    val dayOfWeek: Int,
    val time: CourseTimeSlot,
    val weeks: List<Int>,
)

internal fun splitCourseDates(
    dates: List<LocalDate>,
    dateTimes: Map<Long, CourseTimeSlot>,
    defaultTime: CourseTimeSlot,
    termStart: LocalDate?,
    maxWeekCount: Int,
): List<CourseDateSplit> {
    return dates.distinct().sorted()
        .mapNotNull { date ->
            val week = courseWeekForDate(termStart, date, maxWeekCount) ?: return@mapNotNull null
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
