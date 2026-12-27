package com.x500x.cursimple.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.ScheduleScreen
import com.x500x.cursimple.feature.schedule.ScheduleUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import com.x500x.cursimple.feature.schedule.R as ScheduleR

class CourseEditScopeUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val first = CourseItem("mon", "Math", weeks = listOf(1, 2), time = CourseTimeSlot(1, 1, 2))
    private val other = first.copy(id = "wed", weeks = listOf(1, 3), time = CourseTimeSlot(3, 3, 4))
    private var saved = emptyList<CourseItem>()

    private fun openEdit(longPress: Boolean, courses: List<CourseItem> = listOf(first, other)) {
        val monday = BeijingTime.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val timing = TermTimingProfile(monday.toString(), listOf(
            ClassSlotTime(1, 2, "08:00", "09:40", "1–2"),
            ClassSlotTime(3, 4, "10:10", "11:50", "3–4"),
        ))
        val dark = args.getString("qaDark") == "true"
        val fontScale = args.getString("qaFontScale")?.toFloatOrNull() ?: 1f
        compose.setContent {
            ClassScheduleTheme(
                themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
                themeAccent = if (dark) ThemeAccent.Blue else ThemeAccent.Green,
            ) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    ScheduleScreen(
                        state = ScheduleUiState(initialized = true, timingProfile = timing, manualCourses = courses),
                        onSaveCourses = { saved = it },
                        onCreateCourseReminder = { _, _, _ -> }, onMuteExamReminder = {}, onRestoreExamReminder = {},
                        onRemoveReminderRule = {}, onRemoveManualCourse = {}, onCreateBulkReminder = { _, _, _ -> },
                        onPrevWeek = {}, onNextWeek = {}, onPrevDay = {}, onNextDay = {}, onResetDay = {},
                        onOpenPluginMarket = {}, overrideTermStart = monday,
                        minWeekOffset = 0, maxWeekOffset = 3, termWeekCount = 4,
                    )
                }
            }
        }
        val slot = hasTestTag("schedule-course-mon") and hasAnyAncestor(hasTestTag("schedule-current-week"))
        compose.waitUntil(20_000) {
            compose.onAllNodes(slot, useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNode(slot, useUnmergedTree = true).performTouchInput { if (longPress) longClick() else click() }
        val edit = compose.onNodeWithText(context.getString(ScheduleR.string.schedule_action_edit))
        compose.waitUntil(10_000) { edit.isDisplayed() }
        edit.performClick()
        compose.waitUntil(10_000) { compose.onNodeWithTag("course-edit-single").isDisplayed() }
        compose.onNodeWithTag("course-edit-single").assertIsDisplayed()
        compose.onNodeWithTag("course-edit-whole").assertIsDisplayed()
        capture("scope")
    }

    private fun capture(name: String) {
        if (args.getString("courseEditQa") != "true") return
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "course-edit/$name.png"))
    }

    @Test fun detailsEditAllSlotsWithoutCopyingWeekdayOrWeeks() {
        openEdit(longPress = false)
        compose.onNodeWithTag("course-edit-whole").performClick()
        compose.onNodeWithTag("course-title-weeks").assertDoesNotExist()
        compose.onNodeWithTag("course-day-1").assertDoesNotExist()
        capture("shared")
        compose.onNodeWithTag("course-title-field").performScrollTo().performTextReplacement("Physics")
        compose.onNodeWithTag("course-edit-save").performClick()
        compose.runOnIdle { assertEquals(listOf(first.copy(title = "Physics"), other.copy(title = "Physics")), saved) }
    }

    @Test fun actionSheetEditsOnlyThePressedSlot() {
        openEdit(longPress = true)
        compose.onNodeWithTag("course-edit-single").performClick()
        compose.onNodeWithTag("course-title-field").performTextReplacement("Physics")
        compose.onNodeWithTag("add-course-save").performClick()
        compose.runOnIdle { assertEquals(listOf(first.copy(title = "Physics", variantOf = "Math")), saved) }
    }

    @Test fun recurringLessonEditsOnlyTheDisplayedWeek() {
        openEdit(longPress = false, courses = listOf(first))
        compose.onNodeWithTag("course-edit-single").performClick()
        compose.onNodeWithTag("course-title-weeks").assertDoesNotExist()
        compose.onNodeWithTag("course-title-field").performScrollTo().performTextReplacement("Workshop")
        compose.onNodeWithTag("course-edit-save").performClick()
        compose.runOnIdle { assertEquals(listOf(first.copy(weekTitles = mapOf(1 to "Workshop"))), saved) }
    }

    @Test fun weeklyOverrideExplainsTheWeekAndFullSlotCount() {
        val lab = first.copy(weekLocations = mapOf(1 to "Lab"))
        openEdit(longPress = false, courses = listOf(lab, other))
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_edit_scope_week_and_slots, 1, 2))
            .assertIsDisplayed()
        compose.onNodeWithTag("course-edit-single").performClick()
        compose.onNodeWithTag("course-location-field").performScrollTo().assertTextContains("Lab")
    }
}
