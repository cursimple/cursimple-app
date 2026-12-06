package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CourseDateSplittingTest {
    private val termStart = LocalDate.of(2026, 9, 7)
    private val defaultTime = CourseTimeSlot(1, 1, 2)

    @Test
    fun `dates with the same weekday and time share one course`() {
        val splits = splitCourseDates(
            dates = listOf(termStart, termStart.plusWeeks(1)),
            dateTimes = emptyMap(),
            defaultTime = defaultTime,
            termStart = termStart,
            maxWeekCount = 20,
        )

        assertEquals(listOf(CourseDateSplit(1, defaultTime, listOf(1, 2))), splits)
    }

    @Test
    fun `different times on the same weekday are kept as separate courses`() {
        val secondTime = CourseTimeSlot(1, 4, 5)
        val dates = listOf(termStart, termStart.plusWeeks(1))
        val splits = splitCourseDates(
            dates = dates,
            dateTimes = mapOf(dates[1].toEpochDay() to secondTime),
            defaultTime = defaultTime,
            termStart = termStart,
            maxWeekCount = 20,
        )

        assertEquals(
            listOf(
                CourseDateSplit(1, defaultTime, listOf(1)),
                CourseDateSplit(1, secondTime, listOf(2)),
            ),
            splits,
        )
    }

    @Test
    fun `default time follows each selected date weekday`() {
        val tuesday = termStart.plusDays(1)
        val splits = splitCourseDates(
            dates = listOf(tuesday),
            dateTimes = emptyMap(),
            defaultTime = defaultTime,
            termStart = termStart,
            maxWeekCount = 20,
        )

        assertEquals(2, splits.single().time.dayOfWeek)
    }
}
