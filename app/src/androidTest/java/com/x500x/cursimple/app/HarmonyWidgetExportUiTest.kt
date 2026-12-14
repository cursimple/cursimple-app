package com.x500x.cursimple.app

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.app.util.buildHarmonyWidgetExport
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class HarmonyWidgetExportUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val course = CourseItem(
        id = "example", title = "课堂", location = "原教室", weeks = listOf(1),
        time = CourseTimeSlot(1, 1, 2), reminderStartTime = "08:12:30", reminderEndTime = "09:40:30",
    )
    private fun prepare() = buildHarmonyWidgetExport(
        LocalDate.of(2026, 9, 7), null, listOf(course), null, emptyList(),
        HolidayCalendarSettings.NONE, ZoneId.of("Asia/Shanghai"),
    )

    @Test fun lightCancel() = exercise(ThemeMode.Light, ThemeAccent.Green, false, Locale.SIMPLIFIED_CHINESE)
    @Test fun darkSaveAfterPickerCancellation() = exercise(ThemeMode.Dark, ThemeAccent.Blue, true, Locale.ENGLISH)

    @Test fun missingTermDoesNotOpenThePickerAndCanBeRetried() {
        val export = context.getString(R.string.widget_harmony_export)
        val save = context.getString(R.string.widget_harmony_save)
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        compose.setContent {
            ClassScheduleTheme(ThemeMode.Light) {
                HarmonyWidgetExportButton {
                    if (attempts.incrementAndGet() == 1) {
                        buildHarmonyWidgetExport(
                            null, null, listOf(course), null, emptyList(), HolidayCalendarSettings.NONE,
                            ZoneId.of("Asia/Shanghai"),
                        )
                    } else prepare()
                }
            }
        }
        compose.onNodeWithText(export).performClick()
        compose.waitUntil(10_000) {
            attempts.get() == 1 && compose.onAllNodes(hasText(export) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(save).assertDoesNotExist()
        compose.onNodeWithText(export).assertIsEnabled().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(save).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(context.getString(R.string.main_cancel)).performClick()
    }

    private fun exercise(mode: ThemeMode, accent: ThemeAccent, save: Boolean, locale: Locale) {
        val resources = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(locale) },
        ).resources
        val destination = File.createTempFile("card", ".json", context.cacheDir)
        var launches = 0
        val picker = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <Input, Output> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<Input, Output>,
                    input: Input, options: ActivityOptionsCompat?,
                ) {
                    val intent = contract.createIntent(context, input)
                    assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
                    assertEquals("application/json", intent.type)
                    assertEquals("CurSimple.widget.json", intent.getStringExtra(Intent.EXTRA_TITLE))
                    launches++
                    dispatchResult(requestCode, if (launches == 1) null else Uri.fromFile(destination))
                }
            }
        }
        try {
            compose.setContent {
                CompositionLocalProvider(
                    LocalActivityResultRegistryOwner provides picker,
                    LocalResources provides resources,
                    LocalDensity provides Density(LocalDensity.current.density, 1.3f),
                ) {
                    ClassScheduleTheme(mode, accent) { HarmonyWidgetExportButton(::prepare) }
                }
            }
            val saveLabel = resources.getString(R.string.widget_harmony_save)
            compose.onNodeWithText(resources.getString(R.string.widget_harmony_export)).performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(saveLabel).fetchSemanticsNodes().isNotEmpty() }
            val summary = resources.getQuantityString(R.plurals.widget_harmony_count, 1, 1)
            compose.onNode(hasText("$summary\n\n${resources.getString(R.string.widget_harmony_preview)}")).assertIsDisplayed()
            compose.onNodeWithText(saveLabel).assertIsDisplayed()
            compose.waitForIdle()
            ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, "widget-qa/harmony-$mode.png"))
            assertEquals(0, launches)
            if (save) {
                compose.onNodeWithText(saveLabel).performClick()
                compose.waitForIdle()
                assertEquals(0L, destination.length())
                compose.onNodeWithText(saveLabel).performClick()
            } else {
                compose.onNodeWithText(resources.getString(R.string.main_cancel)).performClick()
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText(saveLabel).fetchSemanticsNodes().isEmpty() }
            assertEquals(if (save) 2 else 0, launches)
            assertArrayEquals(if (save) prepare().bytes else byteArrayOf(), destination.readBytes())
        } finally {
            destination.delete()
        }
    }
}
