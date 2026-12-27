package com.x500x.cursimple.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import com.x500x.cursimple.app.extension.activeExtensionRecords
import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.plugin.PluginManager
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import kotlinx.coroutines.CancellationException

/** Only the active installation of the selected component can supply its shell. */
private suspend fun PluginManager.declaredLayoutShells(owner: InstalledPluginRecord): Map<String, Set<String>> {
    val shells = try {
        loadExtensionPackage(owner).first.extension?.layouts.orEmpty().map { it.shell }.toSet()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptySet()
    }
    return mapOf(owner.pluginId to shells)
}

@Composable
internal fun PluginManager.rememberEffectiveLayout(
    selection: AppLayoutSelection?,
    activeExtensions: List<InstalledPluginRecord>?,
): AppLayoutSelection? {
    val ownerId = selection?.componentOwnerId
    if (ownerId == null || activeExtensions == null) return resolveEffectiveLayout(selection, null)
    val owner = activeExtensions.firstOrNull { it.pluginId == ownerId } ?: return null
    // Reset the loading state when the owner changes, without flashing the drawer on cold start.
    return key(owner) {
        val shells by produceState<Map<String, Set<String>>?>(null) { value = declaredLayoutShells(owner) }
        resolveEffectiveLayout(selection, shells)
    }
}

internal suspend fun PluginManager.currentEffectiveLayout(saved: UserPreferences): AppLayoutSelection? {
    val ownerId = saved.appLayout?.componentOwnerId ?: return resolveEffectiveLayout(saved.appLayout, null)
    val owner = activeExtensionRecords(getInstalledPlugins(), saved.enabledPluginIds)
        .firstOrNull { it.pluginId == ownerId } ?: return null
    return resolveEffectiveLayout(saved.appLayout, declaredLayoutShells(owner))
}
