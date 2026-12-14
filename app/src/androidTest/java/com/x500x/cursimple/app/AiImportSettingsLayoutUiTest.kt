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
                preferences.setAppLayout(null)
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

    @Test fun realSettingsFillTheViewportAndKeepTheProviderDialogCentered() {
        assumeTrue(enabled)
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(text(R.string.screen_settings)).performClick()
        val entry = compose.onAllNodesWithText(text(R.string.settings_quick_ai_import_value))
        compose.waitUntil(10_000) { entry.fetchSemanticsNodes().isNotEmpty() }
        entry[0].performScrollTo().assertTextContains(text(R.string.settings_dest_ai_import))
        capture("quick-settings")
        entry[0].performClick()
        startFreshConversation()
        compose.onNodeWithText(text(R.string.ie_go_configure)).performScrollTo().performClick()

        val url = compose.onNodeWithTag("ai-settings-url")
        url.assertIsDisplayed()
        val root = compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxBy { it.size.height }.boundsInRoot
        val field = url.fetchSemanticsNode().boundsInRoot
        val density = compose.activity.resources.displayMetrics.density
        assertEquals(root.center.x, field.center.x, 2f)
        assertEquals(52f * density, field.left - root.left, 2f)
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
        val save = compose.onNodeWithText(text(R.string.settings_save)).performScrollTo()
        save.assertIsNotEnabled()
        assertTrue(save.fetchSemanticsNode().size.height >= 48f * density - 1f)
    }

    @Test fun importEntryOpensChatBeforePickingAnImageAndSettingsReturnsToChat() {
        assumeTrue(enabled)
        openFreshChat()
        compose.onNodeWithTag("ai-chat-screen").assertIsDisplayed()
        compose.onNodeWithTag("ai-schedule-prompt").assertIsDisplayed()
        compose.onNodeWithTag("ai-chat-attach").assertIsNotEnabled()
        capture("chat")
        compose.onNodeWithText(text(R.string.ie_go_configure)).performClick()
        compose.onNodeWithTag("ai-settings-url").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("ai-chat-screen").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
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
