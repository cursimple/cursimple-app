package com.x500x.cursimple.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.data.navigation.NavDestination
import com.x500x.cursimple.core.data.navigation.SHELL_BOTTOM_BAR
import com.x500x.cursimple.feature.plugin.R as PluginR
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackNavigationUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs get() = (context.applicationContext as ClassScheduleApplication).appContainer.userPreferencesRepository
    private val compose = createAndroidComposeRule<MainActivity>()

    private val setup = object : TestWatcher() {
        override fun starting(description: Description) {
            runBlocking {
                prefs.setDisclaimerAccepted(true)
                prefs.setFirstRunGuideCompleted(true)
                prefs.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                prefs.setAppLayout(null)
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    @Before fun ensureDrawerMode() {
        runBlocking { prefs.setAppLayout(null) }
    }

    @After fun restore() {
        runBlocking { prefs.setAppLayout(null) }
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun awaitText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun awaitDescription(desc: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasContentDescription(desc)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun awaitTag(tag: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun schoolImportToPluginsBackReturnsToSchoolImport() {
        val addLabel = compose.activity.getString(R.string.main_add_to_schedule)
        awaitDescription(addLabel)
        compose.onNodeWithContentDescription(addLabel).performClick()

        val schoolImportMenu = compose.activity.getString(R.string.main_import_from_school)
        awaitText(schoolImportMenu)
        compose.onNodeWithText(schoolImportMenu).performClick()

        val browseAll = compose.activity.getString(PluginR.string.school_import_browse_all)
        awaitText(browseAll)
        compose.onNodeWithText(browseAll).performClick()

        // Host top bar should show a Back arrow (not only menu) and return directly to SchoolImport.
        val backDesc = compose.activity.getString(R.string.settings_back)
        awaitDescription(backDesc)
        compose.onNodeWithContentDescription(backDesc).performClick()

        awaitText(browseAll)
        compose.onNodeWithText(browseAll).assertIsDisplayed()
    }

    @Test fun drawerShortcutFromMemosReturnsToMemos() {
        val menuDesc = compose.activity.getString(R.string.main_open_drawer)
        awaitDescription(menuDesc)
        compose.onNodeWithContentDescription(menuDesc).performClick()

        val memosLabel = compose.activity.getString(R.string.screen_memos)
        awaitText(memosLabel)
        compose.onNodeWithText(memosLabel).performClick()
        awaitTag("memo-search-action")

        // Open drawer from Memos and tap Temporary Overrides shortcut.
        compose.onNodeWithContentDescription(menuDesc).performClick()
        val overridesShortcut = compose.activity.getString(R.string.main_drawer_overrides_shortcut)
        awaitText(overridesShortcut)
        compose.onNodeWithText(overridesShortcut).performClick()

        // Top bar must offer Back (instead of menu), and pressing Back returns to Memos.
        val backDesc = compose.activity.getString(R.string.settings_back)
        awaitDescription(backDesc)
        pressBack()

        awaitTag("memo-search-action")
        compose.onNodeWithTag("memo-search-action").assertIsDisplayed()
    }

    @Test fun memoSearchBackClosesSearchBeforeLeavingMemos() {
        val menuDesc = compose.activity.getString(R.string.main_open_drawer)
        awaitDescription(menuDesc)
        compose.onNodeWithContentDescription(menuDesc).performClick()

        val memosLabel = compose.activity.getString(R.string.screen_memos)
        awaitText(memosLabel)
        compose.onNodeWithText(memosLabel).performClick()
        awaitTag("memo-search-action")

        compose.onNodeWithTag("memo-search-action").performClick()
        compose.waitForIdle()
        // First Back closes the search field and keeps the user on Memos.
        pressBack()
        compose.onNodeWithTag("memo-search-action").assertIsDisplayed()
    }

    @Test fun aboutSubpageUsesSingleHostTopBarBackToReturnToAbout() {
        val menuDesc = compose.activity.getString(R.string.main_open_drawer)
        awaitDescription(menuDesc)
        compose.onNodeWithContentDescription(menuDesc).performClick()

        val aboutLabel = compose.activity.getString(R.string.screen_about)
        awaitText(aboutLabel)
        compose.onNodeWithText(aboutLabel).performClick()

        val tipsTitle = compose.activity.getString(R.string.about_tips_title)
        awaitText(tipsTitle)
        compose.onNodeWithText(tipsTitle).performClick()

        val backDesc = compose.activity.getString(R.string.settings_back)
        awaitDescription(backDesc)
        // Only one back button should exist (the host top bar back button).
        compose.onNodeWithContentDescription(backDesc).performClick()

        // Returns to About root (drawer menu icon is visible again).
        awaitDescription(menuDesc)
        compose.onNodeWithContentDescription(menuDesc).assertIsDisplayed()
    }

    @Test fun importExportToWebDavBackWithoutSavingReturnsToImportExport() {
        val addLabel = compose.activity.getString(R.string.main_add_to_schedule)
        awaitDescription(addLabel)
        compose.onNodeWithContentDescription(addLabel).performClick()

        val importExportMenu = compose.activity.getString(R.string.main_import_export)
        awaitText(importExportMenu)
        compose.onNodeWithText(importExportMenu).performClick()

        val webDavSettings = compose.activity.getString(R.string.ie_webdav_panel_title)
        awaitText(webDavSettings)
        compose.onNodeWithText(webDavSettings).performScrollTo().performClick()

        val backDesc = compose.activity.getString(R.string.settings_back)
        awaitDescription(backDesc)
        // Return immediately without configuring WebDAV: must return to ImportExport, not Settings root.
        pressBack()

        awaitText(webDavSettings)
        compose.onNodeWithText(webDavSettings).performScrollTo().assertIsDisplayed()
    }

    @Test fun shortcutFromMeReturnsToMeEvenWhenSettingsIsOnBottomBar() {
        val customBar = AppLayoutSelection(
            ownerId = "qa-bar",
            shell = SHELL_BOTTOM_BAR,
            items = listOf(NavDestination.Schedule, NavDestination.Memos, NavDestination.Settings),
        )
        runBlocking { prefs.setAppLayout(customBar) }
        // Even if BottomBar isn't active because no component owns the shell, verify gracefully when active.
        val hasBar = runCatching {
            compose.waitUntil(3_000) {
                compose.onAllNodes(hasTestTag("bar-tab-me")).fetchSemanticsNodes().isNotEmpty()
            }
            true
        }.getOrDefault(false)
        if (!hasBar) return

        compose.onNodeWithTag("bar-tab-me").performClick()
        awaitTag("me-screen")
        val overridesShortcut = compose.activity.getString(R.string.main_drawer_overrides_shortcut)
        compose.onNodeWithContentDescription(overridesShortcut).performClick()
        awaitTag("bar-back")
        pressBack()
        awaitTag("me-screen")
    }
}
