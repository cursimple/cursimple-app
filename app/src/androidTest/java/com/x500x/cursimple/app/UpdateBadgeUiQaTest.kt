package com.x500x.cursimple.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.update.AppUpdateAsset
import com.x500x.cursimple.app.update.AppUpdateInfo
import com.x500x.cursimple.app.update.UpdateAutoCheckSession
import com.x500x.cursimple.app.update.UpdatePollStore
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.data.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File
import java.time.LocalDate

/**
 * Checks the menu update badge and beta opt-in dialog on a dedicated emulator. Restores update
 * preferences afterward.
 */
class UpdateBadgeUiQaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun enabled() = InstrumentationRegistry.getArguments().getString("updateBadgeQa") == "true"
    private val repository get() = DataStoreUserPreferencesRepository(context)
    private var originalPreferences: UserPreferences? = null

    private val setup = object : ExternalResource() {
        override fun before() {
            if (!enabled()) return
            runBlocking {
                originalPreferences = repository.preferencesFlow.first()
                val dark = InstrumentationRegistry.getArguments().getString("updateQaDark") == "true"
                repository.apply {
                    setAppLayout(null)
                    setThemeMode(if (dark) ThemeMode.Dark else ThemeMode.Light)
                    setThemeAccent(if (dark) ThemeAccent.Blue else ThemeAccent.Green)
                    setDisclaimerAccepted(true)
                    setFirstRunGuideCompleted(true)
                    setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    markIslandStartupPromptShown()
                    markNotificationPermissionStartupAsked()
                    setTermStartDate(originalPreferences?.termStartDate ?: LocalDate.now().minusWeeks(1))
                    // Preserve the injected badge until the user opens the manual update check.
                    setAutoUpdateEnabled(false)
                    setUpdatePopupEnabled(false)
                    setBetaUpdatesEnabled(false)
                    setIgnoredUpdateVersionCode(null)
                    setMutedUpdateVersionCode(null)
                    setUpdateNotice(BuildConfig.VERSION_CODE + 100, "9.9.9")
                }
            }
            com.x500x.cursimple.app.reminder.ForceStopMonitor.markPrompted(context)
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @After fun restore() {
        val original = originalPreferences ?: return
        runBlocking {
            repository.setAppLayout(original.appLayout)
            repository.setThemeMode(original.themeMode)
            repository.setThemeAccent(original.themeAccent)
            repository.setTermStartDate(original.termStartDate)
            repository.setBetaUpdatesEnabled(original.betaUpdatesEnabled)
            repository.setAutoUpdateEnabled(original.autoUpdateEnabled)
            repository.setUpdatePopupEnabled(original.updatePopupEnabled)
            repository.setIgnoredUpdateVersionCode(original.ignoredUpdateVersionCode)
            repository.setMutedUpdateVersionCode(original.mutedUpdateVersionCode)
            if (original.updateNoticeVersionCode > 0) {
                repository.setUpdateNotice(original.updateNoticeVersionCode, original.updateNoticeVersionName)
            } else {
                repository.clearUpdateNotice()
            }
        }
    }

    private fun capture(name: String) =
        ScreenshotCapture.save(ScreenshotCapture.take(), File(context.filesDir, name))

    @Test fun menuButtonShowsDotAndUpdateDialogTogglesBeta() {
        assumeTrue(enabled())
        val activity = compose.activity
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTagCount("menu-update-dot") > 0
        }
        capture("update-menu-dot.png")
        val dot = compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).fetchSemanticsNode()
        println("QA dot bounds=" + dot.boundsInWindow + " size=" + dot.size)
        compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).assertIsDisplayed()

        compose.onNodeWithContentDescription(activity.getString(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(activity.getString(R.string.main_drawer_update_shortcut))
            .performScrollTo().assertIsDisplayed().performClick()
        // The dialog opens after the drawer finishes closing. Its switch rows scroll independently.
        val beta = hasAnyAncestor(isDialog()) and isToggleable() and hasText(activity.getString(R.string.settings_beta_updates_title))
        val switch = compose.onNode(beta)
        compose.waitUntil(10_000) { compose.onAllNodes(beta).fetchSemanticsNodes().isNotEmpty() }
        switch.performScrollTo().assertIsDisplayed().assertIsOff()
        capture("update-dialog-beta.png")

        switch.performClick()
        val confirm = compose.onNodeWithText(activity.getString(R.string.settings_beta_updates_confirm_ok))
        confirm.assertIsDisplayed()
        assertFalse(runBlocking { repository.preferencesFlow.first().betaUpdatesEnabled })
        confirm.performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(beta and isOn()).fetchSemanticsNodes().isNotEmpty() }
        switch.assertIsDisplayed().assertIsOn()
        assertTrue(runBlocking { repository.preferencesFlow.first().betaUpdatesEnabled })

        switch.performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(beta and isOff()).fetchSemanticsNodes().isNotEmpty() }
        switch.assertIsDisplayed().assertIsOff()
        confirm.assertDoesNotExist()
        assertFalse(runBlocking { repository.preferencesFlow.first().betaUpdatesEnabled })
    }

    @Test fun updateShowsOnlyADotUntilOpenedOrExplicitlyEnabledInAbout() {
        assumeTrue(enabled())
        val activity = compose.activity
        fun text(id: Int) = activity.getString(id)
        val offer = AppUpdateInfo(
            versionCode = BuildConfig.VERSION_CODE + 100,
            versionName = "9.9.9",
            tagName = "v9.9.9",
            releaseUrl = "",
            releaseNotes = "Update preview",
            asset = AppUpdateAsset("arm64-v8a", "preview.apk", "", ""),
            candidates = emptyList(),
        )
        // Keep the automatic-check scheduler idle while exercising a successful discovery.
        UpdatePollStore(context).apply {
            invalidateFor(BuildConfig.VERSION_CODE)
            setLastCheckIncludedPrerelease(false)
            setLastCheckAtMillis(System.currentTimeMillis())
        }
        UpdateAutoCheckSession.checkedThisLaunch = true
        runBlocking { repository.setAutoUpdateEnabled(true) }
        compose.runOnIdle {
            ViewModelProvider(activity)[AppPreferencesViewModel::class.java]
                .setAutomaticUpdateOffer(includesBeta = false, info = offer)
        }
        compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(isDialog()).assertDoesNotExist()

        compose.onNodeWithContentDescription(text(R.string.main_open_drawer)).performClick()
        compose.onNodeWithText(text(R.string.screen_about)).performClick()
        val popup = isToggleable() and hasText(text(R.string.update_popup_title))
        val popupSwitch = compose.onNode(popup)
        val updateSettings = compose.onNodeWithText(text(R.string.about_update_preferences_title))
        updateSettings.performScrollTo().performClick()
        popupSwitch.performScrollTo().assertIsOff()
        capture("update-about-switch.png")
        androidx.test.espresso.Espresso.pressBack()

        val check = compose.onNodeWithText(activity.getString(R.string.update_status_available_tap, offer.versionName))
        val title = compose.onNodeWithText(activity.getString(R.string.update_dialog_title, offer.versionName))
        check.performScrollTo().performClick()
        title.assertIsDisplayed()
        capture("update-about-manual-dialog.png")
        compose.onNodeWithText(text(R.string.update_dialog_later)).performClick()
        title.assertDoesNotExist()
        check.performClick()
        title.assertIsDisplayed()
        compose.onNodeWithText(text(R.string.update_dialog_later)).performClick()

        updateSettings.performScrollTo().performClick()
        popupSwitch.performScrollTo().assertIsDisplayed().assertIsOff().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(popup and isOn()).fetchSemanticsNodes().isNotEmpty() }
        popupSwitch.assertIsOn()
        assertTrue(runBlocking { repository.preferencesFlow.first().updatePopupEnabled })
        androidx.test.espresso.Espresso.pressBack()
        updateSettings.assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        title.assertIsDisplayed()
        compose.onNodeWithText(text(R.string.update_dialog_later)).performClick()
        title.assertDoesNotExist()
        compose.onNodeWithTag("menu-update-dot", useUnmergedTree = true).assertIsDisplayed()
        compose.waitUntil(5_000) {
            runBlocking { repository.preferencesFlow.first().mutedUpdateVersionCode == offer.versionCode }
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTagCount(tag: String): Int =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size
}
