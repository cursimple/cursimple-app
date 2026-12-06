package com.x500x.cursimple.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.guide.FirstRunGuideDialog
import com.x500x.cursimple.app.guide.FirstRunPermissionsPage
import com.x500x.cursimple.app.guide.GuidePreferenceActions
import com.x500x.cursimple.app.navigation.AnimatedPage
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.UserPreferences
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GuideTransitionUiTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun selectingScopeAndThemeUpdatesThePreviewAndSurvivesNavigation() {
        var visible by mutableStateOf(true)
        var preferences by mutableStateOf(UserPreferences())
        compose.setContent {
            ClassScheduleTheme(preferences.themeMode, preferences.themeAccent) {
                Text("Underlying page", Modifier.testTag("underlying"))
                if (visible) {
                    FirstRunGuideDialog(
                        preferences = preferences,
                        actions = guideActions(
                            totalSchedule = {
                                preferences = preferences.copy(
                                    scheduleDisplay = preferences.scheduleDisplay.copy(totalScheduleDisplayEnabled = it),
                                )
                            },
                            themeMode = { preferences = preferences.copy(themeMode = it) },
                            themeAccent = { preferences = preferences.copy(themeAccent = it) },
                        ),
                        onFinish = { visible = false },
                    )
                }
            }
        }
        compose.onNodeWithTag("first-run-preview").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_scope_current), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_scope_total), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("guide-scope-true").assertIsSelected()
        capture("guide-full")
        compose.onNodeWithTag("guide-scope-false").performClick().assertIsSelected()
        compose.onNodeWithTag("first-run-preview").assertContentDescriptionEquals(
            "${text(R.string.guide_preview_label)} ${text(R.string.guide_scope_current)}",
        )
        capture("guide-week-only")
        compose.onNodeWithTag("first-run-pages").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("guide-theme-dark").performClick().assertIsSelected()
        compose.onNodeWithText(text(R.string.main_accent_purple)).performScrollTo().performClick().assertIsSelected()
        capture("guide-dark-purple")
        compose.onNodeWithText(text(R.string.guide_next)).performClick()
        compose.onNodeWithTag("first-run-layout").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_previous)).performClick()
        compose.onNodeWithTag("guide-theme-dark").performScrollTo().assertIsSelected()
        compose.onNodeWithText(text(R.string.guide_skip)).performClick()
        compose.onNodeWithTag("first-run-guide").assertDoesNotExist()
        compose.onNodeWithTag("underlying").assertIsDisplayed()
        assertEquals(false, preferences.scheduleDisplay.totalScheduleDisplayEnabled)
        assertEquals(ThemeMode.Dark, preferences.themeMode)
        assertEquals(ThemeAccent.Purple, preferences.themeAccent)
    }

    @Test fun permissionsCanBeReviewedBeforePersonalizingTheTimetable() {
        var permissionsReviewed by mutableStateOf(false)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                if (permissionsReviewed) {
                    FirstRunGuideDialog(preferences = UserPreferences(), actions = guideActions(), onFinish = {})
                } else {
                    FirstRunPermissionsPage(
                        onContinue = { permissionsReviewed = true },
                    )
                }
            }
        }
        compose.onNodeWithTag("first-run-permissions").assertIsDisplayed()
        compose.onNodeWithTag("first-run-guide").assertDoesNotExist()
        val skip = compose.onNodeWithText(text(R.string.permissions_core_skip_remaining))
        if (skip.isDisplayed()) skip.performClick()
        else compose.onNodeWithText(text(R.string.guide_continue_to_demo)).performClick()
        compose.onNodeWithTag("first-run-permissions").assertDoesNotExist()
        compose.onNodeWithTag("first-run-preview").assertIsDisplayed()
    }

    @Test fun reminderPreviewChangesIndependentlyAndDemosCanBeSwitched() {
        var preferences by mutableStateOf(UserPreferences())
        var finished = false
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                FirstRunGuideDialog(
                    preferences = preferences,
                    actions = guideActions(
                        eventReminder = {
                            preferences = preferences.copy(scheduleEventReminder = preferences.scheduleEventReminder.copy(enabled = it))
                        },
                    ),
                    onFinish = { finished = true },
                )
            }
        }
        repeat(3) { compose.onNodeWithText(text(R.string.guide_next)).performClick() }
        compose.onNodeWithTag("first-run-preview").assertContentDescriptionEquals(text(R.string.guide_daily_preview))
        compose.onNodeWithText(text(R.string.settings_display_teacher_title)).performScrollTo().assertIsDisplayed()
        capture("guide-daily")
        compose.onNodeWithText(text(R.string.guide_next)).performClick()
        compose.onNodeWithTag("guide-class-notice-preview").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.settings_event_reminder_enabled_title)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.settings_class_notice_off)).performScrollTo().assertIsDisplayed()
        assertTrue(preferences.classNotice.enabled)
        assertEquals(false, preferences.scheduleEventReminder.enabled)
        compose.onNodeWithText(text(R.string.guide_next)).performClick()
        compose.onNodeWithTag("first-run-animation-1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_demo_schedule)).performScrollTo().performClick()
        compose.onNodeWithTag("first-run-animation-0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_done)).performClick()
        assertTrue(finished)
    }

    @Test fun pagesSlideInAndBackOut() {
        var page by mutableStateOf<String?>(null)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                AnimatedPage(page) { Text(it, Modifier.fillMaxSize().testTag("page")) }
            }
        }
        compose.mainClock.autoAdvance = false
        page = "school"
        compose.mainClock.advanceTimeBy(80)
        val entering = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left
        assertTrue("页面直接出现，没有过渡：left=$entering", entering > 0f)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(0f, compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left)

        page = null
        compose.mainClock.advanceTimeBy(60)
        val leaving = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot.left
        assertTrue("返回应向右退出：left=$leaving", leaving > 0f)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("page").assertDoesNotExist()
    }

    private fun guideActions(
        totalSchedule: (Boolean) -> Unit = {},
        themeMode: (ThemeMode) -> Unit = {},
        themeAccent: (ThemeAccent) -> Unit = {},
        eventReminder: (Boolean) -> Unit = {},
    ) = GuidePreferenceActions(
        themeMode = themeMode,
        themeAccent = themeAccent,
        customAccent = {},
        totalSchedule = totalSchedule,
        inactiveCourses = {},
        palette = {},
        rowFit = {},
        weekStart = {},
        saturday = {},
        sunday = {},
        location = {},
        teacher = {},
        periodTimes = {},
        gridLines = {},
        courseTextSize = {},
        courseEndWarning = {},
        todayOverview = {},
        dayEvents = {},
        classNotice = {},
        eventReminder = eventReminder,
    )

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureGuide") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.getExternalFilesDir(null), "$name.png"))
    }
}
