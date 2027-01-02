package com.x500x.cursimple.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ai.AiImportPreset
import com.x500x.cursimple.app.reminder.ForceStopMonitor
import com.x500x.cursimple.core.data.AppLanguage
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate

/** Exercises the real settings route on a dedicated emulator. */
class AiImportSettingsLayoutUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val enabled get() = args.getString("aiSettingsLayoutQa") == "true"
    private val dark get() = args.getString("qaDark") == "true"
    private val variant get() = if (dark) "narrow-dark-en" else "phone-light-zh"

    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled) return
            val preferences = DataStoreUserPreferencesRepository(context)
            val language = if (dark) AppLanguage.English else AppLanguage.Chinese
            val previousLanguage = AppLocale.current(context)
            val quickSettings = context.getSharedPreferences("settings_ui", Context.MODE_PRIVATE)
            val quickSelection = quickSettings.getString("quick_ids", null)
            runBlocking {
                val snapshot = preferences.exportBackupSnapshot()
                val saved = preferences.preferencesFlow.first()
                restore = {
                    runBlocking {
                        preferences.restoreBackupSnapshot(snapshot)
                        preferences.setDebugForcedDateTime(saved.debugForcedDateTime)
                        preferences.setDrawerLayout(saved.drawerLayout)
                        preferences.setAiImportSettings(
                            saved.aiImportApiUrl, saved.aiImportApiKey, saved.aiImportModel, saved.aiImportTimeoutSeconds,
                        )
                    }
                    quickSettings.edit().putString("quick_ids", quickSelection).apply()
                    AppLocale.cache(context, previousLanguage)
                }
                preferences.setDisclaimerAccepted(true)
                preferences.setFirstRunGuideCompleted(true)
                preferences.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                preferences.markIslandStartupPromptShown()
                preferences.markNotificationPermissionStartupAsked()
                preferences.setTermStartDate(LocalDate.of(2026, 9, 7))
                preferences.setTermStartUserDecided(true)
                preferences.setAutoUpdateEnabled(false)
                preferences.setDebugForcedDateTime(java.time.LocalDateTime.of(2026, 9, 15, 10, 0))
                preferences.setAppLayout(null)
                preferences.setDrawerLayout(com.x500x.cursimple.core.data.navigation.DrawerLayout.DEFAULT)
                preferences.setAppLanguage(language)
                preferences.setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                preferences.setThemeAccent(if (dark) ThemeAccent.Purple else ThemeAccent.Green)
                preferences.setAiImportSettings("", "", "", 120)
            }
            quickSettings.edit().remove("quick_ids").apply()
            AppLocale.cache(context, language)
            ForceStopMonitor.markPrompted(context)
        }

        private var restore: (() -> Unit)? = null

        override fun after() {
            restore?.invoke()
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @Test fun actualToolbarKeepsTheFirstTimetableRowClear() {
        assumeTrue(enabled)
        val preferences = DataStoreUserPreferencesRepository(context)
        runBlocking {
            preferences.setScheduleBannerEnabled(true)
            preferences.setScheduleBannerSolarTermsEnabled(true)
            preferences.setDebugForcedDateTime(java.time.LocalDateTime.of(2026, 12, 22, 19, 55))
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("schedule-hint-banner").fetchSemanticsNodes().isNotEmpty() }
        val banner = compose.onNodeWithTag("schedule-hint-banner").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val grid = compose.onNodeWithTag("schedule-grid").fetchSemanticsNode().boundsInRoot
        val menu = compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).fetchSemanticsNode().boundsInRoot
        val add = compose.onNodeWithContentDescription(text(R.string.main_add_to_schedule)).fetchSemanticsNode().boundsInRoot
        assertTrue(banner.contains(menu.center) && banner.contains(add.center))
        assertEquals(grid.left, banner.left, 1f)
        assertEquals(grid.right, banner.right, 1f)
        val dismiss = compose.onNodeWithTag("schedule-banner-dismiss").assertIsDisplayed().fetchSemanticsNode()
        val minTouch = 48f * compose.activity.resources.displayMetrics.density
        assertTrue(dismiss.touchBoundsInRoot.width >= minTouch - 1f && dismiss.touchBoundsInRoot.height >= minTouch - 1f)
        capture("toolbar")
        val firstPeriod = compose.onNode(
            hasTestTag("schedule-time-column") and hasAnyAncestor(hasTestTag("schedule-current-week")),
            useUnmergedTree = true,
        ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        assertTrue("Banner $banner overlaps first period at $firstPeriod", banner.bottom <= firstPeriod)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text(com.x500x.cursimple.core.kernel.R.string.solar_term_tip_winter_solstice), useUnmergedTree = true)
            .assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val description = layouts.single()
        assertTrue((0 until description.lineCount).none(description::isLineEllipsized))
        compose.onNodeWithTag("schedule-banner-dismiss").performClick()
        compose.onNodeWithTag("schedule-hint-banner").assertDoesNotExist()
        assertEquals(grid, compose.onNodeWithTag("schedule-grid").fetchSemanticsNode().boundsInRoot)
        runBlocking { preferences.setDebugForcedDateTime(java.time.LocalDateTime.of(2026, 9, 25, 19, 55)) }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("schedule-hint-banner").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("schedule-hint-banner").performTouchInput {
            swipeRight(startX = width * 0.18f, endX = width * 0.88f)
        }
        compose.onNodeWithTag("schedule-hint-banner").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithTag("drawer-ai").assertIsDisplayed()
    }

    @Test fun quickPromptKeepsHeaderVisibleAndComposerAboveKeyboard() {
        assumeTrue(enabled)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithTag("drawer-ai").performScrollTo().performClick()
        startFreshConversation()
        val header = compose.onNodeWithTag("ai-chat-history")
        val originalTop = header.fetchSemanticsNode().boundsInWindow.top
        compose.onNodeWithTag("ai-chat-quick-2").performScrollTo().performClick()
        val prompt = compose.onNodeWithTag("ai-schedule-prompt")
        prompt.assertTextContains(text(R.string.ai_chat_quick_explain))
        val decor = compose.activity.window.decorView
        compose.waitUntil(10_000) {
            var ime = 0
            instrumentation.runOnMainSync {
                ime = ViewCompat.getRootWindowInsets(decor)?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
            }
            ime > 0
        }
        capture("keyboard")
        val bottom = compose.onNodeWithTag("ai-chat-composer").fetchSemanticsNode().boundsInWindow.bottom
        header.assertIsDisplayed()
        assertEquals(originalTop, header.fetchSemanticsNode().boundsInWindow.top, 1f)
        compose.runOnIdle {
            val ime = checkNotNull(ViewCompat.getRootWindowInsets(decor)).getInsets(WindowInsetsCompat.Type.ime())
            val gap = decor.height - ime.bottom - bottom
            assertTrue("Composer gap above IME is $gap px", gap in -1f..(24f * decor.resources.displayMetrics.density))
        }
        compose.onNodeWithTag("ai-schedule-send").assertIsDisplayed().assertIsEnabled()
        prompt.performTextReplacement("")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
    }

    @Test fun drawerAssistantKeepsADraftAcrossNavigationAndBackReturnsToSchedule() {
        assumeTrue(enabled)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithTag("drawer-ai").performScrollTo().assertIsDisplayed()
        capture("drawer")
        val config = compose.activity.resources.configuration
        if (config.screenHeightDp >= 700 && config.screenWidthDp >= 320 && config.fontScale <= 1.3f) {
            val theme = compose.onNodeWithText(text(R.string.main_drawer_theme_shortcut)).assertIsDisplayed()
            val background = compose.onNodeWithText(text(R.string.main_drawer_background_shortcut)).assertIsDisplayed()
            assertEquals(theme.fetchSemanticsNode().boundsInRoot.top, background.fetchSemanticsNode().boundsInRoot.top, 1f)
            compose.onNodeWithText(text(R.string.main_drawer_update_shortcut)).assertIsDisplayed()
        }
        compose.onNodeWithTag("drawer-ai").performClick()
        startFreshConversation()
        capture("assistant")
        compose.onNodeWithTag("ai-chat-history").performClick()
        compose.onNodeWithTag("ai-history-search").assertIsDisplayed()
        compose.onNodeWithTag("ai-history-back").performClick()
        compose.onNodeWithTag("ai-schedule-prompt").performTextReplacement("Friday classes")
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithTag("drawer-schedule").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-chat-screen").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithTag("drawer-ai").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-schedule-prompt").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ai-schedule-prompt").assertTextContains("Friday classes").performTextReplacement("")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        androidx.test.espresso.Espresso.pressBack()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("schedule-grid").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("schedule-grid").assertIsDisplayed()
    }

    @Test fun realSettingsFillTheViewportAndKeepTheProviderDialogCentered() {
        assumeTrue(enabled)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(text(R.string.screen_settings)).performClick()
        val entry = compose.onAllNodesWithText(text(R.string.settings_ai_import_chat_entry))
        compose.waitUntil(10_000) { entry.fetchSemanticsNodes().isNotEmpty() }
        entry[0].performScrollTo().assertTextContains(text(R.string.screen_ai_assistant))
        capture("settings-entry")
        entry[0].performClick()
        startFreshConversation()
        compose.onNodeWithText(text(R.string.ie_go_configure)).performScrollTo().performClick()

        val url = compose.onNodeWithTag("ai-settings-url")
        url.assertIsDisplayed()
        val root = compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxBy { it.size.height }.boundsInRoot
        val field = url.fetchSemanticsNode().boundsInRoot
        val density = compose.activity.resources.displayMetrics.density
        assertEquals(root.center.x, field.center.x, 2f)
        assertEquals(16f * density, field.left - root.left, 2f)
        compose.onNodeWithText(text(R.string.main_term_start_missing_title)).assertDoesNotExist()
        capture("settings")

        compose.onNodeWithText(text(R.string.settings_ai_provider)).performClick()
        val dialog = compose.onNodeWithTag("ai-provider-dialog").assertIsDisplayed()
        val dialogBounds = dialog.fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, dialogBounds.center.x, 2f)
        assertEquals(minOf(root.width - 32f * density, 400f * density), dialogBounds.width, 2f)
        val inProviderDialog = hasAnyAncestor(hasTestTag("ai-provider-dialog"))
        AiImportPreset.entries.forEach { preset ->
            val provider = compose.onNode(inProviderDialog and hasText(text(preset.labelRes))).performScrollTo()
            provider.assertIsDisplayed()
            assertTrue(provider.fetchSemanticsNode().boundsInRoot.height >= 48f * density - 1f)
            compose.onNode(inProviderDialog and hasText(preset.model), useUnmergedTree = true).assertDoesNotExist()
        }
        compose.onNode(inProviderDialog and hasText(text(R.string.settings_ai_provider_deepseek))).performScrollTo()
        capture("providers")

        androidx.test.espresso.Espresso.pressBack()
        dialog.assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_ai_provider)).performClick()
        compose.onNode(inProviderDialog and hasText(text(AiImportPreset.Qwen.labelRes))).performScrollTo().performClick()
        dialog.assertDoesNotExist()
        url.assertTextContains(AiImportPreset.Qwen.endpoint)
        compose.onNodeWithTag("ai-settings-model").assertTextContains(AiImportPreset.Qwen.model)
        url.performTextReplacement("http://example.org/v1")
        compose.onNodeWithText(text(R.string.settings_ai_address_invalid)).assertIsDisplayed()
        val save = compose.onNodeWithText(text(R.string.settings_save)).assertIsDisplayed()
        save.assertIsNotEnabled()
        assertTrue(save.fetchSemanticsNode().size.height >= 48f * density - 1f)
    }

    @Test fun importEntryOpensChatBeforePickingAnImageAndSettingsReturnsToChat() {
        assumeTrue(enabled)
        openFreshChat()
        compose.onNodeWithTag("ai-chat-screen").assertIsDisplayed()
        compose.onNodeWithTag("ai-schedule-prompt").assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-attach").assertIsNotEnabled()
        val configure = compose.onNodeWithText(text(R.string.ie_go_configure)).assertIsDisplayed()
        val composer = compose.onNodeWithTag("ai-chat-composer").fetchSemanticsNode().boundsInRoot
        assertTrue(configure.fetchSemanticsNode().boundsInRoot.bottom <= composer.top)
        capture("chat")
        configure.performClick()
        compose.onNodeWithTag("ai-settings-url").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-settings-url").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("ai-chat-screen").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-chat-screen").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithTag("ai-chat-screen").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.ie_ai_panel_title)).assertIsDisplayed()
    }

    @Test fun assistantOpensRealPermissionPageAndBackRestoresChatAndImport() {
        assumeTrue(enabled)
        val before = readPermissionState(compose.activity)
        openFreshChat()
        val prompt = if (dark) "Open notification permissions" else "帮我开启通知权限"
        requestSetting(prompt)
        capture("permission-prompt")
        compose.onNodeWithTag("ai-setting-open").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text(R.string.settings_permission_notification)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("ai-chat-screen").assertDoesNotExist()
        capture("permissions")
        androidx.test.espresso.Espresso.pressBack()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-chat-screen").fetchSemanticsNodes().isNotEmpty() }
        assertMessage(prompt)
        assertEquals(before, readPermissionState(compose.activity))
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithText(text(R.string.ie_ai_panel_title)).assertIsDisplayed()
    }

    @Test fun themeAndTermManagementOpenInPlaceAndReturnToTheConversation() {
        assumeTrue(enabled)
        openFreshChat()
        fun open(prompt: String) {
            requestSetting(prompt)
            compose.onNodeWithTag("ai-setting-open").performClick()
        }
        val theme = if (dark) "Open light mode" else "帮我切换深色模式"
        open(theme)
        compose.onNodeWithText(text(R.string.main_theme_dark)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.main_close)).performClick()
        val prefs = DataStoreUserPreferencesRepository(context)
        assertEquals(if (dark) ThemeMode.Dark else ThemeMode.Light, runBlocking { prefs.preferencesFlow.first().themeMode })
        val management = if (dark) "Open manage terms" else "打开学期管理"
        open(management)
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text(R.string.term_mgmt_title)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ai-chat-screen").assertDoesNotExist()
        androidx.test.espresso.Espresso.pressBack()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-chat-screen").fetchSemanticsNodes().isNotEmpty() }
        assertMessage(management)
        assertMessage(theme)
    }

    private fun requestSetting(prompt: String) {
        compose.onNodeWithTag("ai-schedule-prompt").performTextReplacement(prompt)
        compose.onNodeWithTag("ai-schedule-send").assertIsDisplayed().assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-setting-open").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun assertMessage(prompt: String) {
        compose.onNode(hasAnyAncestor(hasTestTag("ai-chat-transcript")) and hasText(prompt))
            .performScrollTo().assertIsDisplayed()
    }

    private fun openFreshChat() {
        compose.onNodeWithContentDescription(text(R.string.main_add_to_schedule)).performClick()
        compose.onNodeWithText(text(R.string.main_import_export)).performClick()
        compose.onNodeWithText(text(R.string.ie_ai_panel_title)).performScrollTo().performClick()
        startFreshConversation()
    }

    private fun startFreshConversation() {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("ai-chat-screen").fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodesWithTag("ai-chat-transcript").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("ai-chat-new").performClick()
        }
        compose.onNodeWithTag("ai-chat-welcome").assertIsDisplayed()
    }

    private fun text(res: Int): String = compose.activity.getString(res)

    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "ai-settings-layout/$variant-$name.png"))
    }
}
