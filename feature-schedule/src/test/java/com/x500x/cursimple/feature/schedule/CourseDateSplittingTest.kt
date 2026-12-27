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
    fun `out of order dates scope weekly teachers and rooms to each time without losing the draft`() {
        val weekTwo = termStart.plusWeeks(1)
        val weekThree = termStart.plusWeeks(2)
        val otherTime = CourseTimeSlot(1, 4, 5)
        val times = mapOf(weekTwo.toEpochDay() to otherTime)
        val dates = listOf(weekThree, weekTwo, termStart)
        val teachers = mapOf(3 to "Teacher C", 2 to "Teacher B", 4 to "Later")
        val rooms = mapOf(2 to "Room B", 1 to "Room A")
        val invalid = splitCourseDates(dates, times, defaultTime, termStart, maxWeekCount = 2)
        assertEquals(emptyList<CourseDateSplit>(), invalid)
        assertEquals(null, invalid.dateWeeks())

        val splits = splitCourseDates(dates, times, defaultTime, termStart, maxWeekCount = 3)
        assertEquals(listOf(1, 2, 3), splits.dateWeeks())
        assertEquals(listOf(defaultTime, otherTime), splits.map { it.time })
        for (order in listOf(splits, splits.reversed())) {
            assertEquals(
                mapOf(defaultTime to mapOf(3 to "Teacher C"), otherTime to mapOf(2 to "Teacher B")),
                order.associate { it.time to teachers.selectedWeekValues(it.weeks) },
            )
            assertEquals(
                mapOf(defaultTime to mapOf(1 to "Room A"), otherTime to mapOf(2 to "Room B")),
                order.associate { it.time to rooms.selectedWeekValues(it.weeks) },
            )
        }
    }

    @Test
    fun `invalid ranges produce no timings while a stored all-week course keeps its overrides`() {
        val days = listOf(5, 2)
        assertEquals(emptyList<CourseDateSplit>(), recurringCourseTimings(days, defaultTime, null))
        val allWeeks = recurringCourseTimings(days, defaultTime, emptyList())
        assertEquals(listOf(2, 5), allWeeks.map { it.time.dayOfWeek })
        val teachers = mapOf(3 to "Teacher C")
        allWeeks.forEach { assertEquals(teachers, teachers.selectedWeekValues(it.weeks)) }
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
