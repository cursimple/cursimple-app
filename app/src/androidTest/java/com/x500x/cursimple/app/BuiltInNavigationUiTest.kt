package com.x500x.cursimple.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.reminder.ForceStopMonitor
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.navigation.BUILT_IN_BOTTOM_BAR
import com.x500x.cursimple.core.data.navigation.BottomBarSize
import com.x500x.cursimple.core.data.navigation.DrawerLayout
import com.x500x.cursimple.core.data.navigation.NavDestination
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** Real first-run and settings paths. No component package or registry is needed. */
@OptIn(ExperimentalTestApi::class)
class BuiltInNavigationUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val dark get() = args.getString("qaDark") == "true"
    private val prefs by lazy { DataStoreUserPreferencesRepository(context) }
    private val drawer = DrawerLayout.DEFAULT.copy(hidden = setOf(NavDestination.About), shortcutsVisible = false)
    private val fixture = object : ExternalResource() {
        private lateinit var restore: suspend () -> Unit

        override fun before() {
            assumeTrue(args.getString("layoutQa") == "true")
            runBlocking {
                (context.applicationContext as ClassScheduleApplication).appContainer.bootstrapJob.join()
                val snapshot = prefs.exportBackupSnapshot()
                val originalLocale = AppLocale.current(context)
                restore = {
                    prefs.restoreBackupSnapshot(snapshot)
                    AppLocale.cache(context, originalLocale)
                }
                val language = if (args.getString("qaLanguage") == "en") AppLanguage.English else AppLanguage.Chinese
                AppLocale.cache(context, language)
                prefs.apply {
                    setAppLanguage(language)
                    setDisclaimerAccepted(true)
                    markFirstRunPermissionsReviewed()
                    setFirstRunGuideCompleted(false)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    setTermStartUserDecided(true)
                    setTermStartDate(LocalDate.now().minusWeeks(1))
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    setAutoUpdateEnabled(false)
                    setUpdatePopupEnabled(false)
                    setIgnoredUpdateVersionCode(null)
                    setMutedUpdateVersionCode(null)
                    setUpdateNotice(BuildConfig.VERSION_CODE + 100, "9.9.9")
                    setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                    setThemeAccent(if (dark) ThemeAccent.Purple else ThemeAccent.Green)
                    setDrawerLayout(drawer)
                    setBottomBarSize(BottomBarSize.Medium)
                    setAppLayout(null)
                }
            }
            ForceStopMonitor.markPrompted(context)
        }

        override fun after() = runBlocking { restore() }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixture).around(compose)

    private fun text(id: Int) = compose.activity.getString(id)
    private fun await(tag: String) = compose.waitUntilAtLeastOneExists(hasTestTag(tag), 15_000)
    private fun saved() = runBlocking { prefs.preferencesFlow.first() }
    private fun capture(name: String) {
        compose.waitForIdle()
        val palette = if (dark) "dark" else "light"
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "navigation-qa/$name-$palette.png"))
    }
    private fun skip() {
        compose.onNodeWithText(text(R.string.guide_skip)).performClick()
        compose.waitUntilDoesNotExist(hasTestTag("first-run-guide"), 10_000)
    }
    private fun chooseBar() {
        await("first-run-navigation")
        compose.onNodeWithTag("layout-drawer").assertIsSelected()
        compose.onNodeWithTag("layout-bottom-bar").performScrollTo().performTouchInput { click() }
        compose.waitUntilAtLeastOneExists(hasTestTag("layout-bottom-bar") and isSelected(), 10_000)
        capture("guide-bar")
        skip()
        await("bottom-bar")
        assertEquals(BUILT_IN_BOTTOM_BAR, saved().appLayout)
    }
    private fun openSettings() {
        compose.onNodeWithTag("bar-tab-me").performClick()
        await("me-screen")
        compose.onNodeWithTag("me-screen").performScrollToNode(hasTestTag("me-item-settings"))
        compose.onNodeWithTag("me-item-settings").performClick()
        await("bar-back")
        compose.waitUntilAtLeastOneExists(hasText(text(R.string.settings_sidebar_title)), 10_000)
    }

    @Test fun firstRunBarWorksWithoutAComponentAndRoutesBackFromAssistant() {
        chooseBar()
        runBlocking { prefs.clearComponentLayout("other") }
        assertEquals(BUILT_IN_BOTTOM_BAR, saved().appLayout)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).assertDoesNotExist()
        compose.onNodeWithTag("me-update-dot", useUnmergedTree = true).assertIsDisplayed()
        val cells = listOf("schedule", "courses", "ai", "memos", "me").map { tab ->
            compose.onNodeWithTag("bar-tab-$tab").assertIsDisplayed().getBoundsInRoot()
        }
        assertTrue(cells.all { it.right - it.left >= 48.dp && it.bottom - it.top >= 48.dp })
        assertTrue(cells.zipWithNext().all { (left, right) -> left.right <= right.left })
        capture("built-in-bar")
        compose.onNodeWithTag("bar-tab-courses").performTouchInput { click() }.assertIsSelected()
        compose.onNodeWithTag("bar-tab-ai").performTouchInput { click() }.assertIsSelected()
        await("ai-chat-screen")
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.settings_back)).assertDoesNotExist()
        capture("assistant")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("bar-tab-schedule").assertIsSelected()
        compose.onNodeWithTag("bar-tab-memos").performTouchInput { click() }
        await("memo-search-action")
        compose.onNodeWithTag("bar-tab-memos").assertIsSelected()
    }

    @Test fun replayAndSettingsKeepTheDrawerAndBarSizeIndependent() {
        chooseBar()
        openSettings()
        compose.onNodeWithText(text(R.string.settings_replay_guide_title)).performScrollTo().performClick()
        await("first-run-navigation")
        compose.onNodeWithTag("layout-bottom-bar").assertIsSelected()
        skip()
        assertEquals(BUILT_IN_BOTTOM_BAR, saved().appLayout)
        compose.onNodeWithText(text(R.string.settings_sidebar_title)).performScrollTo().performClick()
        await("bar-size-large")
        compose.onNodeWithTag("bar-size-large").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("bar-size-large") and isSelected(), 5_000)
        assertEquals(BottomBarSize.Large, saved().bottomBarSize)
        compose.onNodeWithTag("sidebar-item-schedule").assertDoesNotExist()
        capture("settings-bar")
        compose.onNodeWithTag("layout-drawer").performScrollTo().performClick()
        compose.waitUntilDoesNotExist(hasTestTag("bottom-bar"), 10_000)
        compose.onNodeWithTag("layout-drawer").assertIsSelected()
        compose.onNodeWithTag("sidebar-item-schedule").assertExists()
        compose.onNodeWithTag("bar-size-large").assertDoesNotExist()
        assertNull(saved().appLayout)
        assertEquals(drawer, saved().drawerLayout)
        capture("settings-drawer")
        compose.onNodeWithTag("layout-bottom-bar").performScrollTo().performClick()
        await("bottom-bar")
        compose.onNodeWithTag("bar-size-large").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("bar-back").performClick()
        compose.waitUntilDoesNotExist(hasTestTag("layout-bottom-bar"), 10_000)
        compose.onNodeWithTag("bar-back").performClick()
        await("me-screen")
        compose.onNodeWithTag("bar-tab-me").assertIsSelected()
    }

    @Test fun skippingTheFirstPageKeepsTheDrawerAndItsMenuBadge() {
        await("first-run-navigation")
        capture("guide-drawer")
        skip()
        assertNull(saved().appLayout)
        compose.onNodeWithTag("bottom-bar").assertDoesNotExist()
        compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(text(R.string.screen_ai_assistant)).performScrollTo().performClick()
        await("ai-chat-screen")
        compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).assertIsDisplayed()
    }
}
