package com.x500x.cursimple.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.feature.schedule.AddCourseDialog
import com.x500x.cursimple.feature.schedule.QuickAddCourseDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import com.x500x.cursimple.feature.schedule.R as ScheduleR

/** In-memory drafts only: the week picker of both new-course editors. */
class CourseWeeksSectionUiQaTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dark get() = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
    private fun text(id: Int) = context.getString(id)

    private fun showQuickAdd(onSave: (CourseItem) -> Unit = {}) = compose.setContent {
        CourseEditorTheme { QuickAddCourseDialog(2, 3, 4, maxWeekCount = 18, onDismiss = {}, onConfirm = onSave) }
    }

    private fun showAdd(initial: CourseItem? = null, onSave: (CourseItem) -> Unit = {}) = compose.setContent {
        CourseEditorTheme {
            AddCourseDialog(onDismiss = {}, onConfirm = onSave, maxWeekCount = 18, initial = initial)
        }
    }

    @androidx.compose.runtime.Composable
    private fun CourseEditorTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
        ClassScheduleTheme(
            if (dark) ThemeMode.Dark else ThemeMode.Light,
            if (dark) ThemeAccent.Blue else ThemeAccent.Green,
            content = content,
        )
    }

    private fun assertWeekRange(start: String, end: String) {
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_week_start_label)))
            .assertTextContains(start)
        compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_week_end_label)))
            .assertTextContains(end)
    }

    private fun save(name: String) {
        compose.waitForIdle()
        Thread.sleep(300)
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "weeks-qa/$name.png"))
    }

    private fun title(value: String) {
        val field = compose.onNode(hasSetTextAction() and hasText(text(ScheduleR.string.schedule_course_name_label)))
        field.performTextReplacement(value)
        field.assertTextContains(value).performImeAction()
    }

    private fun saveButton() = compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save)))

    @Test fun quickAddOffersParityAndCustomWeeksWithoutScrolling() {
        var saved: CourseItem? = null
        showQuickAdd { saved = it }
        // The picker sits near the top of the form: shown before any scrolling.
        compose.onNodeWithTag("course-weeks-section").assertIsDisplayed()
        compose.onNodeWithTag("course-weeks-parity-Custom").assertIsDisplayed()
        compose.onNodeWithTag("course-weeks-parity-All").assertIsSelected()
        assertWeekRange("1", "18")
        save("quick-add")

        compose.onNodeWithTag("course-weeks-parity-Custom").performClick()
        compose.onNodeWithTag("week-select-1").assertIsOn()
        compose.onNodeWithTag("week-select-18").assertIsOn()
        save("quick-add-matrix-prefilled")
        compose.onNodeWithText(text(ScheduleR.string.schedule_action_clear)).performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("week-select-1").performScrollTo().assertIsOff().performClick()
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save)) and isEnabled()).performClick()
        val firstWeek = context.getString(
            ScheduleR.string.schedule_conflict_week_segments_one,
            context.getString(ScheduleR.string.schedule_conflict_week_segment_single, 1),
        )
        compose.onNodeWithTag("course-weeks-summary").assertTextEquals(firstWeek)
        compose.onNodeWithText(context.getString(ScheduleR.string.schedule_week_custom_summary, 1)).assertDoesNotExist()
        save("quick-add-single-week")
        compose.onNodeWithText(text(ScheduleR.string.schedule_week_custom_edit)).performClick()
        compose.onNodeWithTag("week-select-3").performClick()
        compose.onNodeWithTag("week-select-5").performClick()
        for (week in listOf(1, 3, 5)) compose.onNodeWithTag("week-select-$week").assertIsOn()
        save("quick-add-matrix")
        compose.onNode(hasClickAction() and hasText(text(ScheduleR.string.schedule_action_save)) and isEnabled()).performClick()
        compose.onNodeWithTag("course-weeks-summary").assertTextContains("3", substring = true)
        title("单周课")
        saveButton().assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(listOf(1, 3, 5), saved?.weeks)
            assertEquals(CourseTimeSlot(2, 3, 4), saved?.time)
        }
    }

    @Test fun quickAddOddWeeksAndWholeTermShortcut() {
        var saved: CourseItem? = null
        showQuickAdd { saved = it }
        compose.onNodeWithTag("course-weeks-fill-term").performClick()
        compose.onNodeWithTag("course-weeks-parity-Odd").performClick()
        compose.onNodeWithTag("course-weeks-summary").assertTextContains("9", substring = true)
        title("奇数周")
        saveButton().assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals((1..18 step 2).toList(), saved?.weeks) }
    }

    @Test fun newCourseDialogShowsWeeksBeforeLocationAndTeacher() {
        showAdd()
        compose.onNodeWithTag("course-weeks-section").assertIsDisplayed()
        val weeksTop = compose.onNodeWithTag("course-weeks-section").fetchSemanticsNode().positionInRoot.y
        val locationTop = compose.onNodeWithTag("course-location-field").fetchSemanticsNode().positionInRoot.y
        assertTrue("weeks ($weeksTop) come before the room ($locationTop)", weeksTop < locationTop)
        save("add-dialog")
        compose.onNodeWithTag("course-weeks-parity-Custom").performClick()
        compose.waitUntil(5_000) { compose.onNodeWithTag("week-selection-grid", useUnmergedTree = true).isDisplayed() }
    }

    @Test fun newCourseDialogPicksTheWeekdayFromOneRowAndKeepsTheFormInReadingOrder() {
        var saved: CourseItem? = null
        showAdd { saved = it }
        assertWeekRange("1", "18")
        compose.onNodeWithTag("course-weekday-selector").assertIsDisplayed()
        compose.onNodeWithTag("course-day-5").performClick()
        title("周五的课")
        // Name, weeks, then time: each section starts below the previous one.
        val tops = listOf("course-title-field", "course-weeks-section", "course-weekday-selector", "course-location-field")
            .map { compose.onNodeWithTag(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue("sections run top to bottom: $tops", tops == tops.sorted())
        save("add-dialog-compact")
        saveButton().performClick()
        compose.runOnIdle {
            assertEquals(5, saved?.time?.dayOfWeek)
            assertEquals((1..18).toList(), saved?.weeks)
        }
    }

    @Test fun editingACourseKeepsItsExistingWeekRange() {
        val existing = CourseItem("course", "Existing course", weeks = listOf(4, 5), time = CourseTimeSlot(1, 1, 2))
        var saved: CourseItem? = null
        showAdd(initial = existing) { saved = it }
        assertWeekRange("4", "5")
        saveButton().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(existing.weeks, saved?.weeks) }
    }

    @Test fun theFormLiftsAboveTheKeyboardAndKeepsSaveInTheTopBar() {
        showAdd()
        compose.onNodeWithTag("add-course-page").assertIsDisplayed()
        val screenHeight = context.resources.displayMetrics.heightPixels
        // The save button lives in the top bar, so it is on screen before, and while, the keyboard is up.
        compose.onNodeWithTag("add-course-save").assertIsDisplayed()
        compose.onNodeWithTag("course-location-field").performScrollTo().performClick()
        Thread.sleep(1200)
        val ime = InstrumentationRegistry.getInstrumentation().uiAutomation.windows
            .firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            ?.let { w -> android.graphics.Rect().also { w.getBoundsInScreen(it) } }
        val fieldBottom = compose.onNodeWithTag("course-location-field").fetchSemanticsNode().boundsInWindow.bottom
        save("add-page-keyboard")
        compose.onNodeWithTag("add-course-save").assertIsDisplayed()
        if (ime != null) assertTrue("the field being typed in ($fieldBottom) is above the keyboard (${ime.top})", fieldBottom <= ime.top + 2)
        assertTrue("sanity: screen $screenHeight", fieldBottom < screenHeight)
    }
}
