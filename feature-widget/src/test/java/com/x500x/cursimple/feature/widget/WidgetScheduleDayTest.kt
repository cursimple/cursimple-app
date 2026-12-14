package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.builtInHolidayNameResOn
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.HolidayEntryKind
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetScheduleDayTest {
    @Test fun dailyIndexDeduplicatesExactCopiesButKeepsSameIdAndWeekFields() {
        val start = LocalDate.of(2026, 9, 7)
        val first = CourseItem("lab", "Class", weekTitles = mapOf(2 to "Seminar"), time = CourseTimeSlot(1, 1, 2))
        val second = first.copy(time = CourseTimeSlot(1, 3, 4))
        val index = WidgetCourseIndex(listOf(second, first, second.copy(), first.copy()))
        fun read(offset: Long) = resolveWidgetScheduleDay(start.plusWeeks(offset), start, emptyList(), HolidayCalendarSettings.NONE, index).courses
        assertEquals(listOf(first, second), read(0))
        assertEquals(listOf("Seminar", "Seminar"), read(1).map { it.title })
        assertEquals(listOf(first, second), read(2))
    }

    private val termStart = LocalDate.of(2026, 9, 7)

    private val nationalDay = LocalDate.of(2026, 10, 1)
    private val monday = LocalDate.of(2026, 9, 28)

    @Test fun `week locations and teachers remain tied to each course after a move`() {
        val course = CourseItem("lab", "Lab", teacher = "Teacher A", location = "Default room",
            weekLocations = mapOf(4 to "Lab 204", 5 to "Lab 305"), weekTeachers = mapOf(4 to "Teacher 4", 5 to "Teacher 5"),
            weeks = listOf(4, 5), time = CourseTimeSlot(1, 1, 2))
        val source = LocalDate.of(2026, 9, 28)
        val target = source.plusWeeks(1).plusDays(1)
        fun read(date: LocalDate, overrides: List<TemporaryScheduleOverride>) = resolveWidgetScheduleDay(
            date, termStart, overrides, HolidayCalendarSettings.NONE, WidgetCourseIndex(listOf(course)),
        )
        assertEquals("Lab 204", read(source, emptyList()).courses.single().location)
        assertEquals("Lab 305", read(source.plusWeeks(1), emptyList()).courses.single().location)
        assertEquals("Teacher 4", read(source, emptyList()).courses.single().teacher)
        assertEquals("Teacher 5", read(source.plusWeeks(1), emptyList()).courses.single().teacher)
        val moved = read(target, listOf(TemporaryScheduleOverride(id = "move", type = TemporaryScheduleOverrideType.MoveCourse,
            targetDate = target.toString(), sourceDate = source.toString(), moveCourseId = course.id, moveToStartNode = 3, moveToEndNode = 4))).courses.single()
        assertEquals("Lab 204", moved.location)
        assertEquals("Teacher 4", moved.teacher)
        assertEquals("Teacher A", course.teacher)
        assertEquals("Default room", course.location)
    }

    @Test
    fun `a built-in holiday keeps the courses, marks them and names the day`() {
        val day = resolveDay(nationalDay, holidayCalendar = HolidayCalendarSettings())

        assertTrue(day.onHoliday)
        assertTrue(day.courses.isNotEmpty())
        assertEquals(
            WidgetHolidayLabel.BuiltIn(builtInHolidayNameResOn(nationalDay)!!),
            day.holidayLabel,
        )
        assertEquals(nationalDay, day.sourceDate)
    }

    @Test
    fun `a make-up override on a holiday still takes the source day's courses`() {
        val day = resolveDay(
            nationalDay,
            holidayCalendar = HolidayCalendarSettings(),
            overrides = listOf(
                TemporaryScheduleOverride(
                    id = "makeup",
                    type = TemporaryScheduleOverrideType.MakeUp,
                    targetDate = nationalDay.toString(),
                    sourceDate = monday.toString(),
                ),
            ),
        )

        assertFalse(day.onHoliday)
        assertEquals(monday, day.sourceDate)
    }

    @Test
    fun `a user written holiday keeps the name the user typed`() {
        val day = resolveDay(
            nationalDay,
            holidayCalendar = HolidayCalendarSettings(
                entries = listOf(
                    HolidayCalendarEntry(nationalDay.toString(), HolidayEntryKind.Holiday, "校庆"),
                ),
            ),
        )

        assertEquals(WidgetHolidayLabel.Named("校庆"), day.holidayLabel)
    }

    @Test
    fun `an ordinary day still lists its courses`() {
        val day = resolveDay(monday, holidayCalendar = HolidayCalendarSettings())

        assertEquals(listOf("周1-1", "周1-2"), day.courses.map { it.id })
        assertNull(day.holidayLabel)
    }

    @Test
    fun `switching the built-in calendar off keeps the holiday courses`() {
        val day = resolveDay(nationalDay, holidayCalendar = HolidayCalendarSettings.NONE)

        assertTrue(day.courses.isNotEmpty())
        assertNull(day.holidayLabel)
    }

    @Test
    fun `a user workday entry overrides the built-in holiday`() {
        val day = resolveDay(
            nationalDay,
            holidayCalendar = HolidayCalendarSettings(
                entries = listOf(
                    HolidayCalendarEntry(nationalDay.toString(), HolidayEntryKind.Workday, "调休上课"),
                ),
            ),
        )

        assertTrue(day.courses.isNotEmpty())
        assertNull(day.holidayLabel)
    }

    @Test
    fun `a make-up override on a built-in holiday brings the source day courses back`() {
        val day = resolveDay(
            nationalDay,
            holidayCalendar = HolidayCalendarSettings(),
            overrides = listOf(
                TemporaryScheduleOverride(
                    id = "makeup",
                    type = TemporaryScheduleOverrideType.MakeUp,
                    targetDate = nationalDay.toString(),
                    sourceDate = monday.toString(),
                ),
            ),
        )

        assertEquals(monday, day.sourceDate)
        assertEquals(listOf("周1-1", "周1-2"), day.courses.map { it.id })
        assertNull(day.holidayLabel)
    }

    @Test
    fun `a user holiday entry wins over a make-up override`() {
        val day = resolveDay(
            nationalDay,
            holidayCalendar = HolidayCalendarSettings(
                entries = listOf(
                    HolidayCalendarEntry(nationalDay.toString(), HolidayEntryKind.Holiday, "校庆"),
                ),
            ),
            overrides = listOf(
                TemporaryScheduleOverride(
                    id = "makeup",
                    type = TemporaryScheduleOverrideType.MakeUp,
                    targetDate = nationalDay.toString(),
                    sourceDate = monday.toString(),
                ),
            ),
        )

        assertTrue(day.onHoliday)
        assertTrue(day.courses.isNotEmpty())
        assertEquals(WidgetHolidayLabel.Named("校庆"), day.holidayLabel)
        assertEquals(nationalDay, day.sourceDate)
    }

    @Test
    fun `an unnamed holiday falls back to a generic label`() {
        val day = resolveDay(
            monday,
            holidayCalendar = HolidayCalendarSettings(
                entries = listOf(HolidayCalendarEntry(monday.toString(), HolidayEntryKind.Holiday, "")),
            ),
        )

        assertEquals(WidgetHolidayLabel.Unnamed, day.holidayLabel)
    }

    private fun resolveDay(
        targetDate: LocalDate,
        holidayCalendar: HolidayCalendarSettings,
        overrides: List<TemporaryScheduleOverride> = emptyList(),
    ): WidgetScheduleDay = resolveWidgetScheduleDay(
        targetDate = targetDate,
        termStart = termStart,
        temporaryScheduleOverrides = overrides,
        holidayCalendar = holidayCalendar,
        courseIndex = WidgetCourseIndex((1..7).flatMap { dayOfWeek ->
            listOf(
                course("周$dayOfWeek-1", dayOfWeek, startNode = 1, endNode = 2),
                course("周$dayOfWeek-2", dayOfWeek, startNode = 3, endNode = 4),
            )
        }),
    )

    private fun course(id: String, dayOfWeek: Int, startNode: Int, endNode: Int): CourseItem =
        CourseItem(
            id = id,
            title = id,
            time = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = endNode),
        )
}
