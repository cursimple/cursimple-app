package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CourseTodosTest {
    private val math = CourseItem("m", "高等数学 ", time = CourseTimeSlot(1, 1, 2))
    private fun memo(id: String, course: String?, done: Boolean = false, due: String? = null) =
        MemoNote(id, courseKey = course?.let(::memoCourseKey), courseTitle = course.orEmpty(), title = id, completed = done, dueAt = due)

    @Test
    fun onlyTheCoursesOwnNotebookIsListedOpenOnesFirstBySoonestDeadline() {
        val memos = listOf(
            memo("later", "高等数学", due = "2026-10-20T23:59"),
            memo("done", "高等数学", done = true),
            memo("soon", "高等数学", due = "2026-10-10T23:59"),
            memo("other", "大学英语"),
            memo("loose", null),
        )
        assertEquals(listOf("soon", "later", "done"), courseTodosFor(memos, math).map { it.id })
    }

    @Test
    fun cardCountsAreOpenTodosPerNotebook() {
        val counts = pendingTodoCountsByCourse(
            listOf(memo("a", "高等数学"), memo("b", "高等数学"), memo("c", "高等数学", done = true), memo("d", "大学英语"), memo("e", null)),
        )
        assertEquals(2, counts[memoCourseKey("高等数学")])
        assertEquals(1, counts[memoCourseKey("大学英语")])
        assertEquals(2, counts.size)
    }

    @Test
    fun aNewTodoLandsInTheCoursesNotebookWithAnEndOfDayDeadline() {
        val todo = newCourseTodo(math, "  交实验报告 ", LocalDate.of(2026, 10, 12), nowMillis = 42L)
        assertEquals(memoCourseKey("高等数学"), todo.courseKey)
        assertEquals("高等数学", todo.courseTitle)
        assertEquals("交实验报告", todo.title)
        assertEquals("2026-10-12T23:59", todo.dueAt)
        assertEquals(42L, todo.createdAt)
        assertTrue(todo.id.startsWith("memo-"))
        assertEquals(null, newCourseTodo(math, "读书", null).dueAt)
    }

    @Test fun nextClassHonorsTheWindowAndAnUnsortedWeekListAcrossNewYear() {
        val monday = LocalDate.of(2026, 12, 28)
        val after = monday.plusDays(3)
        val selected = math.copy(weeks = listOf(4, 2, 1, 2))
        fun next(days: Long) = nextFormalCourseDate(selected, after, emptyList(), after, emptyList(), HolidayCalendarSettings.NONE, days)
        assertEquals(null, next(0))
        assertEquals(null, next(3))
        assertEquals(monday.plusWeeks(1), next(4))
        assertEquals(null, nextFormalCourseDate(selected, after, listOf(math.copy(hidden = true)), null, emptyList(), HolidayCalendarSettings.NONE))
        val last = selected.copy(time = CourseTimeSlot(7, 1, 2), weeks = listOf(53))
        val sunday = monday.plusDays(370)
        assertEquals(sunday, nextFormalCourseDate(last, monday, listOf(last), monday, emptyList(), HolidayCalendarSettings.NONE))
        assertEquals(null, nextFormalCourseDate(last, monday, listOf(last), monday, emptyList(), HolidayCalendarSettings.NONE, 369))
    }

    @Test fun movedLessonsRequireTheSelectedPeriodsAndSkipHolidayDestinations() {
        val monday = LocalDate.of(2026, 9, 7)
        val moved = TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
            targetDate = monday.plusDays(2).toString(), sourceDate = monday.plusWeeks(1).toString(),
            moveCourseId = math.id, moveToStartNode = 1, moveToEndNode = 2)
        val selected = math.copy(weeks = listOf(2, 3))
        fun next(rule: TemporaryScheduleOverride, calendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE) =
            nextFormalCourseDate(selected, monday, listOf(math.copy(id = "other"), selected), monday, listOf(rule), calendar)
        assertEquals(monday.plusDays(2), next(moved))
        assertEquals(monday.plusWeeks(2), next(moved.copy(moveToStartNode = 3, moveToEndNode = 4)))
        assertEquals(monday.plusWeeks(2), next(moved, HolidayCalendarSettings(false, listOf(HolidayCalendarEntry(moved.targetDate)))))
    }

    @Test
    fun nextClassSkipsHolidayAndFindsTheNextFormalOccurrence() {
        val course = math.copy(reminderStartTime = "09:00", reminderEndTime = "10:00")
        val holiday = HolidayCalendarEntry("2026-10-12", name = "假期")
        val next = nextFormalCourseDate(
            selected = course,
            after = LocalDate.of(2026, 10, 5),
            courses = listOf(course),
            termStartDate = LocalDate.of(2026, 9, 7),
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings(entries = listOf(holiday)),
        )
        assertEquals(LocalDate.of(2026, 10, 19), next)
    }
}
