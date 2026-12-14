package com.x500x.cursimple.feature.plugin

import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginInstallPreview
import com.x500x.cursimple.core.plugin.manifest.PluginPermission
import com.x500x.cursimple.core.plugin.market.github.GitHubRepoSummary

/** Security assessment for a single prepared update package in batch update review. */
enum class BatchUpdateSafety {
    /** Checksum verified, compatible, and no newly added permissions or network hosts. */
    Safe,

    /** Checksum verified and compatible, but adds permissions or network hosts compared to the installed version. */
    NeedsReview,

    /** Blocked by checksum failure, invalid signature, incompatibility, or package/download failure. */
    Blocked,
}

/** Per-item lifecycle inside a batch update session. */
enum class BatchUpdateItemStage {
    Queued,
    Checking,
    Downloading,
    Ready,
    Installing,
    Succeeded,
    Failed,
}

/** Filter category in the batch update review list. */
internal enum class BatchUpdateFilter { All, Plugins, Extensions }

data class BatchUpdateItemState(
    val record: InstalledPluginRecord,
    val repo: GitHubRepoSummary,
    val targetVersion: String,
    val stage: BatchUpdateItemStage = BatchUpdateItemStage.Queued,
    val selected: Boolean = true,
    val preview: PluginInstallPreview? = null,
    val origin: PluginInstallOrigin? = null,
    val packageSizeBytes: Long? = null,
    val downloadProgress: PluginDownloadProgress? = null,
    val newlyAddedPermissions: List<PluginPermission> = emptyList(),
    val newlyAddedHosts: List<String> = emptyList(),
    val safety: BatchUpdateSafety? = null,
    val failureError: Throwable? = null,
    val releaseAssetMissing: Boolean = false,
) {
    val installKey: String get() = record.installKey
    val isExtension: Boolean get() = record.isExtension
    val canInstall: Boolean
        get() = stage == BatchUpdateItemStage.Ready && preview != null && canConfirmPluginInstall(preview)
}

data class BatchPluginUpdateState(
    val items: List<BatchUpdateItemState> = emptyList(),
    val preparing: Boolean = false,
    val installing: Boolean = false,
    val completed: Boolean = false,
) {
    val totalCount: Int get() = items.size
    val preparedCount: Int
        get() = items.count {
            it.stage != BatchUpdateItemStage.Queued &&
                it.stage != BatchUpdateItemStage.Checking &&
                it.stage != BatchUpdateItemStage.Downloading
        }
    val readyCount: Int get() = items.count { it.canInstall }
    val selectedCount: Int get() = items.count { it.selected && it.canInstall }
    val safeCount: Int get() = items.count { it.safety == BatchUpdateSafety.Safe }
    val reviewCount: Int get() = items.count { it.safety == BatchUpdateSafety.NeedsReview }
    val blockedCount: Int
        get() = items.count { it.safety == BatchUpdateSafety.Blocked || it.stage == BatchUpdateItemStage.Failed }
    val succeededCount: Int get() = items.count { it.stage == BatchUpdateItemStage.Succeeded }
    val failedCount: Int get() = items.count { it.stage == BatchUpdateItemStage.Failed }
    val hasPlugins: Boolean get() = items.any { !it.isExtension }
    val hasExtensions: Boolean get() = items.any { it.isExtension }
}

/** Collect every installed plugin or component that has a newer available release. */
fun PluginMarketUiState.availableUpgrades(): List<Pair<InstalledPluginRecord, GitHubRepoSummary>> {
    val catalogRepos = (allMarketRepos + marketRepos + componentRepos).distinctBy { it.fullName.lowercase() }
    val snapshot = copy(marketRepos = catalogRepos)
    return installedPlugins.mapNotNull { record ->
        val upgrade = availableUpgrade(record, snapshot) ?: return@mapNotNull null
        record to upgrade
    }
}

/** Compute security assessment and newly added permissions/hosts against the currently installed version. */
internal fun assessBatchUpdateSafety(
    installed: InstalledPluginRecord,
    preview: PluginInstallPreview,
): Triple<BatchUpdateSafety, List<PluginPermission>, List<String>> {
    val existingPermissions = installed.permissions.toSet()
    val newPermissions = preview.manifest.permissions.distinct().filter { it !in existingPermissions }
    val existingHosts = installed.allowedHosts.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val newHosts = preview.manifest.allowedHosts
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.lowercase() !in existingHosts }
        .distinctBy { it.lowercase() }
    val safety = when {
        !canConfirmPluginInstall(preview) -> BatchUpdateSafety.Blocked
        newPermissions.isNotEmpty() || newHosts.isNotEmpty() -> BatchUpdateSafety.NeedsReview
        else -> BatchUpdateSafety.Safe
    }
    return Triple(safety, newPermissions, newHosts)
}

/** Filter batch update items by category and free-text query across name, id, repo, description and version. */
internal fun filterBatchUpdateItems(
    items: List<BatchUpdateItemState>,
    query: String,
    filter: BatchUpdateFilter = BatchUpdateFilter.All,
): List<BatchUpdateItemState> {
    val byKind = when (filter) {
        BatchUpdateFilter.All -> items
        BatchUpdateFilter.Plugins -> items.filter { !it.isExtension }
        BatchUpdateFilter.Extensions -> items.filter { it.isExtension }
    }
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return byKind
    return byKind.filter { item ->
        val manifest = item.preview?.manifest
        listOfNotNull(
            item.record.name,
            item.record.pluginId,
            item.record.sourceRepo,
            item.record.version,
            item.targetVersion,
            item.repo.displayTitle,
            item.repo.fullName,
            item.repo.description,
            manifest?.name,
            manifest?.description,
            manifest?.publisher,
        ).any { it.contains(needle, ignoreCase = true) }
    }
}
