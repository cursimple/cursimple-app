package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.data.attendance.AttendanceData
import com.x500x.cursimple.core.data.attendance.AttendanceStatus
import com.x500x.cursimple.core.data.attendance.withMark
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.DayOfWeek

class TermStatsTest {
    // Term starts on a Monday, so week 1 is that week.
    private val termStart = LocalDate.of(2026, 9, 14)
    private fun course(id: String, title: String, day: Int, weeks: List<Int>) =
        CourseItem(id, title, weeks = weeks, time = CourseTimeSlot(day, 1, 2))

    private fun stats(courses: List<CourseItem>, today: LocalDate, lastWeek: Int = 3, attendance: AttendanceData = AttendanceData()) =
        computeTermStats(courses, termStart, today, lastWeek, emptyList(), HolidayCalendarSettings.NONE, attendance)!!

    @Test
    fun aWeeklyCourseCountsOncePerTeachingWeek() {
        val s = stats(listOf(course("m", "高等数学", 1, listOf(1, 2, 3))), today = LocalDate.of(2026, 12, 31))
        assertEquals(3, s.totalSessions)
        assertEquals(listOf(1, 1, 1), s.perWeek)
        assertEquals(3, s.doneSessions)
    }

    @Test
    fun onlySessionsUpToTodayCountAsDone() {
        // Today is the Tuesday of week 2: week 1's Monday and Tuesday and week 2's Monday are done.
        val s = stats(listOf(course("m", "高等数学", 1, listOf(1, 2, 3))), today = LocalDate.of(2026, 9, 22))
        assertEquals(3, s.totalSessions)
        assertEquals(2, s.doneSessions)
    }

    @Test
    fun coursesWithTheSameNameAreGroupedAndSortedByTotal() {
        val s = stats(
            listOf(
                course("a", "大学英语", 2, listOf(1, 2, 3)),
                course("b", "高等数学", 1, listOf(1)),
                course("c", "高等数学", 3, listOf(1)),
            ),
            today = LocalDate.of(2026, 12, 31),
        )
        assertEquals(listOf("大学英语", "高等数学"), s.courses.map { it.title })
        assertEquals(3, s.courses.first().total)
        assertEquals(2, s.courses.last().total)
    }

    @Test
    fun courseProgressFillsOnlyWithItsOwnDoneSessions() {
        assertEquals(0f, CourseTermStat("未开始", total = 8, done = 0).progressFraction(), 0f)
        assertEquals(0.5f, CourseTermStat("一半", total = 8, done = 4).progressFraction(), 0.0001f)
        assertEquals(1f, CourseTermStat("已完成", total = 8, done = 8).progressFraction(), 0f)
        assertEquals(0f, CourseTermStat("无节次", total = 0, done = 0).progressFraction(), 0f)
    }

    @Test
    fun courseBarTracksOwnProgressNotTheBiggestCourse() {
        // Today is Monday of week 4: English has 3 of its 6 sessions done; the small course has none done yet.
        val s = stats(
            listOf(
                course("a", "大学英语", 2, listOf(1, 2, 3, 4, 5, 6)),
                course("b", "高等数学", 1, listOf(9, 10)),
            ),
            today = LocalDate.of(2026, 10, 5),
            lastWeek = 10,
        )
        val english = s.courses.single { it.title == "大学英语" }
        val math = s.courses.single { it.title == "高等数学" }
        assertEquals(3, english.done)
        assertEquals(0, math.done)
        assertEquals(0.5f, english.progressFraction(), 0.0001f)
        assertEquals(0f, math.progressFraction(), 0f)
    }

    @Test
    fun attendanceCountsAndRateIgnoreUnmarkedSessions() {
        val marks = AttendanceData()
            .withMark("高等数学", "2026-09-14", AttendanceStatus.Present, 1)
            .withMark("高等数学", "2026-09-21", AttendanceStatus.Absent, 1)
            .withMark("高等数学", "2026-09-28", AttendanceStatus.Leave, 1)
        val s = stats(listOf(course("m", "高等数学", 1, listOf(1, 2, 3))), today = LocalDate.of(2026, 12, 31), attendance = marks)
        assertEquals(1, s.attended)
        assertEquals(1, s.missed)
        assertEquals(1, s.leave)
        // The denominator is all marked sessions, including leave.
        assertEquals(1.0 / 3, s.attendanceRate!!, 0.0001)
    }

    @Test
    fun nothingMarkedMeansNoAttendanceRate() {
        val s = stats(listOf(course("m", "高等数学", 1, listOf(1))), today = LocalDate.of(2026, 12, 31))
        assertNull(s.attendanceRate)
    }

    @Test
    fun noTermStartMeansNoStatistics() {
        assertNull(computeTermStats(emptyList(), null, LocalDate.of(2026, 9, 14), 3, emptyList(), HolidayCalendarSettings.NONE, AttendanceData()))
    }

    @Test
    fun theLastWeekIsTheLatestCourseWeekPlusExtraBlankWeeks() {
        val courses = listOf(course("m", "高等数学", 1, listOf(1, 16)))
        assertEquals(18, termLastWeek(courses, extraWeeks = 2, minimum = 1))
        assertEquals(16, termLastWeek(courses, extraWeeks = 0, minimum = 1))
    }

    @Test fun weekSelectionIsolatesSessionsPeriodsDatesAndAttendance() {
        val calculus = course("a", "Math", 1, listOf(1, 3))
        val marks = AttendanceData()
            .withMark("math", "2026-09-14", AttendanceStatus.Present, 1)
            .withMark("math", "2026-09-28", AttendanceStatus.Absent, 2)
            .withMark("math", "2026-09-21", AttendanceStatus.Absent, 3)
            .withMark("another term", "2026-09-14", AttendanceStatus.Absent, 4)
        val term = stats(listOf(calculus, calculus.copy(id = "b", time = CourseTimeSlot(1, 3, 5)),
            course("c", "Art", 7, listOf(3))), termStart.plusDays(22), attendance = marks)
        val week = term.forWeek(1)
        assertEquals(2, week.totalSessions)
        assertEquals(5, week.totalPeriods)
        assertEquals(1, week.classDays)
        assertEquals(1, week.attended)
        assertEquals(0, week.missed)
        assertEquals(1, term.missed)
        assertEquals(0, term.forWeek(2).totalSessions)
        assertNull(term.forWeek(2).peakDay)
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 1), term.forWeek(3).perDay)
        assertEquals("Art", term.forWeek(3).filterBy(ClassFilter.Weekend).courses.single().title)
        assertEquals(2, term.forWeek(3).classDays)
    }

    @Test fun actualTimeWinsOverPeriodAndProgressWaitsForTheEnd() {
        val periods = TermTimingProfile(termStart.toString(), listOf(
            ClassSlotTime(1, 2, "08:50", "09:55"), ClassSlotTime(7, 8, "15:00", "16:30"),
        ))
        val classes = listOf(course("a", "Morning", 1, listOf(1)),
            course("b", "After lunch", 1, listOf(1)).copy(time = CourseTimeSlot(1, 7, 8)),
            course("c", "Studio", 1, listOf(1)).copy(reminderStartTime = "18:00", reminderEndTime = "20:00"),
            course("d", "Not early", 1, listOf(1)).copy(reminderStartTime = "09:00", reminderEndTime = "09:56"))
        val s = computeTermStats(classes, termStart, termStart, 1, emptyList(), HolidayCalendarSettings.NONE,
            AttendanceData(), periods, LocalTime.of(9, 55))!!
        assertEquals(1, s.doneSessions)
        assertEquals("Morning", s.filterBy(ClassFilter.Early).courses.single().title)
        assertEquals("Studio", s.filterBy(ClassFilter.Evening).courses.single().title)
        assertEquals(listOf(1), s.filterBy(ClassFilter.Evening).perWeek)
    }

    @Test fun movedLessonUsesSourceWeekValuesButActualDateForDistribution() {
        val original = course("a", "Math", 1, listOf(1, 2, 3)).copy(weekTitles = mapOf(1 to "Lab"),
            weekLocations = mapOf(1 to "A12"), weekTeachers = mapOf(1 to "Lin"))
        val overrides = listOf(
            TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
                targetDate = "2026-09-26", sourceDate = "2026-09-14", moveCourseId = "a", moveToStartNode = 7, moveToEndNode = 9),
            TemporaryScheduleOverride("cancel", TemporaryScheduleOverrideType.CancelCourse,
                targetDate = "2026-09-28", cancelCourseId = "a", cancelStartNode = 1, cancelEndNode = 2),
        )
        val s = computeTermStats(listOf(original, original, original.copy(id = "x", hidden = true),
            original.copy(id = "y", reminderOnly = true)), termStart, termStart.plusDays(18), 3, overrides,
            HolidayCalendarSettings(false, listOf(HolidayCalendarEntry("2026-09-21"))),
            AttendanceData().withMark("math", "2026-09-26", AttendanceStatus.Present, 1))!!
        assertEquals(listOf(0, 1, 0), s.perWeek)
        val moved = s.forWeek(2).filterBy(ClassFilter.Evening)
        assertEquals("Lab", moved.courses.single().title)
        assertEquals(0, s.earlyMorningSessions)
        assertEquals(1, moved.weekendSessions)
        assertEquals(3, moved.totalPeriods)
        assertEquals(DayOfWeek.SATURDAY, moved.peakDay)
        assertEquals("Lin", moved.sessions.single().occurrence.teacher)
        assertEquals("A12", moved.sessions.single().occurrence.location)
        assertEquals(1, moved.attended)
    }

    @Test fun explicitShortTermsDoNotGrowWhenARecurringClassHasNoWeekRestriction() {
        val courses = listOf(course("a", "History", 1, listOf(2, 8)), course("b", "Art", 4, emptyList()))
        assertEquals(10, termLastWeek(courses, extraWeeks = 2, minimum = 20))
        assertEquals(20, termLastWeek(courses.drop(1), extraWeeks = 0, minimum = 20))
        assertEquals(520, termLastWeek(courses, extraWeeks = Int.MAX_VALUE, minimum = 20))
    }

    @Test
    fun extendedStatsCountEarlyMorningEveningDailyLoadAndPeaks() {
        val courses = listOf(
            CourseItem("early", "早八", weeks = listOf(1, 2), time = CourseTimeSlot(1, 1, 2)),
            CourseItem("evening", "晚课", weeks = listOf(1, 2), time = CourseTimeSlot(2, 7, 8)),
            CourseItem("busy", "周三课", weeks = listOf(1), time = CourseTimeSlot(3, 3, 4)),
        )
        val result = stats(courses, today = LocalDate.of(2026, 12, 31), lastWeek = 2)
        assertEquals(5, result.totalSessions)
        assertEquals(2, result.earlyMorningSessions)
        assertEquals(2, result.eveningSessions)
        assertEquals(listOf(2, 2, 1, 0, 0, 0, 0), result.perDay)
        assertEquals(listOf("早八"), result.filterBy(ClassFilter.Early).courses.map { it.title })
        assertEquals(listOf("晚课"), result.filterBy(ClassFilter.Evening).courses.map { it.title })
        assertEquals(0, result.peakWeekIndex)
        assertEquals(DayOfWeek.MONDAY, result.peakDay)
        assertEquals(listOf("早八", "晚课", "周三课"), result.courses.map { it.title })
    }
}
