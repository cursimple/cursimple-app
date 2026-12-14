package com.x500x.cursimple.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.*
import com.x500x.cursimple.core.kernel.HiddenToolsActivation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File

/** Opt-in verification of the main app's About page, independent of component pages. */
class MainAboutChannelUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private fun enabled() = args.getString("mainAboutQa") == "true"
    private val language get() = if (args.getString("qaLanguage") == "en") AppLanguage.English else AppLanguage.Chinese
    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled()) return
            instrumentation.runOnMainSync { android.graphics.HardwareRenderer.setDrawingEnabled(true) }
            runBlocking { DataStoreUserPreferencesRepository(context).apply {
                setDisclaimerAccepted(true); setFirstRunGuideCompleted(true); setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                markIslandStartupPromptShown(); markNotificationPermissionStartupAsked(); setTermStartUserDecided(true)
                setAdvancedToolsEnabled(false); setAutoUpdateEnabled(false); setBetaUpdatesEnabled(false)
                setAppLanguage(language)
                setThemeMode(if (args.getString("qaDark") == "true") ThemeMode.Dark else ThemeMode.Light)
                setThemeAccent(if (args.getString("qaDark") == "true") ThemeAccent.Blue else ThemeAccent.Green)
            } }
            AppLocale.cache(context, language)
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @Test fun testingBuildShowsTestingBadgeWhenBetaUpdatesAreOff() {
        assumeTrue(enabled())
        assumeTrue(BuildConfig.RELEASE_CHANNEL == "beta")
        val activity = compose.activity
        openAbout()
        compose.onAllNodesWithText(activity.getString(R.string.about_channel_beta)).onFirst().assertIsDisplayed()
        compose.onAllNodesWithText(activity.getString(R.string.about_channel_stable)).assertCountEquals(0)
        compose.onAllNodesWithText("v${BuildConfig.VERSION_NAME}").onFirst().assertIsDisplayed()
        capture("channel")
    }

    @Test fun websiteAndVersionAreSeparateFromTheReleaseBadge() {
        assumeTrue(enabled())
        openAbout()
        val version = compose.onNodeWithTag("about-version").assertIsDisplayed().assertHasClickAction()
        val channel = compose.onNodeWithText(text(releaseChannelLabel())).assertIsDisplayed().assertHasNoClickAction()
        assertTrue(version.fetchSemanticsNode().boundsInRoot.right < channel.fetchSemanticsNode().boundsInRoot.left)
        val website = compose.onNodeWithText(text(R.string.about_link_website)).assertIsDisplayed().assertHasClickAction()
        website.assertTextContains("cursimple.github.io")
        capture("overview")
        val urls = mutableListOf<String>()
        val monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_VIEW) return null
                intent.dataString?.let(urls::add)
                return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
            }
        }
        instrumentation.addMonitor(monitor)
        try {
            website.performClick()
            compose.runOnIdle { assertEquals(listOf(CURSIMPLE_WEBSITE_URL), urls) }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test fun diagnosticsAppearAsASeparateEntryAfterTappingOnlyTheVersion() {
        assumeTrue(enabled())
        openAbout()
        val diagnostics = compose.onNodeWithText(text(R.string.settings_advanced_title))
        diagnostics.assertDoesNotExist()
        val version = compose.onNodeWithTag("about-version")
        repeat(HiddenToolsActivation.TAP_TARGET - 1) { version.performClick() }
        diagnostics.assertDoesNotExist()
        version.performClick()
        compose.waitUntil(10_000) { diagnostics.isDisplayed() }
        diagnostics.assertIsDisplayed().assertTextContains(text(R.string.about_diagnostics_enabled))
        version.assertHasNoClickAction()
        capture("diagnostics-enabled")
        diagnostics.performClick()
        compose.onNodeWithText(text(R.string.settings_dest_dev_logs)).performScrollTo().assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        diagnostics.assertIsDisplayed()
    }

    @Test fun technicalDetailsOpenSeparatelyAndReturnToAbout() {
        assumeTrue(enabled())
        openAbout()
        compose.onNodeWithText(text(R.string.about_runtime_title)).assertDoesNotExist()
        val details = compose.onNode(hasText(text(R.string.about_details_title)) and hasClickAction())
        details.performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.about_runtime_title)).performScrollTo().assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        details.assertIsDisplayed()
    }

    private fun text(res: Int) = compose.activity.getString(res)

    private fun openAbout() {
        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(text(R.string.screen_about)).performClick()
    }

    private fun capture(name: String) {
        compose.waitForIdle(); instrumentation.waitForIdleSync(); Thread.sleep(300)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val file = File(context.filesDir, "main-about/${args.getString("qaVariant") ?: "normal"}-$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
