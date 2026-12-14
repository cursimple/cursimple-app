package com.x500x.cursimple.app

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.app.util.LogCleanupScheduler
import com.x500x.cursimple.app.util.LogCategory
import com.x500x.cursimple.app.util.LogExporter
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.UUID

class LogCleanupSettingsUiTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val testName = "log-settings-${UUID.randomUUID()}"
    private val isolated = object : ContextWrapper(context) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences(testName, mode)
        override fun getCacheDir() = File(context.cacheDir, testName)
    }

    @After fun restore() {
        LogCleanupScheduler.schedule(context)
        context.deleteSharedPreferences(testName)
        isolated.cacheDir.deleteRecursively()
    }

    @Test fun togglePersistsAcrossReentryAndDisabledCleanupPreservesExports() {
        val visible = mutableStateOf(true)
        val dark = InstrumentationRegistry.getArguments().getString("qaDark") == "true"
        val language = InstrumentationRegistry.getArguments().getString("qaLanguage") ?: "zh-CN"
        val resources = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
        }).resources
        val expired = File(isolated.cacheDir, "logs/old.txt")
        expired.parentFile!!.mkdirs()
        expired.writeText("fixture")
        assertTrue(expired.setLastModified(1_000L))
        compose.setContent {
            val density = if (dark) Density(LocalWindowInfo.current.containerSize.width / 320f, 1.3f) else LocalDensity.current
            CompositionLocalProvider(LocalContext provides isolated, LocalDensity provides density, LocalResources provides resources) {
                ClassScheduleTheme(
                    themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
                    themeAccent = if (dark) ThemeAccent.Blue else ThemeAccent.Green,
                ) {
                    Surface {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (visible.value) AdvancedLogsSection()
                        }
                    }
                }
            }
        }
        val toggle = compose.onNodeWithText(resources.getString(R.string.settings_dev_log_auto_cleanup_title))
        toggle.assertIsDisplayed().assertIsOn()
        if (Build.VERSION.SDK_INT >= 26 && InstrumentationRegistry.getArguments().getString("captureLogs") == "true") {
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            File(context.cacheDir, "log-settings-$dark.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            image.recycle()
        }
        compose.onNodeWithText(resources.getString(R.string.settings_dev_log_categories_title)).performClick()
        compose.onNodeWithText(resources.getString(R.string.settings_dev_log_categories_hint)).assertIsDisplayed()
        if (Build.VERSION.SDK_INT >= 26 && InstrumentationRegistry.getArguments().getString("captureLogs") == "true") {
            compose.waitForIdle()
            instrumentation.waitForIdleSync()
            val image = instrumentation.uiAutomation.takeScreenshot()
            File(context.cacheDir, "log-categories-$dark.png").outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            image.recycle()
        }
        for (category in LogCategory.entries) {
            compose.onNodeWithText(resources.getString(category.labelRes)).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithContentDescription(resources.getString(R.string.settings_close)).performClick()
        compose.onNodeWithText(resources.getString(R.string.settings_dev_log_categories_hint)).assertDoesNotExist()
        toggle.performClick().assertIsOff()
        assertFalse(LogCleanupScheduler.isEnabled(isolated))
        compose.runOnIdle { visible.value = false }
        compose.waitForIdle()
        LogCleanupScheduler.schedule(isolated)
        assertTrue(runBlocking { LogExporter.clearExpiredLogs(isolated) })
        assertTrue(expired.isFile)
        compose.runOnIdle { visible.value = true }
        toggle.assertIsOff()
        compose.onNodeWithText(resources.getString(R.string.settings_dev_clear_logs_title)).performScrollTo().performClick()
        compose.onNodeWithText(resources.getString(R.string.settings_dev_clear_logs_confirm)).assertIsDisplayed()
        compose.onNodeWithText(resources.getString(R.string.settings_cancel)).performClick()
        assertTrue(expired.isFile)
        toggle.performScrollTo().performClick().assertIsOn()
        assertTrue(LogCleanupScheduler.isEnabled(isolated))
        assertTrue(runBlocking { LogExporter.clearExpiredLogs(isolated) })
        assertFalse(expired.exists())
    }
}
