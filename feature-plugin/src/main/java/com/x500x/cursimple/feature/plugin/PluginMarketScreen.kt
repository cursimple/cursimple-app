package com.x500x.cursimple.feature.plugin

import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX
import com.x500x.cursimple.feature.plugin.ui.AppMotion.tabSlide
import com.x500x.cursimple.feature.plugin.ui.AppConfirmationDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.appItemMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import com.x500x.cursimple.core.plugin.school.SchoolPortalCatalog
import com.x500x.cursimple.core.plugin.school.SchoolPortalEntry
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginCompatibilityStatus
import com.x500x.cursimple.core.plugin.install.PluginInstallSource
import com.x500x.cursimple.core.plugin.install.PluginInstallPreview
import com.x500x.cursimple.core.plugin.install.isPluginInstallEnabled
import com.x500x.cursimple.core.plugin.install.pluginCompatibilityText
import com.x500x.cursimple.core.plugin.install.resolvePluginCompatibility
import com.x500x.cursimple.core.plugin.manifest.PluginComponentRequirement
import com.x500x.cursimple.core.plugin.market.github.GitHubRepoSummary
import com.x500x.cursimple.core.plugin.market.github.MarketSourceKind
import com.x500x.cursimple.core.plugin.web.WebSessionPacket
import com.x500x.cursimple.core.plugin.web.WebSessionRequest
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.DeleteOutline

@Composable
fun PluginMarketRoute(
    pluginMarketViewModel: PluginMarketViewModel,
    pluginSources: List<String>,
    componentSources: List<String>,
    enabledPluginIds: Set<String>,
    syncingPluginId: String?,
    missingComponents: List<PluginComponentRequirement>,
    pendingWebSession: WebSessionRequest?,
    onSetPluginEnabled: (String, Boolean) -> Unit,
    onSyncPlugin: (String) -> Unit,
    onCompleteWebSession: (WebSessionPacket) -> Unit,
    onCancelWebSession: () -> Unit,
    modifier: Modifier = Modifier,
    /** Schedule-sync progress and final result from the timetable workflow. */
    syncStatusMessage: String? = null,
    extensionActions: com.x500x.cursimple.feature.plugin.extension.ExtensionHostActions? = null,
    openExtensionPluginId: String? = null,
    onExtensionOpenConsumed: () -> Unit = {},
    /** Opens the component tab once, e.g. from the components page in the bottom bar. */
    openExtensionsTab: Boolean = false,
    onExtensionsTabConsumed: () -> Unit = {},
    /** Account identity and refresh generation only; never pass access tokens. */
    accountKey: String? = null,
    onTopBarChange: (PluginTopBar?) -> Unit = {},
    /** Called when closing component settings opened directly from another page. */
    onCloseDirectExtensionSettings: (() -> Unit)? = null,
    /** Opens universal web import for a school portal when the user chooses universal sync from a plugin. */
    onOpenSchoolPortal: ((SchoolPortalEntry) -> Unit)? = null,
    /** Notifies the host after a plugin or component is removed. */
    onPluginRemoved: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val pluginUiState by pluginMarketViewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable {
        mutableStateOf(if (openExtensionsTab || openExtensionPluginId != null) PluginPlatformTab.Extensions else PluginPlatformTab.Plugins)
    }

    val pluginPackageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let {
            runCatching { context.readContentBytes(it) }
                .onSuccess(pluginMarketViewModel::previewLocalPackage)
                .onFailure { error ->
                    pluginMarketViewModel.setStatus(pluginPackageReadFailure(error))
                }
        }
    }

    LaunchedEffect(openExtensionPluginId) {
        if (openExtensionPluginId != null) selectedTab = PluginPlatformTab.Extensions
    }
    LaunchedEffect(openExtensionsTab) {
        if (openExtensionsTab) {
            selectedTab = PluginPlatformTab.Extensions
            onExtensionsTabConsumed()
        }
    }

    // The same refresh covers both kinds.
    LaunchedEffect(pluginSources, componentSources, accountKey) {
        pluginMarketViewModel.setSources(pluginSources, componentSources)
        pluginMarketViewModel.onAccountChanged(accountKey)
        pluginMarketViewModel.refreshOnEnter()
    }

    PluginMarketScreen(
        uiState = pluginUiState,
        // Map legacy runtime-selection state back to the plugin page.
        selectedTab = selectedTab.takeIf { it in PluginPlatformTab.visibleTabs } ?: PluginPlatformTab.Plugins,
        enabledPluginIds = enabledPluginIds,
        syncingPluginId = syncingPluginId,
        syncStatusMessage = syncStatusMessage,
        missingComponents = missingComponents,
        pendingWebSession = pendingWebSession,
        pluginSources = pluginSources,
        componentSources = componentSources,
        onSelectTab = { selectedTab = it },
        onPickLocalPlugin = { pluginPackageLauncher.launch(PACKAGE_MIME_TYPES) },
        onRefreshMarket = { pluginMarketViewModel.loadRegistry(); pluginMarketViewModel.refreshInstalledPluginVersions(force = true) },
        onOpenRepo = { url -> context.openExternalUrl(url) },
        onInstallFromGitHub = pluginMarketViewModel::installFromGitHub,
        onConfirmInstall = pluginMarketViewModel::confirmInstall,
        onDismissInstallPreview = pluginMarketViewModel::dismissInstallPreview,
        onRemovePlugin = { installKey ->
            pluginUiState.installedPlugins.firstOrNull { it.installKey == installKey }?.let { record ->
                WebLoginCredentialStore(context).clear(record.pluginId)
            }
            pluginMarketViewModel.removePlugin(installKey)
            onPluginRemoved(installKey)
        },
        onSetPluginEnabled = onSetPluginEnabled,
        // Check for an upgrade before importing; [PluginUpgradeGate] continues sync after approval.
        onSyncPlugin = { installKey ->
            pluginUiState.installedPlugins.firstOrNull { it.installKey == installKey }
                ?.let(pluginMarketViewModel::syncWithUpdateCheck)
                ?: onSyncPlugin(installKey)
        },
        onUpgradePlugin = pluginMarketViewModel::upgradeThenSync,
        onCompleteWebSession = onCompleteWebSession,
        onCancelWebSession = onCancelWebSession,
        extensionActions = extensionActions,
        openExtensionPluginId = openExtensionPluginId,
        onExtensionOpenConsumed = onExtensionOpenConsumed,
        onUpdateOptions = { auto, badge, hours -> pluginMarketViewModel.setUpdateOptions(auto, badge, hours) },
        onCheckUpdates = { pluginMarketViewModel.refreshInstalledPluginVersions(force = true) },
        onStartBatchUpdate = pluginMarketViewModel::startBatchUpdate,
        onToggleBatchUpdateItem = pluginMarketViewModel::toggleBatchUpdateItem,
        onSetAllBatchUpdateItemsSelected = pluginMarketViewModel::setAllBatchUpdateItemsSelected,
        onRetryBatchUpdateItem = pluginMarketViewModel::retryBatchUpdateItem,
        onConfirmBatchUpdate = pluginMarketViewModel::confirmBatchUpdate,
        onDismissBatchUpdate = pluginMarketViewModel::dismissBatchUpdate,
        modifier = modifier,
        onTopBarChange = onTopBarChange,
        onCloseDirectExtensionSettings = onCloseDirectExtensionSettings,
        onOpenSchoolPortal = onOpenSchoolPortal,
    )
    PluginUpgradeGate(uiState = pluginUiState, viewModel = pluginMarketViewModel, onSyncPlugin = onSyncPlugin)
}

@Composable
internal fun PluginMarketScreen(
    uiState: PluginMarketUiState,
    selectedTab: PluginPlatformTab,
    enabledPluginIds: Set<String>,
    syncingPluginId: String?,
    missingComponents: List<PluginComponentRequirement>,
    pendingWebSession: WebSessionRequest?,
    pluginSources: List<String>,
    componentSources: List<String>,
    syncStatusMessage: String?,
    onSelectTab: (PluginPlatformTab) -> Unit,
    onPickLocalPlugin: () -> Unit,
    onRefreshMarket: () -> Unit,
    onOpenRepo: (String) -> Unit,
    onInstallFromGitHub: (GitHubRepoSummary) -> Unit,
    onConfirmInstall: () -> Unit,
    onDismissInstallPreview: () -> Unit,
    onRemovePlugin: (String) -> Unit,
    onSetPluginEnabled: (String, Boolean) -> Unit,
    onSyncPlugin: (String) -> Unit,
    onUpgradePlugin: (InstalledPluginRecord, GitHubRepoSummary) -> Unit,
    onCompleteWebSession: (WebSessionPacket) -> Unit,
    onCancelWebSession: () -> Unit,
    extensionActions: com.x500x.cursimple.feature.plugin.extension.ExtensionHostActions?,
    openExtensionPluginId: String?,
    onExtensionOpenConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    onUpdateOptions: (Boolean, Boolean, Int) -> Unit = { _, _, _ -> },
    onCheckUpdates: () -> Unit = {},
    onStartBatchUpdate: () -> Unit = {},
    onToggleBatchUpdateItem: (String) -> Unit = {},
    onSetAllBatchUpdateItemsSelected: (Boolean, Set<String>?) -> Unit = { _, _ -> },
    onRetryBatchUpdateItem: (String) -> Unit = {},
    onConfirmBatchUpdate: () -> Unit = {},
    onDismissBatchUpdate: () -> Unit = {},
    onTopBarChange: (PluginTopBar?) -> Unit = {},
    onCloseDirectExtensionSettings: (() -> Unit)? = null,
    onOpenSchoolPortal: ((SchoolPortalEntry) -> Unit)? = null,
) {
    val context = LocalContext.current
    val catalogState = rememberSaveableStateHolder()
    var detailTab by remember { mutableStateOf<PluginPlatformTab?>(null) }
    val currentTab by rememberUpdatedState(selectedTab)
    val currentTopBarCallback by rememberUpdatedState(onTopBarChange)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    DisposableEffect(Unit) { onDispose { currentTopBarCallback(null) } }
    var updateSettingsVisible by rememberSaveable { mutableStateOf(false) }
    var downloadTarget by remember { mutableStateOf<GitHubRepoSummary?>(null) }
    var syncChoiceTarget by remember { mutableStateOf<Pair<InstalledPluginRecord, SchoolPortalEntry>?>(null) }
    val handleSyncRequest: (String) -> Unit = { installKey ->
        val record = uiState.installedPlugins.firstOrNull { it.installKey == installKey && !it.isExtension }
        val portal = if (record != null && onOpenSchoolPortal != null) {
            resolveUniversalPortalForPlugin(context, record)
        } else null
        if (record != null && portal != null) {
            syncChoiceTarget = record to portal
        } else {
            onSyncPlugin(installKey)
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (detailTab != selectedTab) Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                PluginPlatformTabs(selected = selectedTab, onSelect = onSelectTab,
                    updateKeys = if (uiState.showUpdateBadge) uiState.availableUpdateKeys() else emptySet(),
                    installed = uiState.installedPlugins, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                AppOutlinedButton(
                    onClick = { updateSettingsVisible = true },
                    modifier = Modifier.size(48.dp).testTag("plugin-update-settings"),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.plugin_update_settings_title), modifier = Modifier.size(22.dp))
                }
            }
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    tabSlide(forward, motionEnabled, rtl)
                },
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                label = "PluginPlatformTabTransition",
            ) { tab ->
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                catalogState.SaveableStateProvider(tab.name) {
                    val extensionMode = tab == PluginPlatformTab.Extensions
                    PluginListContent(
                        uiState = uiState,
                        enabledPluginIds = enabledPluginIds,
                        syncingPluginId = syncingPluginId,
                        syncStatusMessage = syncStatusMessage,
                        missingComponents = if (extensionMode) emptyList() else missingComponents,
                        pluginRegistryRepo = if (extensionMode) componentSources.firstOrNull().orEmpty()
                            else pluginSources.firstOrNull().orEmpty(),
                        extensionMode = extensionMode,
                        onPickLocalPlugin = onPickLocalPlugin,
                        onRefreshMarket = onRefreshMarket,
                        onOpenRepo = onOpenRepo,
                        onInstallFromGitHub = { repo -> downloadTarget = repo; onInstallFromGitHub(repo) },
                        onRemovePlugin = onRemovePlugin,
                        onSetPluginEnabled = onSetPluginEnabled,
                        onSyncPlugin = handleSyncRequest,
                        onUpgradePlugin = { record, repo -> downloadTarget = repo; onUpgradePlugin(record, repo) },
                        extensionActions = extensionActions,
                        openExtensionPluginId = openExtensionPluginId,
                        onExtensionOpenConsumed = onExtensionOpenConsumed,
                        active = tab == selectedTab,
                        onDetailVisibilityChange = { visible ->
                            if (tab == currentTab) detailTab = tab.takeIf { visible }
                        },
                        onTopBarChange = { if (tab == currentTab) currentTopBarCallback(it) },
                        onCloseDirectExtensionSettings = onCloseDirectExtensionSettings,
                        onStartBatchUpdate = onStartBatchUpdate,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                }
            }
        }

        if (updateSettingsVisible) PluginUpdateSettingsSheet(uiState, onUpdateOptions, onCheckUpdates,
            onDismiss = { updateSettingsVisible = false })

        syncChoiceTarget?.let { (record, portal) ->
            PluginSyncMethodSheet(
                pluginName = record.name,
                onDismiss = { syncChoiceTarget = null },
                onPluginImport = {
                    syncChoiceTarget = null
                    onSyncPlugin(record.installKey)
                },
                onUniversalImport = {
                    syncChoiceTarget = null
                    onOpenSchoolPortal?.invoke(portal)
                },
            )
        }

        uiState.batchUpdate?.let { batchState ->
            BatchPluginUpdateDialog(
                state = batchState,
                onToggleItem = onToggleBatchUpdateItem,
                onSetAllSelected = onSetAllBatchUpdateItemsSelected,
                onRetryItem = onRetryBatchUpdateItem,
                onConfirm = onConfirmBatchUpdate,
                onDismiss = onDismissBatchUpdate,
            )
        }

        uiState.installPreview?.let { preview ->
            InstallPreviewDialog(
                preview = preview,
                origin = uiState.installPreviewOrigin,
                packageSizeBytes = uiState.packageSizeBytes,
                isLoading = uiState.isLoading,
                onDismiss = onDismissInstallPreview,
                onConfirm = onConfirmInstall,
            )
        }

        val upgradingRecord = uiState.installedPlugins.firstOrNull { it.installKey == uiState.upgradingKey }
        MarketDownloadOverlay(
            downloading = uiState.isLoading && uiState.status is PluginMarketStatus.DownloadingAsset,
            progress = uiState.downloadProgress,
            displayName = upgradingRecord?.name ?: downloadTarget?.let { it.detailDisplayTitle() },
            extensionMode = upgradingRecord?.isExtension ?: downloadTarget?.isExtension
                ?: (selectedTab == PluginPlatformTab.Extensions),
            onCancel = onDismissInstallPreview,
        )

        pendingWebSession?.let { request ->
            WebSessionOverlay(
                request = request,
                onFinish = onCompleteWebSession,
                onCancel = onCancelWebSession,
            )
        }
    }
}

private sealed interface PluginCatalogViewTarget {
    data object List : PluginCatalogViewTarget
    data class InstalledDetail(val plugin: InstalledPluginRecord) : PluginCatalogViewTarget
    data class RepoDetail(val repo: GitHubRepoSummary) : PluginCatalogViewTarget
    data class PluginScheduleSettings(val plugin: InstalledPluginRecord) : PluginCatalogViewTarget
    data class ExtensionSettings(val plugin: InstalledPluginRecord) : PluginCatalogViewTarget
    data class PluginHome(val plugin: InstalledPluginRecord) : PluginCatalogViewTarget

    val rank: Int
        get() = when (this) {
            List -> 0
            is InstalledDetail, is RepoDetail, is PluginHome -> 1
            is PluginScheduleSettings, is ExtensionSettings -> 2
        }
}

@Composable
internal fun PluginListContent(
    uiState: PluginMarketUiState,
    enabledPluginIds: Set<String>,
    syncingPluginId: String?,
    syncStatusMessage: String?,
    missingComponents: List<PluginComponentRequirement>,
    pluginRegistryRepo: String,
    /** True filters extension components; false filters school schedule plugins. */
    extensionMode: Boolean,
    onPickLocalPlugin: () -> Unit,
    onRefreshMarket: () -> Unit,
    onOpenRepo: (String) -> Unit,
    onInstallFromGitHub: (GitHubRepoSummary) -> Unit,
    onRemovePlugin: (String) -> Unit,
    onSetPluginEnabled: (String, Boolean) -> Unit,
    onSyncPlugin: (String) -> Unit,
    onUpgradePlugin: (InstalledPluginRecord, GitHubRepoSummary) -> Unit,
    extensionActions: com.x500x.cursimple.feature.plugin.extension.ExtensionHostActions?,
    openExtensionPluginId: String?,
    onExtensionOpenConsumed: () -> Unit,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    onDetailVisibilityChange: (Boolean) -> Unit = {},
    onTopBarChange: (PluginTopBar?) -> Unit = {},
    onCloseDirectExtensionSettings: (() -> Unit)? = null,
    onStartBatchUpdate: () -> Unit = {},
) {
    var detailPluginKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Keep host-owned installation details separate from component-owned settings.
    var settingsPluginKey by rememberSaveable { mutableStateOf<String?>(null) }
    var directExtensionSettings by rememberSaveable { mutableStateOf(false) }
    var homePluginKey by rememberSaveable { mutableStateOf<String?>(null) }
    var pluginHomeNavigator by remember { mutableStateOf<(() -> Unit)?>(null) }
    val appContext = LocalContext.current.applicationContext
    // Share the list while filtering by plugin kind.
    val shownInstalled = remember(uiState.installedPlugins, extensionMode) {
        uiState.installedPlugins.filter { it.isExtension == extensionMode }
    }
    val catalogRepos = remember(uiState.allMarketRepos, uiState.marketRepos, uiState.componentRepos) {
        (uiState.allMarketRepos + uiState.marketRepos + uiState.componentRepos).distinctBy { it.fullName.lowercase() }
    }
    val shownRepos = remember(catalogRepos, extensionMode) { catalogRepos.filter { it.isExtension == extensionMode } }
    LaunchedEffect(active, openExtensionPluginId, uiState.installedPlugins, enabledPluginIds) {
        if (!active || !extensionMode) return@LaunchedEffect
        val target = openExtensionPluginId ?: return@LaunchedEffect
        val record = uiState.installedPlugins.firstOrNull { it.installKey == target && it.isExtension }
            ?: uiState.installedPlugins.filter { it.pluginId == target && it.isExtension }
                .let { matches -> matches.filter { com.x500x.cursimple.core.plugin.install.isPluginInstallEnabled(it, enabledPluginIds, uiState.installedPlugins) }.ifEmpty { matches } }
                .maxByOrNull { it.versionCode }
            ?: return@LaunchedEffect
        settingsPluginKey = installedPluginKey(record)
        directExtensionSettings = onCloseDirectExtensionSettings != null
        onExtensionOpenConsumed()
    }
    fun closeSettings() {
        val returnToCaller = directExtensionSettings
        settingsPluginKey = null
        directExtensionSettings = false
        if (returnToCaller) onCloseDirectExtensionSettings?.invoke()
    }
    var detailRepoSlug by rememberSaveable { mutableStateOf<String?>(null) }
    var catalogTab by rememberSaveable { mutableStateOf(MarketCatalogTab.Installed) }
    val installedScroll = rememberLazyListState()
    val marketScroll = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    val filteredRepos = remember(shownRepos, query) { filterMarketRepos(shownRepos, query) }
    val filteredInstalled = remember(shownInstalled, shownRepos, query) {
        filterInstalledPlugins(shownInstalled, shownRepos, query)
    }
    val detailPlugin = detailPluginKey?.let { key ->
        uiState.installedPlugins.firstOrNull { installedPluginKey(it) == key }
    }
    val settingsPlugin = settingsPluginKey?.let { key ->
        uiState.installedPlugins.firstOrNull { installedPluginKey(it) == key }
    }
    val homePlugin = homePluginKey?.let { key ->
        uiState.installedPlugins.firstOrNull { installedPluginKey(it) == key }
    }
    val detailRepo = detailRepoSlug?.let { slug -> catalogRepos.firstOrNull { it.fullName == slug } }
    SideEffect {
        if (active) onDetailVisibilityChange(detailPlugin != null || detailRepo != null || settingsPlugin != null || homePlugin != null)
    }

    // Back from settings returns one level; Back from details returns to the list.
    androidx.activity.compose.BackHandler(
        enabled = active && (settingsPluginKey != null || detailPluginKey != null || detailRepoSlug != null || homePluginKey != null),
    ) {
        if (homePluginKey != null) {
            homePluginKey = null
        } else if (settingsPluginKey != null) {
            closeSettings()
        } else {
            detailPluginKey = null
            detailRepoSlug = null
        }
    }

    val currentTarget = when {
        homePlugin != null -> PluginCatalogViewTarget.PluginHome(homePlugin)
        settingsPlugin != null && !settingsPlugin.isExtension -> PluginCatalogViewTarget.PluginScheduleSettings(settingsPlugin)
        settingsPlugin != null && extensionActions != null -> PluginCatalogViewTarget.ExtensionSettings(settingsPlugin)
        detailPlugin != null -> PluginCatalogViewTarget.InstalledDetail(detailPlugin)
        detailRepo != null -> PluginCatalogViewTarget.RepoDetail(detailRepo)
        else -> PluginCatalogViewTarget.List
    }

    // Nested pages hand their title and back action to the host bar, so only one top bar shows.
    val hostTopBarTitle = when (currentTarget) {
        is PluginCatalogViewTarget.PluginHome -> currentTarget.plugin.name
        is PluginCatalogViewTarget.InstalledDetail -> stringResource(
            if (currentTarget.plugin.isExtension) R.string.extension_detail_title else R.string.plugin_detail_title,
        )
        is PluginCatalogViewTarget.RepoDetail -> stringResource(
            if (currentTarget.repo.isExtension) R.string.extension_detail_title else R.string.plugin_detail_title,
        )
        is PluginCatalogViewTarget.PluginScheduleSettings -> stringResource(R.string.plugin_timetable_settings_title)
        else -> null
    }
    LaunchedEffect(active, currentTarget, pluginHomeNavigator, hostTopBarTitle) {
        if (!active || currentTarget is PluginCatalogViewTarget.ExtensionSettings) return@LaunchedEffect
        val topBar = hostTopBarTitle?.let { title ->
            PluginTopBar(title) {
                when (currentTarget) {
                    is PluginCatalogViewTarget.PluginHome -> pluginHomeNavigator?.invoke() ?: run { homePluginKey = null }
                    is PluginCatalogViewTarget.PluginScheduleSettings -> closeSettings()
                    is PluginCatalogViewTarget.InstalledDetail -> detailPluginKey = null
                    is PluginCatalogViewTarget.RepoDetail -> detailRepoSlug = null
                    else -> Unit
                }
            }
        }
        onTopBarChange(topBar)
    }

    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = currentTarget,
        transitionSpec = {
            val forward = targetState.rank >= initialState.rank
            sharedAxisX(forward, motionEnabled, rtl)
        },
        contentKey = { target ->
            when (target) {
                is PluginCatalogViewTarget.PluginHome -> "home:${target.plugin.packageRevision}"
                is PluginCatalogViewTarget.PluginScheduleSettings -> "schedule:${target.plugin.installKey}"
                is PluginCatalogViewTarget.ExtensionSettings -> "settings:${target.plugin.installKey}"
                is PluginCatalogViewTarget.InstalledDetail -> "installed:${target.plugin.installKey}"
                is PluginCatalogViewTarget.RepoDetail -> "repo:${target.repo.fullName}"
                PluginCatalogViewTarget.List -> "list"
            }
        },
        modifier = modifier.fillMaxSize().clipToBounds(),
        label = "PluginCatalogTransition",
    ) { target ->
        when (target) {
            is PluginCatalogViewTarget.PluginHome -> PluginHomeScreen(
                record = target.plugin,
                onBack = { homePluginKey = null },
                modifier = Modifier.fillMaxSize(),
                showTopBar = false,
                onRegisterNavigator = { pluginHomeNavigator = it },
                isCurrentInstall = {
                    val current = com.x500x.cursimple.core.data.plugin.DataStorePluginRegistryRepository(
                        appContext,
                    ).getInstalledPlugins()
                    current.any { it.packageRevision == target.plugin.packageRevision }
                },
            )
            is PluginCatalogViewTarget.PluginScheduleSettings -> {
                SchedulePluginSettingsScreen(target.plugin, onBack = { settingsPluginKey = null }, modifier = Modifier.fillMaxSize())
            }
            is PluginCatalogViewTarget.ExtensionSettings -> {
                com.x500x.cursimple.feature.plugin.extension.ExtensionSettingsScreen(
                    record = target.plugin,
                    actions = extensionActions!!,
                    onBack = ::closeSettings,
                    onRemove = {
                        onRemovePlugin(target.plugin.installKey)
                        settingsPluginKey = null
                        directExtensionSettings = false
                        detailPluginKey = null
                    },
                    modifier = Modifier.fillMaxSize(),
                    onTopBarChange = { if (active) onTopBarChange(it) },
                )
            }
            is PluginCatalogViewTarget.InstalledDetail -> {
                PluginDetailScreen(
                    plugin = target.plugin,
                    repo = catalogRepos.firstOrNull { it.fullName.equals(target.plugin.sourceRepo?.trim(), ignoreCase = true) },
                    registrySource = target.plugin.registrySourceFor(catalogRepos, pluginRegistryRepo),
                    isEnabled = isPluginInstallEnabled(target.plugin, enabledPluginIds, uiState.installedPlugins),
                    isSyncing = syncingPluginId == target.plugin.pluginId || syncingPluginId == target.plugin.installKey ||
                        uiState.checkingUpdateKey == target.plugin.installKey || uiState.upgradingKey == target.plugin.installKey || uiState.processingPlugin(target.plugin),
                    upgrade = availableUpgrade(target.plugin, uiState.copy(marketRepos = catalogRepos)),
                    onBack = { detailPluginKey = null },
                    onSetEnabled = { onSetPluginEnabled(target.plugin.installKey, it) },
                    onSync = { onSyncPlugin(target.plugin.installKey) },
                    onUpgrade = { latest ->
                        if (target.plugin.isExtension || !isPluginInstallEnabled(target.plugin, enabledPluginIds, uiState.installedPlugins)) {
                            onInstallFromGitHub(latest)
                        } else onUpgradePlugin(target.plugin, latest)
                    },
                    onOpenRepo = onOpenRepo,
                    onOpenComponent = if (target.plugin.isExtension) {
                        extensionActions?.let { actions -> { actions.openFeed(target.plugin) } }
                    } else null,
                    onOpenScheduleSettings = if (!target.plugin.isExtension) ({ settingsPluginKey = installedPluginKey(target.plugin) }) else null,
                    onOpenHome = { homePluginKey = installedPluginKey(target.plugin) },
                    onRemove = {
                        onRemovePlugin(target.plugin.installKey)
                        detailPluginKey = null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is PluginCatalogViewTarget.RepoDetail -> {
                GitHubRepoDetailScreen(
                    repo = target.repo,
                    installState = resolveRepoInstallState(
                        repoSlug = target.repo.fullName,
                        latestTag = target.repo.latestRelease?.tagName,
                        installed = uiState.installedPlugins,
                    ),
                    isLoading = uiState.isLoading,
                    isCheckingVersions = uiState.isRefreshingReleases || uiState.versionsChecking,
                    isProcessing = uiState.processingRepo(target.repo.fullName),
                    isCheckingInstall = uiState.processingRepo(target.repo.fullName) && uiState.status is PluginMarketStatus.CheckingInstallRelease,
                    registryRepo = pluginRegistryRepo,
                    onBack = { detailRepoSlug = null },
                    onOpenRepo = { onOpenRepo(target.repo.htmlUrl) },
                    onInstall = { onInstallFromGitHub(target.repo) },
                    onUninstall = onRemovePlugin,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            PluginCatalogViewTarget.List -> {
                val context = LocalContext.current
                val pagerState = rememberPagerState(
                    initialPage = catalogTab.ordinal,
                    pageCount = { MarketCatalogTab.entries.size },
                )
                LaunchedEffect(catalogTab) {
                    val target = catalogTab.ordinal
                    if (pagerState.currentPage != target) {
                        if (motionEnabled) {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate),
                            )
                        } else {
                            pagerState.scrollToPage(target)
                        }
                    }
                }
                LaunchedEffect(pagerState.settledPage) {
                    val settled = MarketCatalogTab.entries[pagerState.settledPage]
                    if (catalogTab != settled) catalogTab = settled
                }
                Column(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    MarketCatalogTabBar(
                        tab = MarketCatalogTab.entries[pagerState.currentPage],
                        onSelectTab = { catalogTab = it },
                        installedCount = shownInstalled.size,
                        marketCount = shownRepos.size,
                        indicatorOffset = pagerState.currentPage + pagerState.currentPageOffsetFraction,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 8.dp),
                    )
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                        key = { MarketCatalogTab.entries[it].name },
                    ) { pageIndex ->
                        val visibleTab = MarketCatalogTab.entries[pageIndex]
                        val marketSelected = visibleTab == MarketCatalogTab.Market
                        LazyColumn(
                            state = if (marketSelected) marketScroll else installedScroll,
                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("catalog-list"),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "controls") {
                                val hostTopBar = LocalPluginHostTopBar.current
                                val updatableCount = remember(uiState.installedPlugins, uiState.latestReleases, uiState.allMarketRepos, uiState.marketRepos, uiState.componentRepos) {
                                    uiState.availableUpdateKeys().size
                                }
                                MarketCatalogControls(
                                    tab = visibleTab,
                                    onSelectTab = { catalogTab = it },
                                    query = query,
                                    onQueryChange = { query = it },
                                    extensionMode = extensionMode,
                                    isLoading = uiState.isLoading,
                                    isRefreshingReleases = uiState.isRefreshingReleases,
                                    onImport = onPickLocalPlugin,
                                    onRefresh = onRefreshMarket,
                                    installedCount = shownInstalled.size,
                                    marketCount = shownRepos.size,
                                    updatableCount = if (hostTopBar) 0 else updatableCount,
                                    onStartBatchUpdate = if (hostTopBar) null else onStartBatchUpdate,
                                    showTabs = false,
                                )
                            }
                        if (missingComponents.isNotEmpty()) {
                            item {
                                MissingComponentsCard(
                                    components = missingComponents,
                                )
                            }
                        }

                        // Keep active operations and failures visible while omitting routine loaded-count messages.
                        val busyText = when {
                            uiState.checkingUpdateKey != null || uiState.upgradingKey != null ->
                                uiState.status?.let { context.pluginMarketStatusText(it) }
                            syncingPluginId != null -> syncStatusMessage?.takeIf { it.isNotBlank() }
                            else -> null
                        }
                        val failureText = uiState.status?.takeIf {
                            it is PluginMarketStatus.DownloadFailed ||
                                it is PluginMarketStatus.InstallFailed ||
                                it is PluginMarketStatus.ParsePackageFailed ||
                                (it is PluginMarketStatus.MarketLoadFailed && uiState.sourceErrors.isEmpty()) ||
                                it is PluginMarketStatus.ReleaseAssetMissing
                        }?.let { context.pluginMarketStatusText(it) }
                        when {
                            busyText != null -> item(key = "busy") { SchoolImportProgressCard(text = busyText) }
                            failureText != null -> item(key = "failure") { StatusCard(message = failureText) }
                        }

                        val sourceKind = if (extensionMode) MarketSourceKind.Component else MarketSourceKind.Plugin
                        items(uiState.sourceErrors.filter { it.kind == sourceKind }, key = { "source-error:${it.kind}:${it.source}" }) { failure ->
                            Box(appItemMotion()) {
                                MarketSourceErrorCard(failure, uiState.isLoading, onRefreshMarket)
                            }
                        }

                        item(key = "count") {
                            Text(
                                text = pluralStringResource(
                                    if (marketSelected && extensionMode) R.plurals.extension_search_count
                                    else if (marketSelected) R.plurals.plugin_market_search_count
                                    else R.plurals.plugin_catalog_installed_count,
                                    if (marketSelected) filteredRepos.size else filteredInstalled.size,
                                    if (marketSelected) filteredRepos.size else filteredInstalled.size,
                                ),
                                modifier = Modifier.padding(horizontal = 4.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, letterSpacing = 0.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val empty = if (marketSelected) filteredRepos.isEmpty() else filteredInstalled.isEmpty()
                        if (empty) {
                            item(key = "empty") {
                                Box(appItemMotion()) {
                                    // Centered in the free space below the search and tabs.
                                    Box(Modifier.fillParentMaxWidth().fillParentMaxHeight(0.6f), contentAlignment = Alignment.Center) {
                                        EmptyStateCard(
                                            title = when {
                                                query.isNotBlank() -> stringResource(
                                                    if (extensionMode) R.string.extension_search_empty else R.string.plugin_market_search_empty,
                                                    query.trim(),
                                                )
                                                marketSelected && uiState.isLoading -> stringResource(R.string.plugin_market_loading_title)
                                                marketSelected && extensionMode -> stringResource(R.string.extension_market_empty_title)
                                                marketSelected -> stringResource(R.string.plugin_market_empty_title)
                                                extensionMode -> stringResource(R.string.extension_installed_empty_title)
                                                else -> stringResource(R.string.plugin_market_installed_empty_title)
                                            },
                                            subtitle = when {
                                                query.isNotBlank() -> stringResource(R.string.plugin_catalog_search_empty_hint)
                                                marketSelected && uiState.isLoading -> stringResource(R.string.plugin_market_loading_subtitle)
                                                marketSelected && extensionMode -> stringResource(R.string.extension_market_empty_subtitle)
                                                marketSelected -> stringResource(R.string.plugin_market_empty_subtitle)
                                                extensionMode -> stringResource(R.string.extension_installed_empty_subtitle)
                                                else -> stringResource(R.string.plugin_market_installed_empty_subtitle)
                                            },
                                            icon = if (marketSelected) Icons.Rounded.Search
                                                else if (extensionMode) Icons.Rounded.Widgets
                                                else Icons.Rounded.Extension,
                                            isLoading = marketSelected && uiState.isLoading,
                                            action = if (!marketSelected && query.isBlank()) {
                                                {
                                                    Button(
                                                        onClick = { catalogTab = MarketCatalogTab.Market },
                                                        shape = RoundedCornerShape(19.dp),
                                                        modifier = Modifier.padding(top = 2.dp).height(38.dp),
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            stringResource(R.string.plugin_catalog_browse_market),
                                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp),
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                            } else null,
                                        )
                                    }
                                }
                            }
                        } else if (marketSelected) {
                            items(filteredRepos, key = { "repo:${it.fullName}" }) { repo ->
                                Box(appItemMotion()) {
                                    GitHubRepoCard(
                                        repo = repo,
                                        registryRepo = pluginRegistryRepo,
                                        installState = resolveRepoInstallState(repo.fullName, repo.latestRelease?.tagName, uiState.installedPlugins),
                                        isLoading = uiState.isLoading,
                                        isRefreshingReleases = uiState.isRefreshingReleases || uiState.versionsChecking,
                                        isProcessing = uiState.processingRepo(repo.fullName),
                                        isCheckingInstall = uiState.processingRepo(repo.fullName) && uiState.status is PluginMarketStatus.CheckingInstallRelease,
                                        onInstall = { onInstallFromGitHub(repo) },
                                        onOpenDetail = { detailRepoSlug = repo.fullName },
                                    )
                                }
                            }
                        } else {
                            items(filteredInstalled, key = { "installed:${installedPluginKey(it)}" }) { plugin ->
                                Box(appItemMotion()) {
                                    PluginCard(
                                        plugin = plugin,
                                        registrySource = plugin.registrySourceFor(shownRepos, pluginRegistryRepo),
                                        isEnabled = isPluginInstallEnabled(plugin, enabledPluginIds, uiState.installedPlugins),
                                        isSyncing = syncingPluginId == plugin.pluginId || syncingPluginId == plugin.installKey ||
                                            uiState.checkingUpdateKey == plugin.installKey || uiState.upgradingKey == plugin.installKey,
                                        isLoading = uiState.isLoading,
                                        isProcessing = uiState.processingPlugin(plugin),
                                        upgrade = availableUpgrade(plugin, uiState.copy(marketRepos = catalogRepos)),
                                        onSetEnabled = { onSetPluginEnabled(plugin.installKey, it) },
                                        onSync = { onSyncPlugin(plugin.installKey) },
                                        onUpgrade = { latest -> onUpgradePlugin(plugin, latest) },
                                        onInstallUpgrade = { latest -> onInstallFromGitHub(latest) },
                                        onOpenDetail = { detailPluginKey = installedPluginKey(plugin) },
                                        onOpenComponent = extensionActions?.let { actions -> { actions.openFeed(plugin) } },
                                        onOpenScheduleSettings = if (!plugin.isExtension) ({ settingsPluginKey = installedPluginKey(plugin) }) else null,
                                        onOpenHome = { homePluginKey = installedPluginKey(plugin) },
                                        onRemove = { onRemovePlugin(plugin.installKey) },
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/** Identity chip shared by plugin cards and detail pages: 42dp tile, 24dp glyph. */
@Composable
internal fun PluginIdentityChip(isExtension: Boolean, enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surfaceVariant
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isExtension) Icons.Rounded.Widgets else Icons.Rounded.Extension,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GitHubRepoCard(
    repo: GitHubRepoSummary,
    registryRepo: String,
    installState: PluginRepoInstallState,
    isLoading: Boolean,
    isRefreshingReleases: Boolean,
    onInstall: () -> Unit,
    onOpenDetail: () -> Unit,
    isProcessing: Boolean = false,
    isCheckingInstall: Boolean = false,
) {
    MarketItemSurface(
        modifier = Modifier.testTag("repo:${repo.fullName}"),
        onClick = onOpenDetail,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginIdentityChip(repo.isExtension)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = repo.displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp, lineHeight = 20.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = repo.owner,
                    modifier = Modifier.padding(top = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VersionPill(repo.latestRelease?.tagName)
            InstallStatePill(installState)
            if (repo.stars > 0) {
                StarCountPill(repo.stars)
            }
        }
        MarketSourceLabel(repo.marketSource(registryRepo))
        Text(
            text = repo.description.ifBlank { stringResource(R.string.plugin_market_repo_no_description) },
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp, lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RepoInstallButton(repo, installState, isLoading, isRefreshingReleases, onInstall, isProcessing, isCheckingInstall)
            AppOutlinedButton(
                onClick = onOpenDetail,
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(19.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.plugin_catalog_details),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun RepoInstallButton(
    repo: GitHubRepoSummary,
    installState: PluginRepoInstallState,
    isLoading: Boolean,
    isRefreshingReleases: Boolean,
    onInstall: () -> Unit,
    isProcessing: Boolean = false,
    isCheckingInstall: Boolean = false,
    fill: Boolean = false,
) {
    val hasRelease = repo.latestRelease?.tagName?.isNotBlank() == true
    Button(
        onClick = onInstall,
        enabled = hasRelease && !isLoading && installState !is PluginRepoInstallState.Installed,
        modifier = Modifier.height(38.dp).then(if (fill) Modifier.fillMaxWidth() else Modifier).testTag("install:${repo.fullName}"),
        shape = RoundedCornerShape(19.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (installState !is PluginRepoInstallState.Installed) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = when {
                isCheckingInstall -> stringResource(R.string.plugin_repo_action_checking)
                isProcessing -> stringResource(R.string.plugin_repo_action_processing)
                installState is PluginRepoInstallState.Installed -> stringResource(R.string.plugin_repo_state_installed)
                !hasRelease && isRefreshingReleases -> stringResource(R.string.plugin_catalog_loading_version)
                !hasRelease -> stringResource(R.string.plugin_market_version_missing)
                installState is PluginRepoInstallState.Updatable -> stringResource(
                    R.string.plugin_repo_action_update, displayVersion(installState.latestTag),
                )
                else -> stringResource(R.string.plugin_repo_action_install, displayVersion(repo.latestRelease!!.tagName))
            },
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun VersionPill(tag: String?) {
    val text = tag?.takeIf { it.isNotBlank() }?.let(::displayVersion) ?: stringResource(R.string.plugin_market_version_missing)
    val container = MaterialTheme.colorScheme.surfaceVariant
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
    ) {
        Box(
            modifier = Modifier.height(24.dp).padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                color = contentColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StarCountPill(stars: Int) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.tertiary,
    ) {
        Row(
            modifier = Modifier.height(24.dp).padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Rounded.Star,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = stars.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun OwnerAvatar(owner: String, size: Dp) {
    val initial = owner.firstOrNull()?.uppercase() ?: "?"
    val hash = owner.hashCode()
    val palette = listOf(
        Color(0xFF5B8DEF),
        Color(0xFFEF5B8D),
        Color(0xFF8DEF5B),
        Color(0xFF5BEFEF),
        Color(0xFFEF8D5B),
        Color(0xFFB45BEF),
    )
    val color = palette[(hash and 0x7FFFFFFF) % palette.size]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            color = if (color.luminance() >= 0.179f) Color.Black else Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

/** Prefer installed names and school aliases; normalize separators only in fallback titles. */
private fun GitHubRepoSummary.detailDisplayTitle(): String =
    (if (isExtension) displayTitle else schoolDisplayTitle()).replace('_', ' ').replace('-', ' ')

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitHubRepoDetailScreen(
    repo: GitHubRepoSummary,
    installState: PluginRepoInstallState,
    isLoading: Boolean,
    isCheckingVersions: Boolean,
    isProcessing: Boolean,
    isCheckingInstall: Boolean,
    registryRepo: String,
    onBack: () -> Unit,
    onOpenRepo: () -> Unit,
    onInstall: () -> Unit,
    onUninstall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().testTag("market-detail")) {
        MarketDetailTopBar(
            title = stringResource(if (repo.isExtension) R.string.extension_detail_title else R.string.plugin_detail_title),
            onBack = onBack,
        )
        LazyColumn(
            modifier = Modifier.weight(1f).testTag("detail-list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "identity") {
                MarketItemSurface {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PluginIdentityChip(isExtension = repo.isExtension)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            MarketDetailHeading(
                                installState.installedRecord?.name ?: repo.detailDisplayTitle(),
                                Modifier.testTag("detail-name"),
                            )
                            Text(
                                text = repo.owner,
                                modifier = Modifier.padding(top = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VersionPill(repo.latestRelease?.tagName)
                        InstallStatePill(installState)
                        if (repo.stars > 0) {
                            StarCountPill(repo.stars)
                        }
                    }
                    MarketSourceLabel(repo.marketSource(registryRepo))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RepoInstallButton(
                            repo, installState, isLoading, isCheckingVersions, onInstall, isProcessing, isCheckingInstall,
                            fill = installState.installedRecord == null,
                        )
                        installState.installedRecord?.let { installed ->
                            AppOutlinedButton(
                                onClick = { onUninstall(installed.installKey) },
                                enabled = !isLoading,
                                modifier = Modifier.height(38.dp),
                                shape = RoundedCornerShape(19.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                            ) {
                                Text(
                                    stringResource(R.string.plugin_repo_action_uninstall),
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
            item(key = "description") {
                DetailTextSection(stringResource(R.string.plugin_detail_intro)) {
                    Text(
                        text = repo.description.ifBlank { stringResource(R.string.plugin_detail_no_description) },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    )
                }
            }
            item(key = "repository") {
                DetailSection(stringResource(R.string.plugin_repo_section_repository)) {
                    MarketInfoBlock(
                        stringResource(R.string.plugin_repo_field_full_name), repo.fullName,
                        singleLine = true, valueModifier = Modifier.testTag("detail-repository-name"),
                    )
                    MarketInfoBlock(stringResource(R.string.plugin_detail_field_publisher), repo.owner, singleLine = true)
                    FlowRow(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MarketStatusBadge(stringResource(R.string.plugin_catalog_stars, repo.stars))
                        repo.language?.takeIf { it.isNotBlank() }?.let { MarketStatusBadge(it) }
                    }
                    val hasUpdated = repo.updatedAt != null
                    repo.homepageUrl?.takeIf { it.isNotBlank() }?.let {
                        MarketInfoBlock(
                            stringResource(R.string.plugin_repo_field_homepage), it,
                            singleLine = true, showDivider = hasUpdated,
                        )
                    }
                    repo.updatedAt?.let {
                        MarketInfoBlock(stringResource(R.string.plugin_repo_field_updated), it, showDivider = false)
                    }
                    if (!repo.isFresh) {
                        Text(
                            stringResource(R.string.plugin_repo_stale_notice),
                            modifier = Modifier.padding(vertical = 11.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Column(Modifier.padding(top = 4.dp, bottom = 14.dp)) {
                        AppOutlinedButton(
                            onClick = onOpenRepo,
                            modifier = Modifier.height(38.dp),
                            shape = RoundedCornerShape(19.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.plugin_repo_action_open_github),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginPlatformTabs(
    selected: PluginPlatformTab,
    onSelect: (PluginPlatformTab) -> Unit,
    modifier: Modifier = Modifier,
    updateKeys: Set<String> = emptySet(),
    installed: List<InstalledPluginRecord> = emptyList(),
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = PluginPlatformTab.visibleTabs.indexOf(selected).coerceAtLeast(0)
    val indicatorPosition by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (motionEnabled) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        } else snap(),
        label = "platform_indicator",
    )
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .drawBehind {
                    val count = PluginPlatformTab.visibleTabs.size
                    val gap = 4.dp.toPx()
                    val itemWidth = (size.width - gap * (count - 1)) / count
                    val visualPosition = if (rtl) (count - 1) - indicatorPosition else indicatorPosition
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(visualPosition * (itemWidth + gap), 0f),
                        size = Size(itemWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PluginPlatformTab.visibleTabs.forEach { tab ->
                PlatformTabChip(
                    tab = tab,
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    hasUpdates = installed.any { it.installKey in updateKeys && it.isExtension == (tab == PluginPlatformTab.Extensions) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PlatformTabChip(
    tab: PluginPlatformTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasUpdates: Boolean = false,
) {
    val haptics = com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics()
    val interactions = remember { MutableInteractionSource() }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (motionEnabled) tween(180, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "platform_tab_content",
    )
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = interactions,
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressFeedback(interactions, 0.96f)
            .testTag("platform-${tab.name.lowercase()}")
            .semantics {
                this.selected = selected
                role = Role.Tab
            },
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(tab.labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (hasUpdates) {
                Spacer(Modifier.width(6.dp))
                PluginUpdateDot()
            }
        }
    }
}

@Composable
private fun MissingComponentsCard(
    components: List<PluginComponentRequirement>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.plugin_market_missing_components_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = components.joinToString { it.id },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = stringResource(R.string.plugin_market_runtime_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginCard(
    plugin: InstalledPluginRecord,
    registrySource: String?,
    isEnabled: Boolean,
    isSyncing: Boolean,
    isLoading: Boolean,
    isProcessing: Boolean,
    upgrade: GitHubRepoSummary?,
    onSetEnabled: (Boolean) -> Unit,
    onSync: () -> Unit,
    onUpgrade: (GitHubRepoSummary) -> Unit,
    onInstallUpgrade: (GitHubRepoSummary) -> Unit,
    onOpenDetail: () -> Unit,
    onOpenComponent: (() -> Unit)?,
    onOpenScheduleSettings: (() -> Unit)? = null,
    onOpenHome: (() -> Unit)? = null,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val hasHome by produceState(false, plugin.packageRevision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.x500x.cursimple.core.plugin.storage.PluginFileStore(context).loadManifest(plugin).home != null }
                .getOrDefault(false)
        }
    }
    val declaredRows by produceState<List<com.x500x.cursimple.core.plugin.ui.PluginTimetableRowSetting>>(emptyList(), plugin.packageRevision) {
        if (!plugin.isExtension) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.x500x.cursimple.core.data.validPluginTimetableRows(
                com.x500x.cursimple.core.plugin.storage.PluginFileStore(context).loadUiSchema(plugin).timetableRows) }.getOrDefault(emptyList())
        }
    }
    var showRemoveConfirm by rememberSaveable(plugin.installKey) { mutableStateOf(false) }
    if (showRemoveConfirm) {
        AppConfirmationDialog(
            icon = Icons.Rounded.DeleteOutline,
            tone = AppDialogTone.Danger,
            title = stringResource(R.string.plugin_remove_dialog_title),
            message = stringResource(R.string.plugin_remove_dialog_message),
            confirmLabel = stringResource(R.string.plugin_remove_dialog_confirm),
            cancelLabel = stringResource(R.string.plugin_action_cancel),
            onConfirm = {
                showRemoveConfirm = false
                onRemove()
            },
            onDismiss = { showRemoveConfirm = false },
        )
    }
    MarketItemSurface(
        modifier = Modifier.testTag("installed:${plugin.installKey}"),
        onClick = onOpenDetail,
    ) {
        // Separate enablement switch from primary, details and removal actions.
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginIdentityChip(plugin.isExtension, enabled = isEnabled)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plugin.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp, lineHeight = 20.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                plugin.sourceRepo?.takeIf { it.isNotBlank() }?.let { sourceRepo ->
                    Text(
                        text = sourceRepo,
                        modifier = Modifier.padding(top = 1.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = onSetEnabled,
                enabled = !isLoading && !isSyncing,
                modifier = Modifier.testTag("toggle:${plugin.installKey}"),
            )
        }
        val origin = stringResource(
            when (plugin.source) {
                PluginInstallSource.Local -> R.string.plugin_install_origin_local
                PluginInstallSource.Bundled -> R.string.plugin_install_origin_bundled
                PluginInstallSource.Remote -> R.string.plugin_install_origin_remote
            },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VersionPill(displayVersion(plugin.version))
            if (!isEnabled) MarketStatusBadge(stringResource(R.string.plugin_catalog_disabled))
            if (upgrade != null) MarketStatusBadge(stringResource(R.string.plugin_repo_state_update), attention = true)
            if (plugin.compatibilityStatus == PluginCompatibilityStatus.Incompatible) {
                MarketStatusBadge(stringResource(R.string.plugin_catalog_incompatible), attention = true)
            }
            // Install origin sits with the other facts, as in the reference card.
            MarketStatusBadge(origin, neutral = true)
        }
        // The repository already shows under the name; only a market source adds new information.
        registrySource?.let { MarketSourceLabel(it) }
        // Component upgrades use install preview without entering school-import sync.
        if (upgrade != null && (plugin.isExtension || !isEnabled)) {
            Button(
                onClick = { onInstallUpgrade(upgrade) },
                enabled = !isLoading && !isSyncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.plugin_repo_action_update, displayVersion(upgrade.latestRelease!!.tagName)))
            }
        }
        val homeAction = if (hasHome && onOpenHome != null) onOpenHome else null
        val settingsAction = if (declaredRows.isNotEmpty() && onOpenScheduleSettings != null) onOpenScheduleSettings else null
        if (homeAction != null || settingsAction != null) {
            val homeLabel = stringResource(R.string.plugin_home_title)
            val settingsLabel = stringResource(R.string.plugin_timetable_settings_title)
            val pairPadding = PaddingValues(horizontal = 10.dp)
            val homeButton = @Composable { mod: Modifier ->
                AppOutlinedButton(
                    onClick = homeAction!!,
                    modifier = mod.testTag("plugin-home:${plugin.installKey}"),
                    contentPadding = pairPadding,
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        homeLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val settingsButton = @Composable { mod: Modifier ->
                AppOutlinedButton(
                    onClick = settingsAction!!,
                    modifier = mod.testTag("plugin-settings:${plugin.installKey}"),
                    contentPadding = pairPadding,
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        settingsLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Side by side when labels fit; narrow cards or long localized labels stack cleanly.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val baseMinWidth = if (homeLabel.length > 8 || settingsLabel.length > 8) 320f else PLUGIN_CARD_PAIR_MIN_WIDTH_DP
                val sideBySide = homeAction != null && settingsAction != null &&
                    maxWidth >= (baseMinWidth * LocalDensity.current.fontScale).dp
                if (sideBySide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        homeButton(Modifier.weight(1f))
                        settingsButton(Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (homeAction != null) homeButton(Modifier.fillMaxWidth())
                        if (settingsAction != null) settingsButton(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        val primaryAction: (@Composable (Modifier) -> Unit)? = when {
            plugin.isExtension -> { mod ->
                Button(
                    onClick = { onOpenComponent?.invoke() },
                    enabled = onOpenComponent != null,
                    modifier = mod.testTag("component-open:${plugin.installKey}"),
                ) {
                    Text(stringResource(R.string.plugin_card_action_extension_open), maxLines = 1)
                }
            }
            isEnabled -> { mod ->
                Box(mod) {
                    PluginSyncOrUpgradeButton(plugin, isSyncing || isProcessing, upgrade, onSync, onUpgrade, fill = true, blocked = isLoading)
                }
            }
            else -> null
        }
        val secondaryActions = @Composable { detailsModifier: Modifier ->
            AppOutlinedButton(
                onClick = onOpenDetail,
                modifier = detailsModifier.testTag("details:${plugin.installKey}"),
            ) {
                Text(stringResource(R.string.plugin_catalog_details), maxLines = 1)
            }
            RemoveIconButton(
                label = stringResource(if (plugin.isExtension) R.string.extension_action_remove else R.string.plugin_detail_action_remove),
                enabled = !isLoading && !isSyncing,
                onClick = { showRemoveConfirm = true },
                modifier = Modifier.testTag("remove:${plugin.installKey}"),
            )
        }
        // One row normally; narrow cards or large text give the primary action its own row so its label stays whole.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val oneRow = primaryAction == null ||
                maxWidth >= (PLUGIN_CARD_ACTION_ROW_MIN_WIDTH_DP * LocalDensity.current.fontScale).dp
            if (oneRow) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    primaryAction?.invoke(Modifier.weight(1f))
                    secondaryActions(if (primaryAction != null) Modifier else Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    primaryAction?.invoke(Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        secondaryActions(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Narrowest card content that fits the home and settings buttons side by side at 1x text. */
private const val PLUGIN_CARD_PAIR_MIN_WIDTH_DP = 280f

/** Narrowest card content that fits sync, details and remove on one row at 1x text. */
private const val PLUGIN_CARD_ACTION_ROW_MIN_WIDTH_DP = 290f

/** Distinct removal action with confirmation. */
@Composable
private fun RemoveIconButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val error = MaterialTheme.colorScheme.error
    AppOutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(38.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = error),
        border = BorderStroke(1.5.dp, error.copy(alpha = if (enabled) 0.55f else 0.12f)),
        contentPadding = PaddingValues(0.dp),
    ) {
        Icon(Icons.Rounded.DeleteOutline, contentDescription = label, modifier = Modifier.size(18.dp))
    }
}

/** An available upgrade replaces sync; successful installation then continues the import. */
@Composable
private fun PluginSyncOrUpgradeButton(
    plugin: InstalledPluginRecord,
    isSyncing: Boolean,
    upgrade: GitHubRepoSummary?,
    onSync: () -> Unit,
    onUpgrade: (GitHubRepoSummary) -> Unit,
    fill: Boolean = false,
    blocked: Boolean = false,
) {
    val newVersion = upgrade?.latestRelease?.tagName
    val buttonModifier = if (fill) Modifier.fillMaxWidth() else Modifier
    if (upgrade != null && newVersion != null && !isSyncing) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    R.string.plugin_upgrade_available_line,
                    displayVersion(newVersion),
                    displayVersion(plugin.version),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Button(onClick = { onUpgrade(upgrade) }, modifier = buttonModifier, enabled = !blocked) {
                Text(stringResource(R.string.plugin_upgrade_action_version, displayVersion(newVersion)))
            }
        }
        return
    }
    Button(
        onClick = onSync,
        enabled = !isSyncing && !blocked,
        modifier = buttonModifier,
    ) {
        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            if (isSyncing) {
                stringResource(R.string.plugin_card_action_syncing)
            } else {
                stringResource(R.string.plugin_card_action_sync)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginDetailScreen(
    plugin: InstalledPluginRecord,
    repo: GitHubRepoSummary?,
    registrySource: String?,
    isEnabled: Boolean,
    isSyncing: Boolean,
    upgrade: GitHubRepoSummary?,
    onBack: () -> Unit,
    onSetEnabled: (Boolean) -> Unit,
    onSync: () -> Unit,
    onUpgrade: (GitHubRepoSummary) -> Unit,
    onOpenRepo: (String) -> Unit,
    onOpenComponent: (() -> Unit)? = null,
    onOpenScheduleSettings: (() -> Unit)? = null,
    onOpenHome: (() -> Unit)? = null,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRemoveConfirm by rememberSaveable { mutableStateOf(false) }
    var technicalExpanded by rememberSaveable(plugin.installKey) { mutableStateOf(false) }
    val context = LocalContext.current
    val credentialStore = remember { WebLoginCredentialStore(context) }
    val manifest by produceState<com.x500x.cursimple.core.plugin.manifest.PluginManifest?>(null, plugin.packageRevision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.x500x.cursimple.core.plugin.storage.PluginFileStore(context).loadManifest(plugin) }.getOrNull()
        }
    }
    val hasHome = manifest?.home != null
    val declaredRows by produceState<List<com.x500x.cursimple.core.plugin.ui.PluginTimetableRowSetting>>(emptyList(), plugin.packageRevision) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.x500x.cursimple.core.data.validPluginTimetableRows(
                com.x500x.cursimple.core.plugin.storage.PluginFileStore(context).loadUiSchema(plugin).timetableRows) }.getOrDefault(emptyList())
        }
    }
    val credentialRevision by WebLoginCredentialStore.changesFlow.collectAsStateWithLifecycle()
    val hasSavedPasswords = remember(plugin.pluginId, credentialRevision) {
        credentialStore.hasAny(plugin.pluginId)
    }
    val compatibilityMessage = plugin.compatibilityMessage?.takeIf { it.isNotBlank() }
        ?: context.pluginCompatibilityText(resolvePluginCompatibility(plugin.apiVersion))
    val usage by produceState<PluginStorageUsage?>(null, plugin.packageRevision) {
        value = measurePluginStorage(context.filesDir, plugin)
    }
    val sourceLabel = registrySource ?: plugin.sourceRepo?.takeIf { it.isNotBlank() } ?: stringResource(
        when (plugin.source) {
            PluginInstallSource.Local -> R.string.plugin_install_origin_local
            PluginInstallSource.Bundled -> R.string.plugin_install_origin_bundled
            PluginInstallSource.Remote -> R.string.plugin_install_origin_remote
        },
    )
    Box(modifier = modifier.fillMaxSize().testTag("installed-detail")) {
        Column(Modifier.fillMaxSize()) {
            MarketDetailTopBar(
                title = stringResource(if (plugin.isExtension) R.string.extension_detail_title else R.string.plugin_detail_title),
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier.weight(1f).testTag("detail-list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "identity") {
                    MarketItemSurface {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PluginIdentityChip(plugin.isExtension, enabled = isEnabled)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                MarketDetailHeading(plugin.name, Modifier.testTag("detail-name"))
                                val identitySubtitle = plugin.sourceRepo?.takeIf { it.isNotBlank() } ?: sourceLabel
                                if (identitySubtitle.isNotBlank()) {
                                    Text(
                                        text = identitySubtitle,
                                        modifier = Modifier.padding(top = 1.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Switch(
                                checked = isEnabled,
                                onCheckedChange = onSetEnabled,
                                enabled = !isSyncing,
                                modifier = Modifier.testTag("detail-toggle"),
                            )
                        }
                        val origin = stringResource(
                            when (plugin.source) {
                                PluginInstallSource.Local -> R.string.plugin_install_origin_local
                                PluginInstallSource.Bundled -> R.string.plugin_install_origin_bundled
                                PluginInstallSource.Remote -> R.string.plugin_install_origin_remote
                            },
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            VersionPill(displayVersion(plugin.version))
                            if (!isEnabled) MarketStatusBadge(stringResource(R.string.plugin_catalog_disabled))
                            if (upgrade != null) MarketStatusBadge(stringResource(R.string.plugin_repo_state_update), attention = true)
                            if (plugin.compatibilityStatus == PluginCompatibilityStatus.Compatible) {
                                MarketStatusBadge(stringResource(R.string.plugin_catalog_compatible))
                            }
                            // The subtitle already names the origin when there is no repository.
                            if (plugin.sourceRepo?.isNotBlank() == true) MarketStatusBadge(origin, neutral = true)
                        }
                        if (plugin.sourceRepo?.isNotBlank() == true) registrySource?.let { MarketSourceLabel(it) }
                        val pairMinWidth = (PLUGIN_CARD_PAIR_MIN_WIDTH_DP * LocalDensity.current.fontScale).dp
                        // Reference layout: update on its own row, then two-up rows, then the credential action.
                        if (upgrade != null) {
                            Button(
                                onClick = { onUpgrade(upgrade) },
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                enabled = !isSyncing,
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                DetailActionButtonText(
                                    stringResource(R.string.plugin_repo_action_update, displayVersion(upgrade.latestRelease!!.tagName)),
                                )
                            }
                        }
                        val homeAction = if (hasHome) onOpenHome else null
                        val settingsAction = if (!plugin.isExtension) onOpenScheduleSettings else null
                        DetailActionPair(
                            minWidth = pairMinWidth,
                            first = homeAction?.let { open ->
                                @Composable { mod: Modifier ->
                                    DetailOutlinedAction(Icons.Rounded.Person, stringResource(R.string.plugin_home_title), open, mod.testTag("detail-plugin-home"))
                                }
                            },
                            second = settingsAction?.let { open ->
                                @Composable { mod: Modifier ->
                                    DetailOutlinedAction(Icons.Rounded.Settings, stringResource(R.string.plugin_timetable_settings_title), open, mod.testTag("detail-schedule-settings"))
                                }
                            },
                        )
                        // An available update replaces sync for enabled plugins; it continues the import once installed.
                        val primary: (@Composable (Modifier) -> Unit)? = when {
                            onOpenComponent != null -> { mod ->
                                Button(
                                    onClick = onOpenComponent,
                                    modifier = mod.height(40.dp).testTag("detail-open-component"),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                ) { DetailActionButtonText(stringResource(R.string.plugin_card_action_extension_open)) }
                            }
                            isEnabled && !plugin.isExtension && upgrade == null -> { mod ->
                                Button(
                                    onClick = onSync,
                                    enabled = !isSyncing,
                                    modifier = mod.height(40.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    DetailActionButtonText(
                                        stringResource(if (isSyncing) R.string.plugin_card_action_syncing else R.string.plugin_card_action_sync),
                                    )
                                }
                            }
                            else -> null
                        }
                        DetailActionPair(
                            minWidth = pairMinWidth,
                            first = primary,
                            second = { mod ->
                                AppOutlinedButton(
                                    onClick = { showRemoveConfirm = true },
                                    enabled = !isSyncing,
                                    modifier = mod.height(40.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = if (isSyncing) 0.12f else 0.55f)),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    DetailActionButtonText(stringResource(if (plugin.isExtension) R.string.extension_action_remove else R.string.plugin_detail_action_remove))
                                }
                            },
                        )
                        if (hasSavedPasswords) {
                            val clearedMessage = stringResource(R.string.plugin_detail_passwords_cleared)
                            DetailOutlinedAction(
                                icon = Icons.Rounded.Key,
                                label = stringResource(R.string.plugin_detail_action_clear_passwords),
                                onClick = {
                                    credentialStore.clear(plugin.pluginId)
                                    Toast.makeText(context, clearedMessage, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                item(key = "install-info") {
                    DetailSection(stringResource(R.string.plugin_detail_section_install)) {
                        Column(Modifier.testTag("detail-install-info")) {
                            val measuring = stringResource(R.string.plugin_detail_size_measuring)
                            fun size(bytes: Long?) = bytes?.let { Formatter.formatShortFileSize(context, it) } ?: measuring
                            MarketInfoBlock(
                                stringResource(R.string.plugin_detail_field_installed_at),
                                // Follow the app language, not the process default, which can lag on a cold start.
                                formatInstalledAt(plugin.installedAt, locale = LocalConfiguration.current.locales[0]),
                            )
                            MarketInfoBlock(
                                stringResource(R.string.plugin_detail_field_package_size),
                                size(usage?.packageBytes),
                                showDivider = plugin.isExtension,
                            )
                            if (plugin.isExtension) {
                                MarketInfoBlock(stringResource(R.string.plugin_detail_field_data_size), size(usage?.dataBytes))
                                MarketInfoBlock(
                                    stringResource(R.string.plugin_detail_field_total_size),
                                    size(usage?.totalBytes),
                                    showDivider = false,
                                )
                                Text(
                                    text = stringResource(R.string.plugin_detail_data_size_hint),
                                    modifier = Modifier.padding(vertical = 11.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item(key = "description") {
                    DetailTextSection(stringResource(R.string.plugin_detail_intro)) {
                        Text(
                            // Local installs have no market entry; the package's own description still applies.
                            repo?.description?.takeIf { it.isNotBlank() }
                                ?: manifest?.description?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.plugin_detail_no_description),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        )
                    }
                }
                item(key = "repository") {
                    DetailSection(stringResource(R.string.plugin_repo_section_repository)) {
                        MarketInfoBlock(
                            stringResource(R.string.plugin_repo_field_full_name),
                            plugin.sourceRepo?.takeIf { it.isNotBlank() } ?: stringResource(R.string.plugin_detail_no_repository),
                            singleLine = true, valueModifier = Modifier.testTag("detail-repository-name"),
                        )
                        if (plugin.publisher.isNotBlank()) {
                            MarketInfoBlock(stringResource(R.string.plugin_detail_field_publisher), plugin.publisher)
                        }
                        plugin.sourceRepo?.takeIf { it.isNotBlank() }?.let { slug ->
                            Column(Modifier.padding(top = 4.dp, bottom = 14.dp)) {
                                AppOutlinedButton(
                                    onClick = { onOpenRepo(repo?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://github.com/$slug") },
                                    modifier = Modifier.height(38.dp),
                                    shape = RoundedCornerShape(19.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    DetailActionButtonText(stringResource(R.string.plugin_repo_action_open_github))
                                }
                            }
                        }
                    }
                }
                if (plugin.compatibilityStatus == PluginCompatibilityStatus.Incompatible) {
                    item(key = "compatibility") {
                        DetailTextSection(stringResource(R.string.plugin_catalog_incompatible)) {
                            Text(
                                compatibilityMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 22.sp),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                item(key = "technical-toggle") {
                    MarketDetailsToggle(technicalExpanded, { technicalExpanded = !technicalExpanded }, Modifier.testTag("detail-technical-toggle"))
                }
                if (technicalExpanded) {
                    item(key = "technical-basic") {
                        DetailSection(stringResource(R.string.plugin_detail_section_basic)) {
                            val undeclared = stringResource(R.string.plugin_detail_value_undeclared)
                            DetailRow(stringResource(R.string.plugin_detail_field_plugin_id), plugin.pluginId, monospace = true)
                            DetailRow(stringResource(R.string.plugin_detail_field_api), plugin.apiVersion?.toString() ?: undeclared)
                            DetailRow(stringResource(R.string.plugin_detail_field_entry), plugin.entry.ifBlank { undeclared }, monospace = true)
                            DetailRow(
                                stringResource(R.string.plugin_detail_field_compatibility),
                                stringResource(if (plugin.compatibilityStatus == PluginCompatibilityStatus.Compatible) R.string.plugin_catalog_compatible else R.string.plugin_catalog_incompatible),
                                showDivider = compatibilityMessage != null,
                            )
                            compatibilityMessage?.let {
                                DetailRow(stringResource(R.string.plugin_detail_field_compatibility_message), it, showDivider = false)
                            }
                        }
                    }
                    item(key = "technical-permissions") {
                        DetailTextSection(stringResource(R.string.plugin_detail_section_permissions)) {
                            context.pluginPermissionListText(pluginPermissionList(plugin.permissions)).forEach { label ->
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item(key = "technical-web-engine") {
                        DetailSection(stringResource(R.string.plugin_detail_section_web_engine)) {
                            val chromiumComponent = plugin.webEngine.chromiumComponent?.takeIf { it.isNotBlank() }
                            DetailRow(stringResource(R.string.plugin_detail_field_preferred), plugin.webEngine.preferred)
                            DetailRow(
                                stringResource(R.string.plugin_detail_field_allow_chromium),
                                stringResource(if (plugin.webEngine.allowChromium) R.string.plugin_detail_value_yes else R.string.plugin_detail_value_no),
                                showDivider = chromiumComponent != null,
                            )
                            chromiumComponent?.let {
                                DetailRow(stringResource(R.string.plugin_detail_field_chromium_component), it, showDivider = false, monospace = true)
                            }
                        }
                    }
                    item(key = "technical-components") {
                        DetailTextSection(stringResource(R.string.plugin_detail_section_components)) {
                            if (plugin.components.isEmpty()) Text(stringResource(R.string.plugin_detail_value_none))
                            else plugin.components.forEach { Text(componentRequirementText(it), style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    item(key = "technical-hosts") {
                        DetailTextSection(stringResource(R.string.plugin_detail_section_allowed_hosts)) {
                            if (plugin.allowedHosts.isEmpty()) Text(stringResource(R.string.plugin_detail_value_none))
                            else plugin.allowedHosts.forEach {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        lineHeight = 21.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showRemoveConfirm) {
            AppConfirmationDialog(
                icon = Icons.Rounded.DeleteOutline,
                tone = AppDialogTone.Danger,
                title = stringResource(R.string.plugin_remove_dialog_title),
                message = stringResource(R.string.plugin_remove_dialog_message),
                confirmLabel = stringResource(R.string.plugin_remove_dialog_confirm),
                cancelLabel = stringResource(R.string.plugin_action_cancel),
                onConfirm = {
                    showRemoveConfirm = false
                    onRemove()
                },
                onDismiss = { showRemoveConfirm = false },
            )
        }
    }
}

@Composable
internal fun InstallPreviewDialog(
    preview: PluginInstallPreview,
    origin: PluginInstallOrigin?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    packageSizeBytes: Long? = null,
) {
    val context = LocalContext.current
    val manifest = preview.manifest
    val canInstall = canConfirmPluginInstall(preview)
    val allowedHosts = manifest.allowedHosts.filter { it.isNotBlank() }
    var technicalExpanded by rememberSaveable(manifest.id, manifest.version, origin?.repoSlug) { mutableStateOf(false) }
    val source = origin?.registrySource?.takeIf { it.isNotBlank() }
        ?: origin?.repoSlug?.takeIf { it.isNotBlank() }
    val sourceLabel = source?.let {
        if (isPublicMarketSource(it)) stringResource(R.string.plugin_catalog_public_source) else it
    } ?: context.pluginInstallOriginText(pluginInstallOriginLabel(preview.source, origin))
    val size = packageSizeBytes?.takeIf { it >= 0 } ?: origin?.sizeBytes?.takeIf { it >= 0 }
    val dialogHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.82f).coerceAtMost(680.dp)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.height(dialogHeight).testTag("install-preview"),
        fillBody = true,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(if (manifest.isExtension) R.string.extension_install_dialog_title else R.string.plugin_install_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("preview-scroll"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MarketDetailHeading(
                    manifest.name.ifBlank { origin?.displayName.orEmpty() },
                    Modifier.testTag("preview-name"),
                )
                VersionPill(manifest.version)
                PreviewPanel {
                    Text(
                        stringResource(R.string.plugin_detail_intro),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            letterSpacing = 0.3.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        origin?.description?.takeIf { it.isNotBlank() }
                            ?: manifest.description.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.plugin_detail_no_description),
                        modifier = Modifier.padding(top = 6.dp).testTag("preview-description"),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp, lineHeight = 21.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PreviewPanel(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    MarketInfoBlock(
                        stringResource(R.string.plugin_install_section_source), sourceLabel,
                        singleLine = true, valueModifier = Modifier.testTag("preview-source"),
                        dense = true,
                    )
                    MarketInfoBlock(
                        stringResource(R.string.plugin_install_field_size),
                        size?.let { Formatter.formatShortFileSize(context, it) } ?: stringResource(R.string.plugin_install_size_unknown),
                        valueModifier = Modifier.testTag("preview-size"),
                        showDivider = false,
                        dense = true,
                    )
                }
                // Blocking errors remain visible independently of collapsed technical sections.
                pluginInstallBlockReason(preview)?.let { reason ->
                    Text(
                        context.pluginInstallBlockReasonText(reason),
                        modifier = Modifier.testTag("preview-block-reason"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                MarketDetailsToggle(
                    technicalExpanded, { technicalExpanded = !technicalExpanded },
                    Modifier.testTag("preview-technical-toggle"),
                )
                val previewMotionEnabled = AppMotion.isMotionEnabled(context)
                AnimatedVisibility(
                    visible = technicalExpanded,
                    enter = if (previewMotionEnabled) AppMotion.revealEnter else EnterTransition.None,
                    exit = if (previewMotionEnabled) AppMotion.revealExit else ExitTransition.None,
                ) {
                    Column(
                        modifier = Modifier.testTag("preview-technical-content"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DetailTextSection(stringResource(R.string.plugin_install_section_permissions)) {
                            context.pluginPermissionListText(pluginPermissionList(manifest.permissions)).forEach { label ->
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(stringResource(R.string.plugin_install_permission_scope_note), style = MaterialTheme.typography.bodySmall)
                        }
                        DetailTextSection(stringResource(R.string.plugin_install_section_allowed_hosts)) {
                            if (allowedHosts.isEmpty()) Text(stringResource(R.string.plugin_install_allowed_hosts_empty))
                            else allowedHosts.forEach {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        lineHeight = 21.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                )
                            }
                        }
                        DetailSection(stringResource(R.string.plugin_install_section_integrity)) {
                            DetailRow(stringResource(R.string.plugin_install_field_checksum), stringResource(pluginChecksumLabelRes(preview.checksumVerified)))
                            DetailRow(
                                stringResource(R.string.plugin_install_field_signature),
                                context.pluginSignatureText(pluginSignatureLabel(preview.signatureStatus, preview.signerFingerprint)),
                            )
                            Text(
                                stringResource(R.string.plugin_install_integrity_trust_note),
                                modifier = Modifier.padding(vertical = 11.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        DetailSection(stringResource(R.string.plugin_detail_section_basic)) {
                            val undeclared = stringResource(R.string.plugin_detail_value_undeclared)
                            DetailRow(stringResource(R.string.plugin_detail_field_plugin_id), manifest.id, monospace = true)
                            DetailRow(stringResource(R.string.plugin_detail_field_publisher), manifest.publisher.ifBlank { undeclared })
                            DetailRow(stringResource(R.string.plugin_detail_field_api), manifest.apiVersion?.toString() ?: undeclared)
                            DetailRow(stringResource(R.string.plugin_detail_field_entry), manifest.entry, showDivider = false, monospace = true)
                        }
                        origin?.let {
                            DetailSection(stringResource(R.string.plugin_repo_section_repository)) {
                                MarketInfoBlock(stringResource(R.string.plugin_repo_field_full_name), it.repoSlug, singleLine = true)
                                MarketInfoBlock(
                                    stringResource(R.string.plugin_install_field_download_url), it.downloadUrl,
                                    singleLine = true, showDivider = false,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onConfirm, enabled = canInstall && !isLoading, modifier = Modifier.testTag("preview-confirm")) {
                Text(stringResource(if (isLoading) R.string.plugin_install_action_installing else R.string.plugin_install_action_install))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss, modifier = Modifier.testTag("preview-cancel")) {
                Text(stringResource(R.string.plugin_action_cancel))
            }
        },
    )
}

@Composable
internal fun WebSessionOverlay(
    request: WebSessionRequest,
    onFinish: (WebSessionPacket) -> Unit,
    onCancel: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onCancel)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xD9000000))
            .padding(12.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            PluginWebSessionScreen(
                request = request,
                onFinish = onFinish,
                onCancel = onCancel,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Pale green panel that groups prose or rows inside a dialog. */
@Composable
private fun PreviewPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(contentPadding), content = content)
    }
}

/** Reference action-button label: 13sp bold, single line, inside 38dp / radius-19 buttons. */
/** Two equal detail actions side by side; one alone fills the row, narrow or large text stacks them. */
@Composable
private fun DetailActionPair(
    minWidth: androidx.compose.ui.unit.Dp,
    first: (@Composable (Modifier) -> Unit)?,
    second: (@Composable (Modifier) -> Unit)?,
) {
    if (first == null && second == null) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (first != null && second != null && maxWidth >= minWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first?.invoke(Modifier.fillMaxWidth())
                second?.invoke(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Outlined detail action with a leading icon, 40dp tall like the reference card. */
@Composable
private fun DetailOutlinedAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AppOutlinedButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        DetailActionButtonText(label)
    }
}

@Composable
private fun DetailActionButtonText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Caption above the card; rows inside provide their own vertical padding and hairlines. */
@Composable
private fun DetailSection(title: String, content: @Composable () -> Unit) {
    DetailSectionCard(title, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), spacing = 0.dp, content = content)
}

/** Prose or list sections need breathing room because their content has no row padding. */
@Composable
private fun DetailTextSection(title: String, content: @Composable () -> Unit) {
    DetailSectionCard(title, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), spacing = 8.dp, content = content)
}

@Composable
private fun DetailSectionCard(
    title: String,
    contentPadding: PaddingValues,
    spacing: Dp,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = { content() },
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, showDivider: Boolean = true, monospace: Boolean = false) {
    MarketInfoBlock(label, value, showDivider = showDivider, monospace = monospace)
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun StatusCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    isLoading: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    // The design sets the empty state straight on the page, not in a card.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.8.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = title,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp, lineHeight = 20.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(2.dp))
            action()
        }
    }
}

internal enum class PluginPlatformTab(
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Plugins(R.string.plugin_market_tab_plugins, Icons.Rounded.Extension),

    Extensions(R.string.plugin_market_tab_extensions, Icons.Rounded.Widgets),
    /** Reserved for legacy saved page state; runtime installation is unavailable. */
    Components(R.string.plugin_market_tab_components, Icons.Rounded.Memory);

    companion object {
        val visibleTabs = listOf(Plugins, Extensions)
    }
}

internal fun installedPluginKey(plugin: InstalledPluginRecord): String =
    plugin.installKey

@Composable
@ReadOnlyComposable
private fun componentRequirementText(component: PluginComponentRequirement): String {
    val requirement = if (component.required) {
        stringResource(R.string.plugin_detail_component_required)
    } else {
        stringResource(R.string.plugin_detail_component_optional)
    }
    return buildString {
        append(component.id)
        append(" / ")
        append(component.type)
        append(" / ").append(requirement)
        component.version?.let { append(" / v").append(it) }
        component.abi?.let { append(" / ").append(it) }
    }
}

private fun Context.readContentBytes(uri: Uri): ByteArray {
    return contentResolver.openInputStream(uri)?.use { it.readLocalPackageBytes() }
        ?: error(getString(R.string.plugin_market_read_file_failed))
}

private fun Context.openExternalUrl(url: String) {
    if (url.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { startActivity(intent) }
}

private val PACKAGE_MIME_TYPES = arrayOf(
    "application/zip",
    "application/x-zip-compressed",
    "application/octet-stream",
    "*/*",
)

@Composable
private fun InstallStatePill(state: PluginRepoInstallState) {
    val labelRes = when (state) {
        is PluginRepoInstallState.Installed -> R.string.plugin_repo_state_installed
        is PluginRepoInstallState.Updatable -> R.string.plugin_repo_state_update
        PluginRepoInstallState.NotInstalled -> R.string.plugin_catalog_not_installed
    }
    val container = if (state is PluginRepoInstallState.Updatable) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
        contentColor = if (state is PluginRepoInstallState.Updatable) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
    ) {
        Box(
            modifier = Modifier.height(24.dp).padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.sp),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** Resolve the portal URL for universal web import: prefer the school catalog entry, else the plugin manifest. */
internal fun resolveUniversalPortalForPlugin(context: Context, record: InstalledPluginRecord): SchoolPortalEntry? {
    val catalogMatch = runCatching { SchoolPortalCatalog.load(context) }.getOrDefault(emptyList())
        .firstOrNull { it.pluginId == record.pluginId && SchoolPortalCatalog.isOpenablePortal(it.portalUrl) }
    if (catalogMatch != null) return catalogMatch
    val manifest = runCatching {
        com.x500x.cursimple.core.plugin.storage.PluginFileStore(context).loadManifest(record)
    }.getOrNull() ?: return null
    val url = manifest.home?.loginUrl?.takeIf(SchoolPortalCatalog::isOpenablePortal)
        ?: manifest.startUrl?.takeIf(SchoolPortalCatalog::isOpenablePortal)
        ?: return null
    return SchoolPortalEntry(
        id = "plugin:${record.pluginId}",
        name = record.name,
        portalUrl = url,
        pluginId = record.pluginId,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginSyncMethodSheet(
    pluginName: String,
    onDismiss: () -> Unit,
    onPluginImport: () -> Unit,
    onUniversalImport: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 28.dp)
                .testTag("plugin-sync-method-sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.plugin_sync_method_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$pluginName：${stringResource(R.string.plugin_sync_method_subtitle)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    PluginSyncMethodRow(
                        icon = Icons.Rounded.Extension,
                        title = stringResource(R.string.plugin_sync_method_plugin_title),
                        subtitle = stringResource(R.string.plugin_sync_method_plugin_subtitle),
                        onClick = onPluginImport,
                        modifier = Modifier.testTag("plugin-sync-method-plugin"),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 70.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    PluginSyncMethodRow(
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.plugin_sync_method_universal_title),
                        subtitle = stringResource(R.string.plugin_sync_method_universal_subtitle),
                        onClick = onUniversalImport,
                        modifier = Modifier.testTag("plugin-sync-method-universal"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PluginSyncMethodRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = press,
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .pressFeedback(press),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
