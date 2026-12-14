package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.plugin.pluginErrorText
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.plugin.manifest.PluginPermission
import com.x500x.cursimple.core.plugin.market.github.GitHubApiClient
import com.x500x.cursimple.core.plugin.market.github.GitHubRegistryRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.x500x.cursimple.feature.plugin.PluginMarketViewModel
import com.x500x.cursimple.feature.plugin.R as PluginR
import com.x500x.cursimple.feature.plugin.SchoolImportRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SchoolImportFlowUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val container get() = (context.applicationContext as ClassScheduleApplication).appContainer
    private val zhContext by lazy {
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
            },
        )
    }

    @Composable
    private fun ZhTheme(dark: Boolean = false, accent: ThemeAccent = ThemeAccent.Green, content: @Composable () -> Unit) {
        CompositionLocalProvider(
            LocalContext provides zhContext,
            LocalConfiguration provides zhContext.resources.configuration,
            LocalResources provides zhContext.resources,
        ) {
            ClassScheduleTheme(if (dark) ThemeMode.Dark else ThemeMode.Light, accent, content = content)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        ScreenshotCapture.save(
            ScreenshotCapture.take(),
            File(context.filesDir, "school-import-qa/$name.png"),
        )
    }

    private fun fixturePluginZip(pluginId: String = "yangtzeu-eams-js-v1"): ByteArray {
        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val entryJs = "function parseSchedule() { return { termId: '2026-1', courses: [] }; }\n".toByteArray()
        val manifestObj = PluginManifest(
            id = pluginId,
            name = "长江大学教务插件",
            version = "1.0.99",
            versionCode = 10099,
            apiVersion = 2,
            entry = "main.js",
            startUrl = "https://atrust.yangtzeu.edu.cn:4443/",
            allowedHosts = listOf("atrust.yangtzeu.edu.cn"),
            permissions = listOf(PluginPermission.WebReadDom, PluginPermission.ScheduleWrite),
        )
        val manifest = Json { encodeDefaults = true }.encodeToString(manifestObj).toByteArray()
        val checksums = """
            {"algorithm":"SHA-256","files":{"manifest.json":"${sha256(manifest)}","main.js":"${sha256(entryJs)}"}}
        """.trimIndent().toByteArray()
        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zip ->
                listOf("manifest.json" to manifest, "main.js" to entryJs, "checksums.json" to checksums)
                    .forEach { (name, content) ->
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(content)
                        zip.closeEntry()
                    }
            }
            baos.toByteArray()
        }
    }

    private fun fixtureRegistryRepo(zipBytes: ByteArray): GitHubRegistryRepository {
        val registryJson = """
            {
              "repositories": [
                {
                  "name": "cursimple/YangtzU_course_plugin",
                  "repo": "YangtzU_course_plugin",
                  "owner": "cursimple",
                  "avatar": "",
                  "description": "长江大学教务系统课表插件",
                  "star": 12,
                  "language": "JavaScript",
                  "url": "https://github.com/cursimple/YangtzU_course_plugin",
                  "schools": ["长江大学", "长大"],
                  "latestRelease": {
                    "tag": "v1.0.99",
                    "assetName": "plugin.zip",
                    "downloadUrl": "https://github.com/cursimple/YangtzU_course_plugin/releases/download/v1.0.99/plugin.zip"
                  }
                }
              ]
            }
        """.trimIndent()
        val releaseManifestJson = """
            {"version":"1.0.99","filename":"plugin.zip"}
        """.trimIndent()
        val releaseApiJson = """
            {
              "tag_name": "v1.0.99",
              "assets": [
                {
                  "id": 1,
                  "name": "plugin.zip",
                  "size": ${zipBytes.size},
                  "browser_download_url": "https://github.com/cursimple/YangtzU_course_plugin/releases/download/v1.0.99/plugin.zip"
                }
              ]
            }
        """.trimIndent()
        val repoMetaJson = """
            {"full_name":"cursimple/YangtzU_course_plugin","private":false,"default_branch":"main"}
        """.trimIndent()
        val mockApiClient = GitHubApiClient(
            transport = OkHttpClient.Builder().addInterceptor { chain ->
                val url = chain.request().url.toString()
                val body = if ("releases" in url) releaseApiJson else repoMetaJson
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }.build(),
        )
        return GitHubRegistryRepository(
            fetchText = { url ->
                if ("manifest.json" in url) releaseManifestJson else registryJson
            },
            apiClient = mockApiClient,
            fetchBytes = { zipBytes },
            fetchBytesWithProgress = { _, onProgress ->
                onProgress(zipBytes.size.toLong(), zipBytes.size.toLong())
                zipBytes
            },
        )
    }

    private fun fixturePluginManager(zipBytes: ByteArray): com.x500x.cursimple.core.plugin.PluginManager =
        com.x500x.cursimple.core.plugin.PluginManager(
            context = context,
            registryRepository = container.pluginRegistryRepository,
            marketIndexRepository = com.x500x.cursimple.core.plugin.market.MarketIndexRepository(
                downloadBytesWithProgress = { _, onProgress ->
                    onProgress(zipBytes.size.toLong(), zipBytes.size.toLong())
                    zipBytes
                },
            ),
        )

    @Test fun generalImportDropdownShowsPluginRecommendationAndFreshInstallAutoOpensSync() {
        val pluginId = "yangtzeu-eams-js-v1"
        val zip = fixturePluginZip(pluginId)
        val pluginManager = fixturePluginManager(zip)
        val registry = fixtureRegistryRepo(zip)
        val vm = PluginMarketViewModel(
            pluginManager = pluginManager,
            gitHubRegistryRepository = registry,
            userPreferencesRepository = container.userPreferencesRepository,
        )
        val syncedKeys = mutableListOf<String>()
        runBlocking {
            pluginManager.installedPluginsFlow.first().filter { it.pluginId == pluginId }.forEach {
                pluginManager.removePlugin(it.installKey)
            }
        }
        try {
            compose.setContent {
                ZhTheme {
                    SchoolImportRoute(
                        pluginMarketViewModel = vm,
                        pluginSources = listOf("cursimple/cursimple-plugins"),
                        componentSources = emptyList(),
                        syncingPluginId = null,
                        syncStatusMessage = null,
                        pendingWebSession = null,
                        onSyncPlugin = { syncedKeys += it },
                        onCompleteWebSession = {},
                        onCancelWebSession = {},
                        onBack = {},
                        onBrowseAllPlugins = {},
                        onAddCourseManually = {},
                        onOpenSchoolPortal = {},
                    )
                }
            }
            compose.waitUntil(8_000) {
                compose.onAllNodesWithText(zhContext.getString(PluginR.string.school_import_search_label))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(zhContext.getString(PluginR.string.school_import_search_label))
                .performTextInput("长江大学")
            compose.waitUntil(8_000) {
                compose.onAllNodesWithTag("school-general-import-toggle-s0752").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("school-general-import-toggle-s0752").performClick()
            compose.onNodeWithTag("school-general-import-hint-s0752").assertIsDisplayed()
            compose.onNode(
                hasAnyAncestor(hasTestTag("school-general-import-hint-s0752")) and
                    hasText("除非插件导入存在问题", substring = true),
            ).assertIsDisplayed()
            compose.onNodeWithTag("school-general-import-open-s0752").assertIsDisplayed()
            capture("school-import-general-expanded-light")

            // Click plugin import -> install dialog -> confirm -> auto opens plugin import without tapping again.
            compose.onNodeWithText(zhContext.getString(PluginR.string.school_portal_badge_plugin)).performClick()
            compose.waitUntil(8_000) {
                compose.onAllNodesWithTag("preview-confirm").fetchSemanticsNodes().isNotEmpty()
            }
            capture("school-import-install-prompt")
            compose.onNodeWithTag("preview-confirm").performClick()
            compose.waitUntil(8_000) { syncedKeys.isNotEmpty() }
            assertTrue("Expected auto-sync key to contain $pluginId, got $syncedKeys", syncedKeys.single().contains(pluginId))
        } finally {
            runBlocking {
                pluginManager.installedPluginsFlow.first().filter { it.pluginId == pluginId }.forEach {
                    pluginManager.removePlugin(it.installKey)
                }
            }
        }
    }

    @Test fun generalImportDropdownLooksCleanInDarkTheme() {
        val registry = fixtureRegistryRepo(fixturePluginZip())
        val vm = PluginMarketViewModel(
            pluginManager = container.pluginManager,
            gitHubRegistryRepository = registry,
            userPreferencesRepository = container.userPreferencesRepository,
        )
        compose.setContent {
            ZhTheme(dark = true, accent = ThemeAccent.Purple) {
                SchoolImportRoute(
                    pluginMarketViewModel = vm,
                    pluginSources = listOf("cursimple/cursimple-plugins"),
                    componentSources = emptyList(),
                    syncingPluginId = null,
                    syncStatusMessage = null,
                    pendingWebSession = null,
                    onSyncPlugin = {},
                    onCompleteWebSession = {},
                    onCancelWebSession = {},
                    onBack = {},
                    onBrowseAllPlugins = {},
                    onAddCourseManually = {},
                    onOpenSchoolPortal = {},
                )
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodesWithText(zhContext.getString(PluginR.string.school_import_search_label))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(zhContext.getString(PluginR.string.school_import_search_label))
            .performTextInput("长江大学")
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("school-general-import-toggle-s0752").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("school-general-import-toggle-s0752").performClick()
        compose.onNodeWithTag("school-general-import-hint-s0752").assertIsDisplayed()
        capture("school-import-general-expanded-dark")
        compose.onNodeWithTag("school-import-add-options").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("school-import-options-sheet").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("school-import-option-ai").assertIsDisplayed()
        compose.onNodeWithTag("school-import-option-portal-url").assertIsDisplayed()
        capture("school-import-add-sheet-dark")
    }

    @Test fun addButtonSupportsAiImageImportAndManualPortalUrlImport() {
        val registry = fixtureRegistryRepo(fixturePluginZip())
        val vm = PluginMarketViewModel(
            pluginManager = container.pluginManager,
            gitHubRegistryRepository = registry,
            userPreferencesRepository = container.userPreferencesRepository,
        )
        var aiOpened = 0
        val openedPortals = mutableListOf<com.x500x.cursimple.core.plugin.school.SchoolPortalEntry>()
        compose.setContent {
            ZhTheme {
                SchoolImportRoute(
                    pluginMarketViewModel = vm,
                    pluginSources = listOf("cursimple/cursimple-plugins"),
                    componentSources = emptyList(),
                    syncingPluginId = null,
                    syncStatusMessage = null,
                    pendingWebSession = null,
                    onSyncPlugin = {},
                    onCompleteWebSession = {},
                    onCancelWebSession = {},
                    onBack = {},
                    onBrowseAllPlugins = {},
                    onAddCourseManually = {},
                    onOpenSchoolPortal = { openedPortals += it },
                    onOpenAiImport = { aiOpened++ },
                )
            }
        }
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("school-import-add-options").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("school-import-add-options").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("school-import-options-sheet").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("school-import-option-ai").assertIsDisplayed()
        compose.onNodeWithTag("school-import-option-portal-url").assertIsDisplayed()
        capture("school-import-add-sheet-light")

        // Option 1: AI image recognition import
        compose.onNodeWithTag("school-import-option-ai").performClick()
        compose.waitUntil(5_000) { aiOpened == 1 }
        assertTrue(
            "Expected options sheet to close after selecting AI import",
            compose.onAllNodesWithTag("school-import-options-sheet").fetchSemanticsNodes().isEmpty(),
        )

        // Option 2: Enter school portal URL for general import
        compose.onNodeWithTag("school-import-add-options").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("school-import-option-portal-url").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("school-import-option-portal-url").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(zhContext.getString(PluginR.string.school_portal_manual_title))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(zhContext.getString(PluginR.string.school_portal_url_label))
            .performTextInput("https://jwxt.example.edu.cn")
        compose.onNodeWithText(zhContext.getString(PluginR.string.school_portal_action_open)).performClick()
        compose.waitUntil(5_000) { openedPortals.size == 1 }
        assertTrue(
            "Expected opened portal URL to match input, got $openedPortals",
            openedPortals.single().portalUrl == "https://jwxt.example.edu.cn",
        )
    }
}
