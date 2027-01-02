package com.x500x.cursimple.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.notice.NoticeDisplayTarget
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.app.util.LogCategory
import com.x500x.cursimple.core.data.ClassNoticePreferences
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.plugin.logging.*
import com.x500x.cursimple.feature.plugin.PluginLogScreen
import com.x500x.cursimple.feature.plugin.R as PluginR
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.util.Locale

class DiagnosticSettingsUiTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val args = InstrumentationRegistry.getArguments()
    private val dark = args.getString("qaDark") == "true"
    private val resources = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(Locale.forLanguageTag(args.getString("qaLanguage") ?: "zh-CN"))
    }).resources

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            val density = if (dark) Density(LocalWindowInfo.current.containerSize.width / 320f, 1.3f) else LocalDensity.current
            CompositionLocalProvider(LocalDensity provides density, LocalResources provides resources) {
                ClassScheduleTheme(
                    if (dark) ThemeMode.Dark else ThemeMode.Light,
                    if (dark) ThemeAccent.Blue else ThemeAccent.Green,
                ) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
                }
            }
        }
    }

    private fun text(id: Int) = compose.onNodeWithText(resources.getString(id))

    private fun capture(name: String) {
        if (Build.VERSION.SDK_INT < 26 || args.getString("captureLogs") != "true") return
        compose.waitForIdle()
        val image = if (name in setOf("clock", "date", "report")) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.waitForIdleSync()
            instrumentation.uiAutomation.takeScreenshot()
        } else {
            compose.onRoot().captureToImage().asAndroidBitmap()
        }
        File(context.cacheDir, "diag-$name-$dark.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }

    @Test fun categorySwitchesUpdateTheCountImmediately() {
        val enabled = mutableStateOf(LogCategory.entries.toSet())
        show {
            LogCategoriesDialog(enabled.value, { category, checked ->
                enabled.value = if (checked) enabled.value + category else enabled.value - category
            }, {})
        }
        for (category in LogCategory.entries) {
            val row = text(category.labelRes).performScrollTo().assertIsDisplayed().assertIsOn()
            row.assertHeightIsAtLeast(48.dp).performClick().assertIsOff()
        }
        compose.onNodeWithText(resources.getString(R.string.settings_dev_log_categories_subtitle, 0, LogCategory.entries.size)).assertIsDisplayed()
        assertTrue(enabled.value.isEmpty())
    }

    @Test fun menuTargetsAndSubpagesKeepTheirActions() {
        var page by mutableStateOf(SettingsDestination.DevHome)
        val initial = LocalDateTime.of(2026, 4, 13, 9, 25)
        var forced by mutableStateOf<LocalDateTime?>(initial)
        val preferences = ClassNoticePreferences()
        show {
            key(page) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (page) {
                        SettingsDestination.DevTime -> AdvancedTimeSection(forced) { forced = it }
                        SettingsDestination.DevNotice -> {
                            NoticeDisplayTestEntries { page = SettingsDestination.DevNoticeAod }
                            ClassNoticeTestRows(preferences)
                        }
                        SettingsDestination.DevNoticeAod -> NoticeDisplayTestSection(NoticeDisplayTarget.Aod, preferences)
                        SettingsDestination.DevAlarm -> AlarmTestSection()
                        SettingsDestination.DevData -> AdvancedDataSection(false, {}, {})
                        else -> AdvancedToolsSection(forced, {}, { page = it })
                    }
                }
            }
        }
        capture("menu")
        text(R.string.settings_dest_dev_logs).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SettingsDestination.DevLogs, page) }
        text(R.string.settings_dest_dev_time).performScrollTo().performClick()
        text(R.string.settings_dev_time_title).performClick()
        capture("date")
        text(R.string.diagnostics_next).performClick()
        capture("clock")
        text(R.string.settings_back).performClick()
        text(R.string.settings_cancel).performClick()
        compose.runOnIdle { assertEquals(initial, forced) }
        text(R.string.settings_dev_time_restore_title).performClick()
        compose.runOnIdle { assertEquals(null, forced) }
        text(R.string.settings_dev_time_title).performClick()
        text(R.string.diagnostics_next).performClick()
        compose.runOnIdle { assertEquals(null, forced) }
        text(R.string.settings_confirm).performClick()
        compose.runOnIdle {
            assertEquals(8, forced?.hour)
            assertEquals(0, forced?.minute)
            page = SettingsDestination.DevHome
        }
        text(R.string.settings_dest_dev_data).performScrollTo().performClick()
        text(R.string.settings_dev_files_title).assertIsOff()
        text(R.string.settings_dev_release_preview_title).performScrollTo().assertIsDisplayed()
        capture("data")
        compose.runOnIdle { page = SettingsDestination.DevHome }
        text(R.string.settings_dest_dev_alarm).performScrollTo().performClick()
        compose.onNodeWithTag("dev-alarm-trigger").assertIsEnabled()
        capture("alarm")
        text(R.string.settings_alarm_diagnostics_title).performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(resources.getString(R.string.settings_alarm_diagnostics_copy)).fetchSemanticsNodes().isNotEmpty()
        }
        text(R.string.settings_alarm_diagnostics_copy).assertIsDisplayed()
        text(R.string.alarm_diag_device).assertIsDisplayed()
        capture("report")
        compose.onNodeWithContentDescription(resources.getString(R.string.settings_close)).performClick()
        compose.runOnIdle { page = SettingsDestination.DevHome }
        text(R.string.settings_dest_dev_notice).performScrollTo().performClick()
        capture("notice")
        text(R.string.settings_dev_notice_sound_title).performScrollTo().assertIsDisplayed()
        text(R.string.notice_test_aod).performScrollTo().performClick()
        capture("aod")
        text(R.string.notice_test_send_delayed).performScrollTo().assertIsEnabled()
        text(R.string.settings_dev_notice_diagnostics_title).performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(resources.getString(R.string.settings_dev_notice_diagnostics_copy)).fetchSemanticsNodes().isNotEmpty()
        }
        text(R.string.settings_dev_notice_diagnostics_copy).assertIsDisplayed()
        compose.onNodeWithContentDescription(resources.getString(R.string.settings_close)).performClick()
    }

    @Test fun reportCanRetryAndScrollWithoutLosingActions() {
        val start = CompletableDeferred<Unit>()
        var attempts = 0
        show {
            DiagnosticReportSheet("Report", "Intro", "Copy", "Copied", "test", {}, { "fixture" }) {
                start.await()
                if (++attempts == 1) error("fixture")
                List(30) { "Field $it" to "Value $it" }
            }
        }
        text(R.string.settings_alarm_diagnostics_loading).assertIsDisplayed()
        start.complete(Unit)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(resources.getString(R.string.ie_retry)).fetchSemanticsNodes().isNotEmpty() }
        text(R.string.ie_retry).performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Copy").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Value 29").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Copy").assertIsDisplayed()
    }

    @Test fun liveLogFollowsOnlyAtTheTopAndKeepsOlderEventsAnchored() {
        val buffer = PluginLogBuffer()
        fun append(index: Long) = buffer.add(PluginLogEntry(
            index, 123456789L, PluginLogLevel.INFO, "sync.$index", PluginLogSource.Host,
            null, "sample", null, emptyMap(), null,
        ))
        for (index in 1L..24L) append(index)
        show { PluginLogScreen(onBack = {}, buffer = buffer) }
        compose.onNodeWithText("sync.24").assertIsDisplayed()
        compose.runOnIdle { append(25) }
        compose.onNodeWithText("sync.25").assertIsDisplayed()
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToKey(12L)
        val anchor = compose.onNodeWithText("sync.12").assertIsDisplayed()
        val before = anchor.fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { append(26) }
        assertEquals(before, anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top, 1f)
        list.performScrollToIndex(0)
        compose.runOnIdle { append(27) }
        compose.onNodeWithText("sync.27").assertIsDisplayed()
    }

    @Test fun liveLogFiltersAndClearConfirmationUseOnlyTheSelectedBuffer() {
        val buffer = PluginLogBuffer()
        val entry = PluginLogEntry(
            1L, 123456789L, PluginLogLevel.INFO, "schedule.preview.ready", PluginLogSource.Host,
            "trace-12345678", "test-schedule", null, mapOf("count" to "34"), null,
        )
        buffer.add(entry.copy(sequence = 2L, event = "plugin.render", source = PluginLogSource.PluginJs, level = PluginLogLevel.WARN))
        buffer.add(entry)
        show { PluginLogScreen(onBack = {}, buffer = buffer) }
        compose.runOnIdle { buffer.add(entry.copy(sequence = 3L, event = "new.live.event")) }
        compose.onNodeWithText("new.live.event").assertIsDisplayed()
        capture("plugin")
        text(PluginR.string.plugin_log_filter_all_sources).performClick()
        compose.onNode(hasText("host") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("plugin.render").assertDoesNotExist()
        text(PluginR.string.plugin_log_filter_all_levels).performClick()
        compose.onNodeWithText("WARN").performClick()
        text(PluginR.string.plugin_log_no_match).assertIsDisplayed()
        val more = compose.onNodeWithContentDescription(resources.getString(PluginR.string.plugin_log_actions))
        more.performClick()
        text(PluginR.string.plugin_log_action_clear).performClick()
        text(PluginR.string.plugin_log_clear_confirm).assertIsDisplayed()
        text(PluginR.string.plugin_action_cancel).performClick()
        assertEquals(3, buffer.snapshot().size)
        more.performClick()
        text(PluginR.string.plugin_log_action_clear).performClick()
        compose.onNode(hasText(resources.getString(PluginR.string.plugin_log_action_clear)) and hasClickAction()).performClick()
        text(PluginR.string.plugin_log_empty).assertIsDisplayed()
        assertTrue(buffer.snapshot().isEmpty())
    }
}
