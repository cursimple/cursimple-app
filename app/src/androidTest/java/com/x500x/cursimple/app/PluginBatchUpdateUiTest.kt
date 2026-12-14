package com.x500x.cursimple.app

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.R
import com.x500x.cursimple.app.theme.ClassScheduleTheme
import com.x500x.cursimple.core.data.ThemeAccent
import com.x500x.cursimple.core.data.ThemeMode
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginInstallPreview
import com.x500x.cursimple.core.plugin.install.PluginInstallSource
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.plugin.manifest.PluginPermission
import com.x500x.cursimple.core.plugin.market.github.GitHubReleaseAsset
import com.x500x.cursimple.core.plugin.market.github.GitHubRepoSummary
import com.x500x.cursimple.feature.plugin.BatchPluginUpdateDialog
import com.x500x.cursimple.feature.plugin.BatchPluginUpdateState
import com.x500x.cursimple.feature.plugin.BatchUpdateItemStage
import com.x500x.cursimple.feature.plugin.BatchUpdateItemState
import com.x500x.cursimple.feature.plugin.BatchUpdateSafety
import com.x500x.cursimple.feature.plugin.PluginInstallOrigin
import com.x500x.cursimple.feature.plugin.R as PluginR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class PluginBatchUpdateUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zhContext by lazy {
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                setLocales(LocaleList(Locale.SIMPLIFIED_CHINESE))
            },
        )
    }

    @Composable
    private fun ZhTheme(dark: Boolean = false, accent: ThemeAccent = ThemeAccent.Green, content: @Composable () -> Unit) {
        val resultRegistryOwner = checkNotNull(androidx.activity.compose.LocalActivityResultRegistryOwner.current)
        CompositionLocalProvider(
            androidx.activity.compose.LocalActivityResultRegistryOwner provides resultRegistryOwner,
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
            File(context.filesDir, "batch-update-qa/$name.png"),
        )
    }

    private fun fixtureItems(): List<BatchUpdateItemState> {
        val p1 = InstalledPluginRecord(
            pluginId = "yangtzeu-eams",
            name = "长江大学教务课表插件",
            publisher = "cursimple",
            version = "1.0.39",
            versionCode = 39,
            storagePath = "/tmp/p1",
            installedAt = "2026-09-01T00:00:00Z",
            source = PluginInstallSource.Remote,
            permissions = listOf(PluginPermission.WebNavigate, PluginPermission.ScheduleWrite),
            allowedHosts = listOf("jwc.yangtzeu.edu.cn"),
            sourceRepo = "cursimple/YangtzU_course_plugin",
        )
        val p1Repo = GitHubRepoSummary(
            fullName = "cursimple/YangtzU_course_plugin",
            owner = "cursimple",
            name = "YangtzU_course_plugin",
            description = "长江大学教务系统课表插件，支持自动同步学期课程与上课地点",
            stars = 12,
            avatarUrl = "",
            htmlUrl = "https://github.com/cursimple/YangtzU_course_plugin",
            ownerHtmlUrl = "https://github.com/cursimple",
            isFresh = false,
            latestRelease = GitHubReleaseAsset("1.0.41", "plugin.zip", "https://github.com/cursimple/YangtzU_course_plugin/releases/download/v1.0.41/plugin.zip", 18432),
            registrySource = "cursimple/cursimple-plugins",
        )
        val p1Manifest = PluginManifest(
            id = "yangtzeu-eams",
            name = "长江大学教务课表插件",
            publisher = "cursimple",
            description = "修复部分实验课周次解析，优化教务登录状态检测",
            version = "1.0.41",
            versionCode = 41,
            apiVersion = 2,
            entry = "main.js",
            permissions = listOf(PluginPermission.WebNavigate, PluginPermission.ScheduleWrite),
            allowedHosts = listOf("jwc.yangtzeu.edu.cn"),
        )

        val ext1 = InstalledPluginRecord(
            pluginId = "campus-notice-ext",
            name = "校园通知与作业组件",
            publisher = "cursimple",
            version = "2.1.0",
            versionCode = 21,
            storagePath = "/tmp/ext1",
            installedAt = "2026-09-01T00:00:00Z",
            source = PluginInstallSource.Remote,
            permissions = listOf(PluginPermission.NetworkFetch),
            allowedHosts = listOf("notice.example.edu.cn"),
            sourceRepo = "cursimple/campus-notice-component",
            kind = PluginManifest.KIND_EXTENSION,
        )
        val ext1Repo = GitHubRepoSummary(
            fullName = "cursimple/campus-notice-component",
            owner = "cursimple",
            name = "campus-notice-component",
            description = "聚合教务通知、作业截止时间并同步到课表日程",
            stars = 25,
            avatarUrl = "",
            htmlUrl = "https://github.com/cursimple/campus-notice-component",
            ownerHtmlUrl = "https://github.com/cursimple",
            isFresh = false,
            latestRelease = GitHubReleaseAsset("2.2.0", "ext.zip", "https://github.com/cursimple/campus-notice-component/releases/download/v2.2.0/ext.zip", 42500),
            kind = PluginManifest.KIND_EXTENSION,
            registrySource = "cursimple/cursimple-components",
        )
        val ext1Manifest = PluginManifest(
            id = "campus-notice-ext",
            name = "校园通知与作业组件",
            publisher = "cursimple",
            description = "新增作业缓存与附件域名支持",
            version = "2.2.0",
            versionCode = 22,
            apiVersion = 2,
            entry = "main.js",
            kind = PluginManifest.KIND_EXTENSION,
            permissions = listOf(PluginPermission.NetworkFetch, PluginPermission.StoragePlugin),
            allowedHosts = listOf("notice.example.edu.cn", "files.example.edu.cn"),
        )

        val p2 = InstalledPluginRecord(
            pluginId = "legacy-demo-plugin",
            name = "示例高校教务插件",
            publisher = "community",
            version = "0.9.0",
            versionCode = 9,
            storagePath = "/tmp/p2",
            installedAt = "2026-09-01T00:00:00Z",
            source = PluginInstallSource.Remote,
            sourceRepo = "community/demo-plugin",
        )
        val p2Repo = GitHubRepoSummary(
            fullName = "community/demo-plugin",
            owner = "community",
            name = "demo-plugin",
            description = "示例教务解析插件",
            stars = 3,
            avatarUrl = "",
            htmlUrl = "https://github.com/community/demo-plugin",
            ownerHtmlUrl = "https://github.com/community",
            isFresh = false,
            latestRelease = GitHubReleaseAsset("1.0.0", "demo.zip", "https://github.com/community/demo-plugin/releases/download/v1.0.0/demo.zip", 9200),
            registrySource = "cursimple/cursimple-plugins",
        )
        val p2Manifest = PluginManifest(
            id = "legacy-demo-plugin",
            name = "示例高校教务插件",
            publisher = "community",
            description = "安装包摘要异常演示",
            version = "1.0.0",
            versionCode = 10,
            apiVersion = 2,
            entry = "main.js",
        )

        return listOf(
            BatchUpdateItemState(
                record = p1,
                repo = p1Repo,
                targetVersion = "1.0.41",
                stage = BatchUpdateItemStage.Ready,
                selected = true,
                preview = PluginInstallPreview(p1Manifest, checksumVerified = true, source = PluginInstallSource.Remote),
                origin = PluginInstallOrigin(
                    repoSlug = p1Repo.fullName,
                    downloadUrl = p1Repo.latestRelease!!.downloadUrl,
                    registrySource = p1Repo.registrySource,
                    displayName = p1Repo.displayTitle,
                    description = p1Repo.description,
                    sizeBytes = 18432,
                ),
                packageSizeBytes = 18432,
                safety = BatchUpdateSafety.Safe,
            ),
            BatchUpdateItemState(
                record = ext1,
                repo = ext1Repo,
                targetVersion = "2.2.0",
                stage = BatchUpdateItemStage.Ready,
                selected = true,
                preview = PluginInstallPreview(ext1Manifest, checksumVerified = true, source = PluginInstallSource.Remote),
                origin = PluginInstallOrigin(
                    repoSlug = ext1Repo.fullName,
                    downloadUrl = ext1Repo.latestRelease!!.downloadUrl,
                    registrySource = ext1Repo.registrySource,
                    displayName = ext1Repo.displayTitle,
                    description = ext1Repo.description,
                    sizeBytes = 42500,
                ),
                packageSizeBytes = 42500,
                newlyAddedPermissions = listOf(PluginPermission.StoragePlugin),
                newlyAddedHosts = listOf("files.example.edu.cn"),
                safety = BatchUpdateSafety.NeedsReview,
            ),
            BatchUpdateItemState(
                record = p2,
                repo = p2Repo,
                targetVersion = "1.0.0",
                stage = BatchUpdateItemStage.Ready,
                selected = false,
                preview = PluginInstallPreview(p2Manifest, checksumVerified = false, source = PluginInstallSource.Remote),
                origin = PluginInstallOrigin(
                    repoSlug = p2Repo.fullName,
                    downloadUrl = p2Repo.latestRelease!!.downloadUrl,
                    registrySource = p2Repo.registrySource,
                    displayName = p2Repo.displayTitle,
                    description = p2Repo.description,
                    sizeBytes = 9200,
                ),
                packageSizeBytes = 9200,
                safety = BatchUpdateSafety.Blocked,
            ),
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun topRightBatchUpdateOpensReviewListSupportsSearchExpandSafetyAndConfirm() {
        val items = fixtureItems()
        val dark = mutableStateOf(false)

        compose.setContent {
            ZhTheme(dark = dark.value, accent = if (dark.value) ThemeAccent.Purple else ThemeAccent.Green) {
                var batchState by remember { mutableStateOf<BatchPluginUpdateState?>(null) }
                Scaffold(
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = { Text(stringResource(R.string.screen_plugins), fontWeight = FontWeight.Bold) },
                            navigationIcon = {
                                IconButton(onClick = {}) { Icon(Icons.Rounded.Menu, contentDescription = null) }
                            },
                            actions = {
                                Box(
                                    modifier = Modifier.heightIn(min = 48.dp).padding(end = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        onClick = { batchState = BatchPluginUpdateState(items = items) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.height(36.dp).testTag("plugin-topbar-batch-update"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = stringResource(PluginR.string.plugin_batch_update_entry_count, items.size),
                                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(start = 5.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    },
                ) { inner ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(inner).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(item.record.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "v${item.record.version} → v${item.targetVersion}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    batchState?.let { current ->
                        BatchPluginUpdateDialog(
                            state = current,
                            onToggleItem = { key ->
                                batchState = batchState?.let { s ->
                                    s.copy(items = s.items.map { if (it.installKey == key && it.canInstall) it.copy(selected = !it.selected) else it })
                                }
                            },
                            onSetAllSelected = { selected, keys ->
                                batchState = batchState?.let { s ->
                                    s.copy(items = s.items.map { if (it.canInstall && (keys == null || it.installKey in keys)) it.copy(selected = selected) else it })
                                }
                            },
                            onRetryItem = {},
                            onConfirm = {
                                batchState = batchState?.let { s ->
                                    s.copy(
                                        completed = true,
                                        items = s.items.map {
                                            if (it.selected && it.canInstall) {
                                                it.copy(
                                                    record = it.record.copy(version = it.targetVersion),
                                                    stage = BatchUpdateItemStage.Succeeded,
                                                )
                                            } else it
                                        },
                                    )
                                }
                            },
                            onDismiss = { batchState = null },
                        )
                    }
                }
            }
        }

        // 1. Top-right button on Plugins screen
        compose.onNodeWithTag("plugin-topbar-batch-update").assertIsDisplayed()
        capture("batch-update-entry-light")

        // 2. Open batch update list
        compose.onNodeWithTag("plugin-topbar-batch-update").performClick()
        compose.onNodeWithTag("batch-update-dialog").assertIsDisplayed()
        compose.onNodeWithTag("batch-update-safety-summary").assertIsDisplayed()
        compose.onNodeWithTag("batch-update-search").assertIsDisplayed()
        compose.onNodeWithTag("batch-update-filter-plugins").assertIsDisplayed()
        compose.onNodeWithTag("batch-update-filter-extensions").assertIsDisplayed()
        capture("batch-update-review-light")

        // 3. Expand component with permission/host changes to inspect safety details
        val extKey = items[1].installKey
        compose.onNodeWithTag("batch-update-toggle-$extKey").performClick()
        compose.onNodeWithTag("batch-update-detail-$extKey").assertIsDisplayed()
        compose.onNode(
            hasAnyAncestor(hasTestTag("batch-update-detail-$extKey")) and hasText("本次更新新增允许访问的域名"),
        ).assertIsDisplayed()
        capture("batch-update-expanded-light")

        // 4. Dark theme preview with expanded card
        compose.runOnIdle { dark.value = true }
        compose.waitForIdle()
        capture("batch-update-expanded-dark")

        // 5. Search filters items cleanly
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("batch-update-search").performTextInput("通知")
        compose.onNodeWithTag("batch-update-item-$extKey").assertIsDisplayed()
        compose.onNodeWithTag("batch-update-item-${items[0].installKey}").assertDoesNotExist()
        compose.onNodeWithTag("batch-update-search-clear").performClick()

        // 6. Confirm batch update -> marks selected verified items succeeded and shows only latest version (no old -> new)
        compose.onNodeWithTag("batch-update-confirm").performClick()
        compose.onNodeWithTag("batch-update-done").assertIsDisplayed()
        compose.onNode(
            hasAnyAncestor(hasTestTag("batch-update-item-${items[0].installKey}")) and hasText("v1.0.41"),
        ).assertIsDisplayed()
        compose.onNode(
            hasAnyAncestor(hasTestTag("batch-update-item-${items[0].installKey}")) and hasText("→", substring = true),
        ).assertDoesNotExist()
        capture("batch-update-done-light")
    }
}
