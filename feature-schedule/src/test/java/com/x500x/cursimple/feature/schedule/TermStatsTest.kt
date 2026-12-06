package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.data.attendance.AttendanceData
import com.x500x.cursimple.core.data.attendance.AttendanceStatus
import com.x500x.cursimple.core.data.attendance.withMark
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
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
        // Leave is excluded from the rate: one attended out of two counted sessions.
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
        assertEquals(listOf("早八"), result.dayCourses.first())
        assertEquals(listOf("晚课"), result.dayCourses[1])
        assertEquals(0, result.peakWeekIndex)
        assertEquals(DayOfWeek.MONDAY, result.peakDay)
        assertEquals(listOf("早八", "晚课", "周三课"), result.courses.map { it.title })
    }
}
