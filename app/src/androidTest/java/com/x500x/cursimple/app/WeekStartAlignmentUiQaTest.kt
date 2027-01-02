package com.x500x.cursimple.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.ScheduleUiState
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Opt-in check: a Monday course stays under the Monday header whichever weekday the week starts on. */
class WeekStartAlignmentUiQaTest {
    @get:Rule val compose = createComposeRule()
    private val args get() = InstrumentationRegistry.getArguments()
    private val monday = LocalDate.of(2026, 9, 14)
    @Before fun clock() { BeijingTime.setForcedNow(monday.atTime(9, 0)) }
    @After fun restore() { BeijingTime.setForcedNow(null) }
    private val timing = TermTimingProfile(monday.minusWeeks(1).toString(), listOf(
        ClassSlotTime(1, 2, "08:00", "09:35"), ClassSlotTime(3, 4, "10:05", "11:40")))

    private fun render(start: WeekStartDay, weekends: Boolean = true) {
        Thread.sleep(1200)
        BeijingTime.setForcedNow(monday.atTime(9, 0))
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, base.fontScale)) {
                ClassScheduleTheme(ThemeMode.Light) {
                    ScheduleScreen(
                        state = ScheduleUiState(initialized = true, timingProfile = timing,
                            events = listOf(ScheduleEvent("lab", "实验", monday.toString(), "10:30", "11:00", repeatWeekly = true)),
                            manualCourses = listOf(CourseItem("c1", "高数", location = "A1", weeks = (1..8).toList(), time = CourseTimeSlot(1, 1, 2)))),
                        onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                        onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                        onOpenPluginMarket = {}, overrideTermStart = monday.minusWeeks(1),
                        weekOffset = 0, minWeekOffset = 0, maxWeekOffset = 2, termWeekCount = 8,
                        showEvents = false,
                        scheduleDisplay = ScheduleDisplayPreferences(weekStartDay = start, weekendVisible = weekends, saturdayVisible = weekends),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertMondayColumn() {
        val page = hasAnyAncestor(hasTestTag("schedule-current-week"))
        val mondayLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(ScheduleR.string.schedule_weekday_short_monday)
        val course = compose.onNode(hasTestTag("schedule-course-c1") and page, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val header = compose.onNode(hasText(mondayLabel) and page, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val count = compose.onNode(hasTestTag("schedule-day-event-count") and page, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Monday header $header outside Monday course $course", header.center.x in course.left..course.right)
        assertTrue("Monday event count $count outside Monday course $course", count.center.x in course.left..course.right)
    }

    @Test fun sundayFirstKeepsMondayCourseUnderMonday() {
        assumeTrue(args.getString("weekStartQa") == "true")
        render(WeekStartDay.Sunday)
        assertMondayColumn()
    }

    @Test fun hidingWeekendsKeepsMondayEventsInTheFirstVisibleColumn() {
        assumeTrue(args.getString("weekStartQa") == "true")
        render(WeekStartDay.Sunday, weekends = false)
        assertMondayColumn()
    }
}
