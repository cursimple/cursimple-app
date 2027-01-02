package com.x500x.cursimple.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.guide.FirstRunGuideDialog
import com.x500x.cursimple.app.guide.FirstRunPermissionsPage
import com.x500x.cursimple.app.guide.GuidePreferenceActions
import com.x500x.cursimple.app.guide.GuideAnimation
import com.x500x.cursimple.app.guide.GUIDE_LOOP_MS
import com.x500x.cursimple.app.guide.GuideStep
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import com.x500x.cursimple.app.navigation.AnimatedPage
import com.x500x.cursimple.app.navigation.AnimatedRoutes
import com.x500x.cursimple.app.navigation.AppBottomBar
import com.x500x.cursimple.app.navigation.BarTab
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.data.navigation.BUILT_IN_BOTTOM_BAR
import com.x500x.cursimple.core.data.navigation.NavDestination
import com.x500x.cursimple.core.data.navigation.SHELL_BOTTOM_BAR
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GuideTransitionUiTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun navigationSelectionSurvivesPagingAndSkipping() {
        var visible by mutableStateOf(true)
        var preferences by mutableStateOf(UserPreferences())
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green) {
                if (visible) FirstRunGuideDialog(
                    preferences = preferences,
                    actions = guideActions(appLayout = { preferences = preferences.copy(appLayout = it) }),
                    onFinish = { visible = false },
                )
            }
        }
        compose.onNodeWithTag("first-run-navigation").assertIsDisplayed()
        compose.onNodeWithTag("layout-drawer").assertIsSelected()
        capture("guide-navigation-drawer")
        compose.onNodeWithTag("layout-bottom-bar").performScrollTo().performClick().assertIsSelected()
        capture("guide-navigation-bottom")
        compose.onNodeWithText(text(R.string.guide_next)).performClick()
        compose.onNodeWithTag("first-run-scope").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_previous)).performClick()
        compose.onNodeWithTag("layout-bottom-bar").assertIsSelected()
        compose.onNodeWithText(text(R.string.guide_skip)).performClick()
        compose.onNodeWithTag("first-run-guide").assertDoesNotExist()
        assertEquals(BUILT_IN_BOTTOM_BAR, preferences.appLayout)
    }

    @Test fun replayAndSkipLeaveTheActiveComponentAndItsOrderIntact() {
        val custom = AppLayoutSelection("layout", SHELL_BOTTOM_BAR, listOf(NavDestination.Schedule, NavDestination.Components))
        val preferences = UserPreferences(firstRunGuideCompleted = true, appLayout = custom)
        var visible by mutableStateOf(true)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                if (visible) FirstRunGuideDialog(
                    preferences = preferences,
                    actions = guideActions(appLayout = { error("Replaying the guide must not replace the active layout") }),
                    onFinish = { visible = false },
                )
            }
        }
        compose.onNodeWithTag("layout-bottom-bar").performScrollTo().assertIsSelected().performClick()
        compose.onNodeWithText(text(R.string.settings_sidebar_component_layout), useUnmergedTree = true).assertIsDisplayed()
        capture("guide-navigation-component")
        compose.onNodeWithText(text(R.string.guide_skip)).performClick()
        compose.onNodeWithTag("first-run-guide").assertDoesNotExist()
    }

    @Test fun builtInTabsStayTouchableInANarrowWindowWithLargeText() {
        var selected by mutableStateOf<BarTab>(BarTab.Me)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                    AppBottomBar(
                        items = BUILT_IN_BOTTOM_BAR.items,
                        selected = selected,
                        meBadge = true,
                        onSelect = { selected = it },
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        BUILT_IN_BOTTOM_BAR.items.forEach { destination ->
            val tab = compose.onNodeWithTag("bar-tab-${destination.id}")
            val bounds = tab.getBoundsInRoot()
            assertTrue(bounds.right - bounds.left >= 48.dp && bounds.bottom - bounds.top >= 48.dp)
            tab.performTouchInput { click() }.assertIsSelected()
            assertEquals(BarTab.Destination(destination), selected)
        }
        compose.onNodeWithTag("bar-tab-me").performTouchInput { click() }.assertIsSelected()
        compose.onNodeWithTag("me-update-dot", useUnmergedTree = true).assertIsDisplayed()
        val bar = compose.onNodeWithTag("bottom-bar").captureToImage().asAndroidBitmap()
        ScreenshotCapture.save(bar, routeScreenshot("bar-built-in-320-large-text"))
    }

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
        compose.onNodeWithText(text(R.string.guide_next)).performClick()
        compose.onNodeWithTag("first-run-preview").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_scope_current), useUnmergedTree = true).performScrollTo().assertIsDisplayed()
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
        compose.onNodeWithTag("first-run-navigation").assertIsDisplayed()
        compose.onNodeWithTag("layout-drawer").assertIsSelected()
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
        listOf("scope", "theme", "layout", "daily").forEach { page ->
            compose.onNodeWithText(text(R.string.guide_next)).performClick()
            compose.onNodeWithTag("first-run-$page").assertIsDisplayed()
        }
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
        compose.onNodeWithTag("first-run-animation-0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_demo_import)).performScrollTo().performClick()
        compose.onNodeWithTag("first-run-animation-1").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.guide_done)).performClick()
        assertTrue(finished)
    }

    @Test fun eachIllustrationMovesAndPausesWithoutLosingItsFrame() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val captures = InstrumentationRegistry.getArguments().getString("captureFrames") == "true"
        val cn = AppLocale.wrap(context, AppLanguage.Chinese)
        var step by mutableStateOf(GuideStep.Import)
        var paused by mutableStateOf(false)
        var active by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalContext provides cn, LocalConfiguration provides cn.resources.configuration,
                LocalResources provides cn.resources) {
                ClassScheduleTheme(ThemeMode.Light, ThemeAccent.Green) {
                    key(step) {
                        GuideAnimation(step, active, paused, stringResource(step.titleRes),
                            Modifier.fillMaxWidth().aspectRatio(320f / 224f).testTag("art"))
                    }
                }
            }
        }
        val node = compose.onNodeWithTag("art")
        fun frame() = node.captureToImage().asAndroidBitmap()
        fun advance(ms: Long) {
            compose.mainClock.advanceTimeBy(ms, ignoreFrameDuration = true)
            compose.waitForIdle()
        }
        for (demo in GuideStep.entries) {
            step = demo
            paused = false
            active = true
            advance(48)
            node.assertContentDescriptionEquals(cn.getString(demo.titleRes))
            val first = frame()
            if (captures) {
                val folder = File(context.filesDir, "guide-frames/${demo.ordinal}").apply { mkdirs() }
                repeat(GUIDE_LOOP_MS / 80) { i ->
                    val bitmap = frame()
                    File(folder, "$i.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    advance(80)
                }
            }
            advance(GUIDE_LOOP_MS * 4L / 5)
            val later = frame()
            assertTrue("$demo should show the outcome", !first.sameAs(later))
            paused = true
            advance(48)
            val stopped = frame()
            assertTrue("$demo jumped when paused", stopped.sameAs(later))
            advance(2000)
            assertTrue("$demo moved while paused", stopped.sameAs(frame()))
            paused = false
            advance(GUIDE_LOOP_MS / 4L)
            assertTrue("$demo did not resume", !stopped.sameAs(frame()))
            advance(GUIDE_LOOP_MS * 3L / 4)
            assertTrue("$demo did not loop back to its outcome", stopped.sameAs(frame()))
            active = false
            advance(48)
            val hidden = frame()
            advance(1504)
            assertTrue("$demo should be idle off screen", hidden.sameAs(frame()))
        }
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

    @Test fun routeChangesKeepTheSourceUnderTheNewPageAndRestoreTabState() {
        var route by mutableStateOf("a")
        val previousColor = Color(0xFF183C2B)
        val nextColor = Color(0xFF56374A)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark, ThemeAccent.Purple) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("route-viewport")) {
                    AnimatedRoutes(route, routeKey = { it }, movesForward = { from, to -> to > from }) { page ->
                        var clicks by rememberSaveable { mutableStateOf(0) }
                        Column(Modifier.fillMaxSize().background(if (page == "a") previousColor else nextColor).testTag("route-$page")) {
                            Button(onClick = { clicks++ }, modifier = Modifier.testTag("route-counter-$page")) {
                                Text("$clicks")
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("route-counter-a").performClick()
        compose.mainClock.autoAdvance = false
        route = "b"
        compose.mainClock.advanceTimeBy(48)
        val entering = compose.onNodeWithTag("route-b").fetchSemanticsNode().boundsInRoot.left
        assertTrue("Incoming route should move from the right, left=$entering", entering > 0f)
        val frame = compose.onNodeWithTag("route-viewport").captureToImage().asAndroidBitmap()
        assertEquals(android.graphics.Color.rgb(24, 60, 43), frame.getPixel(1, frame.height / 2))
        ScreenshotCapture.save(frame, routeScreenshot("dark-mid-transition"))
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("route-a").assertDoesNotExist()
        route = "a"
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("1").assertIsDisplayed()
    }

    @Test fun rapidRouteInterruptionKeepsLatestRouteOnTopWithoutGhosting() {
        var route by mutableStateOf("a")
        val colorA = Color(0xFF183C2B)
        val colorB = Color(0xFF56374A)
        val colorC = Color(0xFF1B3A5C)
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Dark) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("interrupt-viewport")) {
                    AnimatedRoutes(route, routeKey = { it }, movesForward = { from, to -> to > from }) { page ->
                        val bg = when (page) {
                            "a" -> colorA
                            "b" -> colorB
                            else -> colorC
                        }
                        Box(Modifier.fillMaxSize().background(bg).testTag("interrupt-$page"))
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        route = "b"
        compose.mainClock.advanceTimeBy(64)
        // Interrupt mid-flight to a third route and then jump right back to A.
        route = "c"
        compose.mainClock.advanceTimeBy(110)
        val midFrame = compose.onNodeWithTag("interrupt-viewport").captureToImage().asAndroidBitmap()
        // Past the 90ms fade-in ramp, the center pixel must be solid C (no ghosting from B above C).
        assertEquals(android.graphics.Color.rgb(27, 58, 92), midFrame.getPixel(midFrame.width / 2, midFrame.height / 2))
        route = "a"
        compose.mainClock.advanceTimeBy(110)
        val backFrame = compose.onNodeWithTag("interrupt-viewport").captureToImage().asAndroidBitmap()
        assertEquals(android.graphics.Color.rgb(24, 60, 43), backFrame.getPixel(backFrame.width / 2, backFrame.height / 2))
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("interrupt-a").assertIsDisplayed()
        compose.onNodeWithTag("interrupt-b").assertDoesNotExist()
        compose.onNodeWithTag("interrupt-c").assertDoesNotExist()
    }

    private fun routeScreenshot(name: String): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return File(context.filesDir, "navigation-qa/$name.png")
    }

    private fun guideActions(
        appLayout: (AppLayoutSelection?) -> Unit = {},
        totalSchedule: (Boolean) -> Unit = {},
        themeMode: (ThemeMode) -> Unit = {},
        themeAccent: (ThemeAccent) -> Unit = {},
        eventReminder: (Boolean) -> Unit = {},
    ) = GuidePreferenceActions(
        appLayout = appLayout,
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
