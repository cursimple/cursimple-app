package com.x500x.cursimple.feature.plugin

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginInstallSource
import com.x500x.cursimple.core.plugin.school.SchoolPortalEntry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class PluginSyncAndCredentialsUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var pluginDir: File

    @Before fun prepare() {
        check(context.packageName == "com.x500x.cursimple.feature.plugin.test")
        context.getSharedPreferences(WebLoginCredentialStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        pluginDir = File(context.cacheDir, "sync-and-creds-ui-test").apply {
            deleteRecursively()
            mkdirs()
            File(this, "manifest.json").writeText(
                """{"id":"yangtzeu-eams-js-v1","name":"长江大学教务","publisher":"Test","version":"1.0.42","versionCode":1042,"apiVersion":2,"entry":"main.js","startUrl":"https://atrust.yangtzeu.edu.cn:4443/","allowedHosts":["atrust.yangtzeu.edu.cn","jwc3-yangtzeu-edu-cn-s.atrust.yangtzeu.edu.cn"]}""",
            )
            File(this, "main.js").writeText("function run() {}")
        }
    }

    @After fun clean() {
        context.getSharedPreferences(WebLoginCredentialStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        pluginDir.deleteRecursively()
    }

    private fun pluginRecord() = InstalledPluginRecord(
        pluginId = "yangtzeu-eams-js-v1",
        name = "长江大学教务",
        version = "1.0.42",
        versionCode = 1042,
        storagePath = pluginDir.path,
        installedAt = "2026-12-11T00:00:00Z",
        source = PluginInstallSource.Local,
        apiVersion = 2,
    )

    @Test fun syncFromPluginPageOffersPluginAndUniversalChoices() {
        val record = pluginRecord()
        var syncedKey: String? = null
        var openedPortal: SchoolPortalEntry? = null
        compose.setContent {
            MaterialTheme {
                PluginMarketScreen(
                    uiState = PluginMarketUiState(installedPlugins = listOf(record)),
                    selectedTab = PluginPlatformTab.Plugins,
                    enabledPluginIds = setOf(record.installKey),
                    syncingPluginId = null,
                    missingComponents = emptyList(),
                    pendingWebSession = null,
                    pluginSources = emptyList(),
                    componentSources = emptyList(),
                    syncStatusMessage = null,
                    onSelectTab = {},
                    onPickLocalPlugin = {},
                    onRefreshMarket = {},
                    onOpenRepo = {},
                    onInstallFromGitHub = {},
                    onConfirmInstall = {},
                    onDismissInstallPreview = {},
                    onRemovePlugin = {},
                    onSetPluginEnabled = { _, _ -> },
                    onSyncPlugin = { syncedKey = it },
                    onUpgradePlugin = { _, _ -> },
                    onCompleteWebSession = {},
                    onCancelWebSession = {},
                    extensionActions = null,
                    openExtensionPluginId = null,
                    onExtensionOpenConsumed = {},
                    onOpenSchoolPortal = { openedPortal = it },
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.plugin_catalog_installed)).performClick()
        compose.onNodeWithText(context.getString(R.string.plugin_card_action_sync)).performClick()
        compose.onNodeWithTag("plugin-sync-method-sheet").assertIsDisplayed()
        compose.onNodeWithTag("plugin-sync-method-universal").assertIsDisplayed().performClick()
        assertEquals("https://atrust.yangtzeu.edu.cn:4443/", openedPortal?.portalUrl)
        assertEquals(null, syncedKey)

        compose.onNodeWithText(context.getString(R.string.plugin_card_action_sync)).performClick()
        compose.onNodeWithTag("plugin-sync-method-plugin").assertIsDisplayed().performClick()
        assertEquals(record.installKey, syncedKey)
    }

    @Test fun pluginSettingsCanRevealAndDeleteSavedPasswordAndSyncStore() {
        val record = pluginRecord()
        val store = WebLoginCredentialStore(context)
        store.save(record.pluginId, WebLoginCredential("atrust.yangtzeu.edu.cn", "202400123", "Secret#9876"))

        compose.setContent {
            MaterialTheme {
                SchedulePluginSettingsScreen(record = record, onBack = {})
            }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("saved-cred-row-atrust.yangtzeu.edu.cn").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("saved-cred-pass-atrust.yangtzeu.edu.cn").assertTextContains("••••••••", substring = true)
        compose.onNodeWithTag("saved-cred-toggle-atrust.yangtzeu.edu.cn").performClick()
        compose.onNodeWithTag("saved-cred-pass-atrust.yangtzeu.edu.cn").assertTextContains("Secret#9876", substring = true)

        compose.onNodeWithTag("saved-cred-delete-atrust.yangtzeu.edu.cn").performClick()
        compose.onNodeWithTag("saved-cred-delete-confirm").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("saved-creds-empty").fetchSemanticsNodes().isNotEmpty()
        }
        assertFalse(store.hasSavedCredentials(record.pluginId))
    }
}
