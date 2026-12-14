package com.x500x.cursimple.app.extension

import android.content.Context
import com.x500x.cursimple.core.data.UserPreferencesRepository
import com.x500x.cursimple.core.data.event.ScheduleEventRepository
import com.x500x.cursimple.feature.widget.ComponentWidgetAvailability
import com.x500x.cursimple.core.plugin.PluginManager
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.isPluginInstallEnabled
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.feature.plugin.extension.ExtensionData
import com.x500x.cursimple.feature.plugin.extension.ExtensionHostSettings
import com.x500x.cursimple.feature.plugin.extension.ExtensionLoginState
import com.x500x.cursimple.feature.plugin.extension.ExtensionStore
import com.x500x.cursimple.feature.plugin.extension.ExtensionSyncEngine
import com.x500x.cursimple.feature.plugin.extension.ExtensionSyncOutcome
import com.x500x.cursimple.feature.plugin.extension.isIgnored
import com.x500x.cursimple.feature.plugin.extension.withItemIgnored
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import com.x500x.cursimple.feature.plugin.extension.nextIgnoredDeadline
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.x500x.cursimple.core.plugin.install.PluginCompatibilityStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shared coordinator for sync, new-content notices, deadline alarms and timetable events. */
class ExtensionCoordinator(
    private val context: Context,
    private val pluginManager: PluginManager,
    private val preferences: UserPreferencesRepository,
    private val events: ScheduleEventRepository,
    private val scope: CoroutineScope,
) {
    val store: ExtensionStore = ExtensionStore.get(context)
    private val engine = ExtensionSyncEngine(context, pluginManager, store)
    private val outputsLock = Mutex()
    private val syncDueLock = Mutex()
    private val loginSync = com.x500x.cursimple.feature.plugin.extension.ComponentLoginSync(scope)
    private var knownOwners = emptySet<String>()

    init {
        scope.launch {
            store.ensureLoaded()
            combine(
                pluginManager.installedPluginsFlow,
                preferences.preferencesFlow.map { listOf(it.enabledPluginIds, it.themeAccent, it.themeMode, it.themeCustomColorArgb) }.distinctUntilChanged(),
                store.all,
            ) { records, _, data -> records.filter { it.isExtension }.map { it.pluginId }.toSet() to data.keys }
                .collect { (installed, saved) ->
                    runCatching { publishWidgetDefinitions() }
                        .onFailure { ReminderLogger.warn("extension.component_widgets.availability_failed", emptyMap(), it) }
                    // 事务按学期分区，孤立来源判断要跨全部学期，不能只看当前学期。
                    val orphanOwners = events.allEvents().mapNotNull { it.source?.componentId }.toSet()
                    val owners = knownOwners + installed + saved + orphanOwners
                    knownOwners = installed
                    for (id in saved - installed) store.remove(id)
                    owners.forEach { id ->
                        runCatching { applyOutputs(id) }
                            .onFailure { ReminderLogger.warn("extension.lifecycle.outputs_failed", mapOf("pluginId" to id), it) }
                    }
                }
        }
        scope.launch {
            combine(pluginManager.installedPluginsFlow,
                preferences.preferencesFlow.map { it.enabledPluginIds }.distinctUntilChanged(), store.all) { records, enabled, data ->
                activeExtensionRecords(records, enabled).mapNotNull { data[it.pluginId] }
            }.collectLatest { data ->
                var now = System.currentTimeMillis()
                while (true) {
                    val deadline = nextIgnoredDeadline(data, now) ?: break
                    delay((deadline - System.currentTimeMillis()).coerceAtLeast(1L))
                    now = System.currentTimeMillis()
                    refreshExpiredContent(now)
                }
            }
        }
    }

    fun syncAfterLogin(record: InstalledPluginRecord, sessionRevision: Long) {
        loginSync.start(record.pluginId, "${record.packageRevision}:$sessionRevision") {
            val data = store.get(record.pluginId)
            if (!data.loggedIn || data.sessionRevision != sessionRevision) return@start
            try {
                syncNow(record)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ReminderLogger.warn("extension.sync.after_login_failed", mapOf("pluginId" to record.pluginId), failure)
            }
        }
    }

    suspend fun syncNow(record: InstalledPluginRecord): ExtensionSyncOutcome {
        if (!isActive(record)) return ExtensionSyncOutcome.Skipped(record.pluginId, "disabled_or_removed")
        val outcome = engine.sync(record)
        if (!isActive(record)) {
            applyOutputs(record.pluginId)
            return ExtensionSyncOutcome.Skipped(record.pluginId, "disabled_or_removed")
        }
        dispatch(record, outcome)
        return outcome
    }

    suspend fun markRead(record: InstalledPluginRecord, itemId: String): ExtensionData {
        check(isActive(record)) { "组件未启用或已移除" }
        val saved = engine.markRead(record, itemId)
        ExtensionNotifier.cancelItem(context, record.pluginId, itemId)
        com.x500x.cursimple.core.data.notification.NotificationOutbox.get(context).cancelSource(record.pluginId, itemId)
        applyOutputs(record.pluginId)
        return saved
    }

    suspend fun setItemIgnored(record: InstalledPluginRecord, itemId: String, ignored: Boolean): ExtensionData {
        check(isActive(record)) { "组件未启用或已移除" }
        val saved = store.updateIfPresent(record.pluginId) { it.withItemIgnored(itemId, ignored) }
            ?: error("组件已移除")
        if (ignored) {
            ExtensionNotifier.cancelItem(context, record.pluginId, itemId)
            com.x500x.cursimple.core.data.notification.NotificationOutbox.get(context).cancelSource(record.pluginId, itemId)
        }
        applyOutputs(record.pluginId)
        return saved
    }

    /** Refresh local visibility offline; synchronize remotely only when connected. */
    fun syncDueInBackground(reason: String) {
        scope.launch {
            try {
                refreshExpiredContent()
                if (hasInternet()) syncDue()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ReminderLogger.warn("extension.sync.guard_failed", mapOf("reason" to reason), failure)
            }
        }
    }

    private fun hasInternet(): Boolean = runCatching {
        val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    /** Run due components once, skipping those already syncing. */
    suspend fun syncDue(now: Long = System.currentTimeMillis()) {
        if (!syncDueLock.tryLock()) return
        try {
            syncDueLocked(now)
        } finally {
            syncDueLock.unlock()
        }
    }

    private suspend fun syncDueLocked(now: Long) {
        store.ensureLoaded()
        for (record in enabledExtensions()) {
            val data = store.get(record.pluginId)
            if (!data.loggedIn) continue
            val sinceLast = data.lastAttemptAt?.let { now - it }?.takeIf { it >= 0 } ?: Long.MAX_VALUE
            if (sinceLast < ExtensionHostSettings.MIN_SYNC_INTERVAL_MINUTES * 60_000L - SYNC_SLACK_MS) continue
            val manifest = runCatching { pluginManager.loadExtensionPackage(record).first }.getOrNull() ?: continue
            val interval = effectiveIntervalMinutes(data, manifest)
            if (sinceLast < interval * 60_000L - SYNC_SLACK_MS) continue
            try {
                syncNow(record)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ReminderLogger.warn("extension.sync.background_failed", mapOf("pluginId" to record.pluginId), failure)
            }
        }
    }

    /**
     * Reconcile reminders and timetable events after settings, login or removal without
     * fetching again.
     */
    fun onDataChanged(pluginId: String) {
        scope.launch {
            runCatching { applyOutputs(pluginId) }
                .onFailure { ReminderLogger.warn("extension.outputs.failed", mapOf("pluginId" to pluginId), it) }
        }
    }

    suspend fun refreshExpiredContent(now: Long = System.currentTimeMillis()) {
        store.ensureLoaded()
        activeData().filterValues { it.host.ignoreOverdue }.keys.forEach { id ->
            try { applyOutputs(id, now) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { ReminderLogger.warn("extension.expiry.refresh_failed", mapOf("pluginId" to id), failure) }
        }
    }

    suspend fun fireDueReminders(now: Long = System.currentTimeMillis()) {
        refreshExpiredContent(now)
        store.ensureLoaded()
        val titles = extensionTitles()
        for ((pluginId, data) in activeData()) {
            if (!data.loggedIn || data.host.dueReminderHours <= 0) continue
            val due = dueWindowItems(data, now)
            if (due.isEmpty()) continue
            val title = titles[pluginId] ?: pluginId
            due.forEach { item -> ExtensionNotifier.notifyDue(context, pluginId, title, item, now) }
            store.updateIfPresent(pluginId) { current ->
                if (current.sessionRevision != data.sessionRevision || !current.loggedIn) return@updateIfPresent null
                current.copy(remindedKeys = current.remindedKeys + due.map { "${it.id}@${it.dueAt}" })
            }
        }
        ExtensionDueScheduler.reschedule(context, activeData().values, now)
    }

    private suspend fun dispatch(record: InstalledPluginRecord, outcome: ExtensionSyncOutcome) {
        when (outcome) {
            is ExtensionSyncOutcome.Synced -> {
                if (outcome.data.host.notifyNew && outcome.newItems.isNotEmpty()) {
                    val current = store.get(record.pluginId)
                    ExtensionNotifier.notifyNewItems(context, record.pluginId, titleOf(outcome.manifest, record),
                        outcome.newItems.filter { !it.done && !it.historical && !current.isIgnored(it, System.currentTimeMillis()) })
                }
                applyOutputs(record.pluginId)
            }
            is ExtensionSyncOutcome.LoginRequired -> {
                if (outcome.firstTime) {
                    ExtensionNotifier.notifyLoginExpired(context, record.pluginId, titleOf(outcome.manifest, record))
                }
                applyOutputs(record.pluginId)
            }
            // Failed or skipped sync preserves prior notifications and events.
            is ExtensionSyncOutcome.Failed, is ExtensionSyncOutcome.Skipped -> Unit
        }
    }

    private suspend fun applyOutputs(pluginId: String, now: Long = System.currentTimeMillis()) = outputsLock.withLock {
        store.ensureLoaded()
        val data = store.all.value[pluginId]
        val record = enabledExtensions().firstOrNull { it.pluginId == pluginId }
        // Remove events on logout or removal; retain useful cached deadlines after session expiry.
        val keep = data != null && record != null &&
            (data.loggedIn || data.loginState == ExtensionLoginState.Expired)
        val feedTypes = record?.let { runCatching { pluginManager.loadExtensionPackage(it).first.extension?.feedTypes }.getOrNull() }.orEmpty()
        data?.items?.filter { it.done || data.isIgnored(it, now) }?.forEach {
            ExtensionNotifier.cancelItem(context, pluginId, it.id)
            com.x500x.cursimple.core.data.notification.NotificationOutbox.get(context).cancelSource(pluginId, it.id)
        }
        ExtensionScheduleBridge.apply(
            events = events,
            pluginId = pluginId,
            data = data?.takeIf { keep && it.host.addToSchedule },
            now = now,
            feedTypes = feedTypes,
        )
        if (data == null || record == null || data.loginState == ExtensionLoginState.LoggedOut || data.loginState == ExtensionLoginState.Never) ExtensionNotifier.cancelAll(context, pluginId)
        ExtensionDueScheduler.reschedule(context, activeData().values, now)
        // Data arriving after install must paint every component-backed surface, including ones
        // not yet bound so an auto-bind can succeed on the first paint.
        refreshOwnedWidgets(pluginId, allInstances = true)
    }

    private suspend fun publishWidgetDefinitions() {
        val definitions = enabledExtensions().flatMap { record ->
            val manifest = pluginManager.loadExtensionPackage(record).first
            manifest.extension?.widgets.orEmpty().map { spec ->
                com.x500x.cursimple.core.data.widget.ComponentWidgetDefinition(record.pluginId, record.packageRevision, spec)
            }
        }
        val changed = com.x500x.cursimple.core.data.widget.ComponentWidgetRegistry.write(context, definitions)
        val slotsChanged = ComponentWidgetAvailability.update(context, definitions.map { it.key })
        if (changed || slotsChanged) {
            com.x500x.cursimple.feature.widget.WidgetCatalog.notifyInstalledChanged(context)
            com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context)
            // Render again after data settles so a newly installed component paints its desktop
            // surface without requiring the user to re-add the widget.
            launchUpdateWidgetsLater()
        }
        // Rate-limited internally; picker previews follow owner, data and theme changes.
        scope.launch {
            runCatching { com.x500x.cursimple.feature.widget.ComponentWidgetPreviews.refresh(context) }
                .onFailure { ReminderLogger.warn("extension.component_widgets.preview_failed", emptyMap(), it) }
        }
    }

    private var pendingWidgetRefresh: kotlinx.coroutines.Job? = null

    private fun launchUpdateWidgetsLater() {
        pendingWidgetRefresh?.cancel()
        pendingWidgetRefresh = scope.launch {
            kotlinx.coroutines.delay(1200L)
            runCatching { com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context) }
        }
    }

    suspend fun renderWidget(definition: com.x500x.cursimple.core.data.widget.ComponentWidgetDefinition, width: Float, height: Float): com.x500x.cursimple.feature.widget.ComponentWidgetRender {
        val record = enabledExtensions().firstOrNull { it.pluginId == definition.componentId && it.packageRevision == definition.revision }
            ?: error("Widget owner unavailable")
        val manifest = pluginManager.loadExtensionPackage(record).first
        require(manifest.extension?.widgets?.any { it == definition.spec } == true)
        val rendered = ComponentWidgetRenderer.render(com.x500x.cursimple.core.data.AppLocale.wrap(context), record, manifest,
            store.all.value[record.pluginId] ?: ExtensionData(record.pluginId), definition, width, height)
        require(isActive(record)) { "Widget owner changed" }
        return rendered
    }

    private suspend fun refreshOwnedWidgets(pluginId: String, allInstances: Boolean = false) {
        val manager = android.appwidget.AppWidgetManager.getInstance(context)
        val ids = com.x500x.cursimple.feature.widget.WidgetCatalog.componentProviders(context).flatMap { manager.getAppWidgetIds(it).toList() }
            .filter { allInstances || com.x500x.cursimple.core.data.widget.ComponentWidgetBindings.get(context, it)?.startsWith("$pluginId/") == true }
        if (ids.isNotEmpty()) com.x500x.cursimple.feature.widget.ComponentWidgetReceiver.updateWidgets(context, ids.toIntArray())
    }

    private suspend fun enabledExtensions(): List<InstalledPluginRecord> {
        val installed = pluginManager.getInstalledPlugins()
        val enabled = preferences.preferencesFlow.first().enabledPluginIds
        return activeExtensionRecords(installed, enabled)
    }

    private suspend fun isActive(record: InstalledPluginRecord): Boolean =
        enabledExtensions().any { it.packageRevision == record.packageRevision }

    private suspend fun activeData(): Map<String, ExtensionData> = enabledExtensions().mapNotNull { record ->
        store.all.value[record.pluginId]?.let { record.pluginId to it }
    }.toMap()

    private suspend fun extensionTitles(): Map<String, String> =
        pluginManager.getInstalledPlugins().filter { it.isExtension }.associate { record ->
            val manifest = runCatching { pluginManager.loadExtensionPackage(record).first }.getOrNull()
            record.pluginId to titleOf(manifest, record)
        }

    companion object {
        private const val SYNC_SLACK_MS = 5 * 60_000L

        fun titleOf(manifest: PluginManifest?, record: InstalledPluginRecord): String =
            manifest?.extension?.title?.takeIf(String::isNotBlank) ?: record.name

        fun effectiveIntervalMinutes(data: ExtensionData, manifest: PluginManifest): Int =
            (data.host.syncIntervalMinutes ?: manifest.extension?.syncIntervalMinutes ?: 60)
                .coerceAtLeast(ExtensionHostSettings.MIN_SYNC_INTERVAL_MINUTES)

        fun dueWindowItems(data: ExtensionData, now: Long) = data.items.filter { item ->
            val due = item.dueAt ?: return@filter false
            val remindAt = due - data.host.dueReminderHours * 3_600_000L
            !item.done && !item.historical && !data.isIgnored(item, now) && now in remindAt until due && "${item.id}@$due" !in data.remindedKeys
        }
    }
}

internal fun activeExtensionRecords(installed: List<InstalledPluginRecord>, enabled: Set<String>): List<InstalledPluginRecord> =
    installed.filter { it.isExtension && it.compatibilityStatus == PluginCompatibilityStatus.Compatible && isPluginInstallEnabled(it, enabled, installed) }
        .groupBy { it.pluginId }.values.map { records -> records.maxWith(compareBy<InstalledPluginRecord> { it.versionCode }.thenBy { it.installedAt }) }
