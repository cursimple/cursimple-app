package com.x500x.cursimple.app

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.hasContentDescription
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
import com.x500x.cursimple.app.guide.GUIDE_LOOP_MS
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
                val orange = args.getString("qaAccent") == "orange"
                val language = when (args.getString("qaLanguage")) {
                    "en" -> AppLanguage.English
                    "zh-TW" -> AppLanguage.TraditionalChinese
                    else -> AppLanguage.Chinese
                }
                AppLocale.cache(context, language)
                prefs.apply {
                    setAppLanguage(language)
                    setDisclaimerAccepted(true)
                    markFirstRunPermissionsReviewed()
                    setFirstRunGuideCompleted(false)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    setTermStartUserDecided(true)
                    setTermStartDate(LocalDate.now().minusWeeks(15))
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    setAutoUpdateEnabled(false)
                    setUpdatePopupEnabled(false)
                    setIgnoredUpdateVersionCode(null)
                    setMutedUpdateVersionCode(null)
                    setUpdateNotice(BuildConfig.VERSION_CODE + 100, "9.9.9")
                    setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                    setThemeAccent(if (dark) ThemeAccent.Purple else if (orange) ThemeAccent.Orange else ThemeAccent.Green)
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

    @Test fun navigationShortcutsNameTheirTargetAndWaitForConfirmation() {
        await("first-run-navigation")
        skip()
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        fun request(tag: String, label: Int, title: Int) {
            val button = compose.onNode(hasTestTag(tag) and hasText(text(label))).assertIsDisplayed()
            val bounds = button.getBoundsInRoot()
            assertTrue("$tag $bounds", bounds.right - bounds.left >= 48.dp)
            button.assertTouchHeightIsEqualTo(48.dp)
            button.performTouchInput { click() }
            compose.onNodeWithText(text(title)).assertIsDisplayed()
        }
        fun requestBar() = request("drawer-layout-toggle", R.string.navigation_use_bottom, R.string.navigation_toggle_to_bottom_title)
        fun requestDrawer() = request("me-layout-toggle", R.string.navigation_use_sidebar, R.string.navigation_toggle_to_sidebar_title)
        capture("switch-drawer")
        requestBar()
        compose.onNodeWithText(text(R.string.settings_cancel)).performClick()
        assertNull(saved().appLayout)
        requestBar()
        compose.onNodeWithText(text(R.string.navigation_toggle_confirm)).performClick()
        await("bottom-bar")
        compose.onNodeWithTag("bar-tab-me").performClick()
        await("me-screen")
        capture("switch-me")
        requestDrawer()
        compose.onNodeWithText(text(R.string.settings_cancel)).performClick()
        assertEquals(BUILT_IN_BOTTOM_BAR, saved().appLayout)
        requestDrawer()
        compose.onNodeWithText(text(R.string.navigation_toggle_confirm)).performClick()
        compose.waitUntilDoesNotExist(hasTestTag("bottom-bar"), 10_000)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).assertIsDisplayed()
        assertNull(saved().appLayout)
    }

    @Test fun meIllustrationChangesOnlyDuringTheLastTwoWeeks() {
        chooseBar()
        compose.onNodeWithTag("bar-tab-me").performClick()
        await("me-screen")
        val container = (context.applicationContext as ClassScheduleApplication).appContainer
        val total = runBlocking {
            val terms = container.termProfileRepository
            val activeId = terms.activeTermId()
            resolveWeekPickerTotalWeeks(
                container.scheduleRepository.scheduleFlow.first(),
                container.manualCourseRepository.manualCoursesFlow.first(),
                currentWeek = 1,
                extraWeekCount = terms.termsFlow.first().first { it.id == activeId }.extraWeekCount,
            )
        }
        val label = text(R.string.me_exam_prep)
        fun visit(week: Int, examPrep: Boolean) {
            runBlocking { prefs.setTermStartDate(deriveTermStartForCurrentWeek(LocalDate.now(), week)) }
            val weekText = compose.activity.getString(com.x500x.cursimple.core.kernel.R.string.kernel_week_index, week)
            compose.waitUntilAtLeastOneExists(hasText(weekText), 10_000)
            if (examPrep) {
                compose.waitUntilAtLeastOneExists(hasContentDescription(label), 10_000)
                compose.onNodeWithContentDescription(label).assertIsDisplayed()
            } else {
                compose.onNodeWithContentDescription(label).assertDoesNotExist()
            }
        }
        if (total > 2) {
            visit(total - 2, false)
            capture("me-regular")
        }
        if (total > 1) visit(total - 1, true)
        visit(total, true)
        capture("me-finals")
        visit(total + 1, false)
    }

    @Test fun meShortcutsAndVersionRemainReachable() {
        chooseBar()
        compose.onNodeWithTag("bar-tab-me").performClick()
        await("me-screen")
        capture("me")
        listOf("theme", "background", "overrides", "update").forEach { action ->
            val bounds = compose.onNodeWithTag("me-action.$action").assertIsDisplayed().getBoundsInRoot()
            assertTrue(bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp)
        }
        compose.onNodeWithTag("me-screen").performScrollToNode(hasTestTag("me-version"))
        compose.onNodeWithTag("me-version").assertIsDisplayed().performClick()
        compose.waitUntilAtLeastOneExists(hasText(text(R.string.update_check_title)) and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog()), 8_000)
    }

    @Test fun quickStartLetsYouVisitEveryIllustration() {
        await("first-run-navigation")
        repeat(6) { compose.onNodeWithText(text(R.string.guide_next)).performClick() }
        await("first-run-animation-0")
        compose.onNodeWithTag("guide-demo-0").assertIsSelected()
        compose.onNodeWithTag("first-run-animation-0").performScrollTo().assertIsDisplayed()
        val playback = compose.onNodeWithTag("guide-demo-playback")
        val clock = compose.mainClock
        clock.autoAdvance = false
        try {
            // Start each clip under the manual clock. Auto-advance cancels infinite animations.
            for (index in listOf(1, 0, 2, 3)) {
                val tab = compose.onNodeWithTag("guide-demo-$index")
                tab.performScrollTo().performClick()
                clock.advanceTimeBy(64)
                tab.assertIsSelected()
                val art = compose.onNodeWithTag("first-run-animation-$index").performScrollTo().assertIsDisplayed()
                fun frame() = art.captureToImage().asAndroidBitmap()
                val opening = frame()
                clock.advanceTimeBy(GUIDE_LOOP_MS / 2L)
                assertTrue("Demo $index did not autoplay", !opening.sameAs(frame()))
                playback.performScrollTo()
                val touch = playback.fetchSemanticsNode().touchBoundsInRoot
                val minimum = with(compose.density) { 48.dp.roundToPx() }
                assertTrue("Playback touch bounds $touch, minimum ${minimum}px", touch.width >= minimum && touch.height >= minimum)
                compose.onNodeWithContentDescription(text(R.string.guide_demo_pause)).assertIsDisplayed()
                playback.performClick()
                clock.advanceTimeBy(64)
                compose.onNodeWithContentDescription(text(R.string.guide_demo_play)).assertIsDisplayed()
                val stopped = frame()
                clock.advanceTimeBy(GUIDE_LOOP_MS / 2L)
                assertTrue("Demo $index moved while paused", stopped.sameAs(frame()))
                capture("demo-$index")
                playback.performClick()
                clock.advanceTimeBy(64)
                compose.onNodeWithContentDescription(text(R.string.guide_demo_pause)).assertIsDisplayed()
            }
        } finally {
            clock.autoAdvance = true
        }
        compose.onNodeWithText(text(R.string.guide_done)).performClick()
        compose.waitUntilDoesNotExist(hasTestTag("first-run-guide"), 8_000)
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
