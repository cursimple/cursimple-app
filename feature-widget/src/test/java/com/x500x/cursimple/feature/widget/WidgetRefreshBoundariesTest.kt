package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class WidgetRefreshBoundariesTest {
    private val day = LocalDate.of(2026, 9, 7)
    private val zone = ZoneId.of("Asia/Taipei")
    private fun clock(time: String) = WidgetClock(day.atTime(LocalTime.parse(time)).atZone(zone))
    private fun at(time: String) = clock(time).nowMillis
    private val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    private val row = NextCourseRow(
        id = "course", title = "高数", label = "", period = "", time = "", sub = "",
        isFocus = true, isPast = false, startAt = day.atTime(8, 0), endAt = day.atTime(9, 40),
    )

    @Test fun emptyDayOnlyNeedsMidnight() {
        assertEquals(midnight, clock("08:00").nextRefresh {})
        assertEquals(midnight, clock("16:00").nextRefresh { nextCourse(row) })
    }

    @Test fun noRealAlarmWhenUsingSimulatedTime() {
        val fixed = WidgetClock(day.atStartOfDay(zone), simulated = true)
        assertNull(fixed.nextRefresh { nextCourse(row) })
    }

    @Test fun oneCourseHasOnlyThreeStateTransitions() {
        val changes = listOf("00:00", "07:30", "08:00", "09:40")
        changes.zipWithNext { now, expected ->
            assertEquals(at(expected), clock(now).nextRefresh { nextCourse(row) })
        }
        assertEquals(midnight, clock(changes.last()).nextRefresh { nextCourse(row) })
    }

    @Test fun countdownAppearsAtTenHoursOnlyForTheFocusedCourse() {
        val evening = row.copy(startAt = day.atTime(20, 0), endAt = day.atTime(21, 0))
        assertEquals(at("10:00"), clock("09:00").nextRefresh { nextCourse(evening) })
        assertEquals(at("19:30"), clock("09:00").nextRefresh { nextCourse(evening.copy(isFocus = false)) })
    }

    @Test fun capsuleOnlyNeedsWarningStartAndEndOfSelectedCourse() {
        val changes = listOf("06:00", "07:50", "08:00", "09:40")
        changes.zipWithNext { now, expected ->
            val clock = clock(now)
            assertEquals(at(expected), clock.nextRefresh { capsule(resolveCourseCapsuleState(listOf(row), clock.now)) })
        }
    }

    @Test fun typedClockWorksWithoutASlotAndDoesNotRoundEarly() {
        val course = CourseItem("typed", "高数", time = CourseTimeSlot(1, 1, 2),
            reminderStartTime = "08:00:30", reminderEndTime = "09:40:30")
        fun status(now: String) = widgetRowStatus(course, day, day, LocalTime.parse(now), null, false)
        assertEquals(CourseStatus.Upcoming, status("07:30:29.999"))
        assertEquals(CourseStatus.Soon, status("07:30:30"))
        assertEquals(CourseStatus.Live, status("08:00:30"))
        assertEquals(CourseStatus.Past, status("09:40:30"))
        assertEquals(at("07:30:30"), clock("07:30:29").nextRefresh {
            span(null.courseStartTime(course), null.courseEndTime(course))
        })
    }

    @Test fun calendarOnlyUsesTheDisplayedRowEdges() {
        assertEquals(at("08:00"), clock("07:00").nextRefresh {
            span(LocalTime.of(8, 0), LocalTime.of(9, 40), soon = false)
        })
    }

    @Test fun reminderExpiresOnceAndSwitchesToLiveCountdownWithinADay() {
        val trigger = at("09:00")
        assertEquals(trigger + 1, clock("08:00").nextRefresh { reminder(trigger) })
        assertEquals(trigger + 1, clock("08:00").nextRefresh { reminder(trigger + DAY_MILLIS) })
        assertEquals(midnight, clock("09:00:00.001").nextRefresh { reminder(trigger) })
    }

    @Test fun lastPartialMinuteRemainsVisible() {
        assertEquals(listOf(0L, 0L, 1L, 1L, 1L, 2L), listOf(-1L, 0L, 1L, 59_999L, 60_000L, 60_001L).map(::remainingMinutes))
    }

    @Test fun coincidentBoundariesOnlyAdvanceOnceRegardlessOfInputOrder() {
        val before = clock("09:00").nextRefresh {
            span(LocalTime.of(10, 10), LocalTime.of(11, 40))
            nextCourse(row)
        }
        assertEquals(at("09:40"), before)
        assertEquals(at("10:10"), clock("09:40").nextRefresh {
            nextCourse(row)
            span(LocalTime.of(10, 10), LocalTime.of(11, 40))
        })
    }

    @Test fun invalidClockDataDoesNotDisplaceMidnight() {
        assertEquals(midnight, clock("07:00").nextRefresh {
            span(looseClock("bad"), LocalTime.NOON)
            span(LocalTime.NOON, LocalTime.NOON)
            nextCourse(row.copy(startAt = null))
        })
    }

    @Test fun overnightEndBelongsToFollowingDay() {
        val course = CourseItem("night", "晚课", time = CourseTimeSlot(1, 1, 2))
        val profile = TermTimingProfile(day.toString(), listOf(ClassSlotTime(1, 2, "23:00", "00:40")))
        val times = requireNotNull(nextCourseDateTimes(course, profile, day))
        assertEquals(day.plusDays(1).atTime(0, 40), times.second)
        assertEquals(midnight, clock("23:30").nextRefresh { nextCourse(row.copy(startAt = times.first, endAt = times.second)) })
        val followingDay = day.plusDays(1)
        assertEquals(CourseStatus.Live, visibleNextCourseEntries(listOf(course), followingDay, day, LocalTime.MIDNIGHT, profile).single().status)
        assertEquals(emptyList<NextCourseEntry>(), visibleNextCourseEntries(listOf(course), followingDay, day, LocalTime.of(0, 40), profile))
    }

    @Test fun midnightFollowsLocalDateAcrossDst() {
        val start = ZonedDateTime.parse("2026-03-08T00:00:00-05:00[America/New_York]")
        val clock = WidgetClock(start)
        assertEquals(clock.nowMillis + 23 * 3_600_000L, clock.nextRefresh {})
    }
}
