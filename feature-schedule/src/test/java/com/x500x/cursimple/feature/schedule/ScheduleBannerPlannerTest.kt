package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival
import com.x500x.cursimple.core.kernel.calendar.SolarTerm
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleBannerPlannerTest {

    private val timing = TermTimingProfile(
        termStartDate = "2026-02-23",
        slotTimes = listOf(
            ClassSlotTime(1, 2, "08:00", "09:40", "1-2"),
            ClassSlotTime(3, 4, "10:00", "11:40", "3-4"),
        ),
    )

    private val termStart = LocalDate.of(2026, 2, 23) // Monday of week 1

    private fun course(id: String, title: String, dayOfWeek: Int, startNode: Int, endNode: Int) = CourseItem(
        id = id,
        title = title,
        teacher = "李老师",
        location = "教一-201",
        time = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = endNode),
        weeks = (1..20).toList(),
    )

    @Test fun upcomingClassTakesPriorityOverSolarTermAndDismissDoesNotPopLowerPriority() {
        // 2026-03-05 is Thursday and Awakening of Insects (惊蛰).
        val date = LocalDate.of(2026, 3, 5)
        val courses = listOf(
            course("c1", "高等数学", dayOfWeek = 4, startNode = 1, endNode = 2),
            course("c2", "线性代数", dayOfWeek = 4, startNode = 3, endNode = 4),
        )
        val now = LocalDateTime.of(date, java.time.LocalTime.of(7, 45))
        val overview = buildTodayOverview(now, courses, timing, termStart, emptyList(), HolidayCalendarSettings.NONE)

        val tip = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = courses,
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
        )
        assertNotNull(tip)
        assertTrue(tip!!.content is ScheduleBannerContent.UpcomingClass)
        val upcoming = tip.content as ScheduleBannerContent.UpcomingClass
        assertEquals("高等数学", upcoming.occurrence.course.title)
        assertEquals(15L, upcoming.minutesUntil)

        // Dismissing the first upcoming class suppresses lower-priority banners (solar term) right away.
        val afterDismiss = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = courses,
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
            dismissedIds = setOf(tip.id),
        )
        assertNull(afterDismiss)

        // Later at 09:45 before the next class, the new upcoming-class banner DOES appear.
        val later = LocalDateTime.of(date, java.time.LocalTime.of(9, 45))
        val laterOverview = buildTodayOverview(later, courses, timing, termStart, emptyList(), HolidayCalendarSettings.NONE)
        val secondTip = resolveScheduleBannerTip(
            now = later,
            todayCourses = laterOverview.courses,
            courses = courses,
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
            dismissedIds = setOf(tip.id),
        )
        assertNotNull(secondTip)
        assertEquals("线性代数", (secondTip!!.content as ScheduleBannerContent.UpcomingClass).occurrence.course.title)
    }

    @Test fun classTimeIsQuietEvenWhenTheNextClassIsInsideTheLeadWindow() {
        val courses = listOf(course("a", "Math", 4, 1, 2), course("b", "English", 4, 3, 4))
        fun at(hour: Int, minute: Int) = resolveScheduleBannerTip(
            LocalDateTime.of(2026, 3, 5, hour, minute), courses, timing, termStart,
            emptyList(), HolidayCalendarSettings.NONE, ScheduleBannerPreferences(upcomingClassMinutes = 60),
        )
        assertNull(at(8, 0))
        assertNull(at(9, 39))
        assertTrue(at(9, 40)?.content is ScheduleBannerContent.UpcomingClass)
        assertNull(at(12, 0))
        assertNull(at(17, 59))
        assertTrue(at(18, 0)?.content is ScheduleBannerContent.SolarTermBanner)
    }

    @Test fun aSeenGeneralTipDoesNotCascadeOnReentryButClassesCanStillRemind() {
        val date = LocalDate.of(2026, 3, 5)
        val seen = setOf("solar:$date:AwakeningOfInsects")
        fun at(time: String, courses: List<CourseItem>) = resolveScheduleBannerTip(
            date.atTime(java.time.LocalTime.parse(time)), courses, timing, termStart,
            emptyList(), HolidayCalendarSettings.NONE, ScheduleBannerPreferences(), dismissedIds = seen,
        )
        assertNull(at("23:45", emptyList()))
        assertTrue(at("07:45", listOf(course("a", "Math", 4, 1, 2)))?.content is ScheduleBannerContent.UpcomingClass)
    }

    @Test fun solarTermShowsWhenNoClassIsStartingSoonAndRespectsToggle() {
        val date = LocalDate.of(2026, 12, 22) // Winter Solstice (冬至)
        val now = LocalDateTime.of(date, java.time.LocalTime.of(10, 0))
        val overview = buildTodayOverview(now, emptyList(), timing, termStart, emptyList(), HolidayCalendarSettings.NONE)

        val enabled = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = emptyList(),
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
        )
        assertNotNull(enabled)
        assertEquals(SolarTerm.WinterSolstice, (enabled!!.content as ScheduleBannerContent.SolarTermBanner).term)

        val disabled = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = emptyList(),
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(solarTermsEnabled = false, dailyTipsEnabled = false),
        )
        assertNull(disabled)
    }

    @Test fun festivalShowsOnMidAutumnAndMasterToggleDisablesAllBanners() {
        val date = LocalDate.of(2026, 9, 25) // Mid-Autumn Festival 2026
        val now = LocalDateTime.of(date, java.time.LocalTime.of(10, 0))
        val overview = buildTodayOverview(now, emptyList(), timing, termStart, emptyList(), HolidayCalendarSettings.NONE)

        val tip = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = emptyList(),
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
        )
        assertNotNull(tip)
        assertEquals(CalendarFestival.MidAutumn, (tip!!.content as ScheduleBannerContent.Festival).festival)

        val masterOff = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = emptyList(),
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(enabled = false),
        )
        assertNull(masterOff)
    }

    @Test fun earlyClassTomorrowShowsInEvening() {
        // 2026-03-04 Wednesday 21:00 -> Thursday has 08:00 class
        val date = LocalDate.of(2026, 3, 4)
        val courses = listOf(course("c1", "大学英语", dayOfWeek = 4, startNode = 1, endNode = 2))
        val now = LocalDateTime.of(date, java.time.LocalTime.of(21, 0))
        val overview = buildTodayOverview(now, courses, timing, termStart, emptyList(), HolidayCalendarSettings.NONE)

        val tip = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = courses,
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(),
        )
        assertNotNull(tip)
        val early = tip!!.content as ScheduleBannerContent.EarlyClassTomorrow
        assertEquals("大学英语", early.occurrence.course.title)
        assertEquals(LocalDate.of(2026, 3, 5), early.tomorrowDate)

        val dailyTipsOff = resolveScheduleBannerTip(
            now = now,
            todayCourses = overview.courses,
            courses = courses,
            timingProfile = timing,
            termStartDate = termStart,
            overrides = emptyList(),
            holidayCalendar = HolidayCalendarSettings.NONE,
            preferences = ScheduleBannerPreferences(dailyTipsEnabled = false),
        )
        assertNull(dailyTipsOff)
    }
}
