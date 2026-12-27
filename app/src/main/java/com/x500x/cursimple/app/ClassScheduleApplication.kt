package com.x500x.cursimple.app

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.x500x.cursimple.app.download.MirrorDownloader
import com.x500x.cursimple.app.download.mirrorDownloaderLabels
import com.x500x.cursimple.app.download.SharedPrefsMirrorPreferenceStore
import com.x500x.cursimple.app.holiday.HolidayCalendarSyncer
import com.x500x.cursimple.app.holiday.HolidayEveNoticeWorker
import com.x500x.cursimple.app.holiday.HolidaySyncOutcome
import com.x500x.cursimple.app.holiday.holidaySyncYears
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.app.notice.AlarmPreNoticeScheduler
import com.x500x.cursimple.app.notice.ClassNoticeGateway
import com.x500x.cursimple.app.notice.classNoticeScheduleChanged
import android.os.Build
import com.x500x.cursimple.app.reminder.AlarmRuntimeMaintenance
import com.x500x.cursimple.app.reminder.AlarmSyncScheduler
import com.x500x.cursimple.app.reminder.AutoSilenceController
import com.x500x.cursimple.app.reminder.ReminderGuardJobService
import com.x500x.cursimple.app.util.AppDiagnosticsFileSink
import com.x500x.cursimple.app.util.AppDiagnosticsLogger
import com.x500x.cursimple.app.util.CategoryFilteredPluginSink
import com.x500x.cursimple.app.util.CategoryFilteredSink
import com.x500x.cursimple.app.util.LogCleanupScheduler
import com.x500x.cursimple.app.util.PluginFileLogSink
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.plugin.logging.PluginLogger
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.model.ReminderSyncReason
import com.x500x.cursimple.feature.widget.ScheduleWidgetUpdater
import com.x500x.cursimple.feature.widget.applyWidgetProviderVisibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ClassScheduleApplication : Application(), androidx.work.Configuration.Provider {
    override val workManagerConfiguration by lazy { androidx.work.Configuration.Builder().build() }

    lateinit var appContainer: AppContainer
        private set

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        initializeAfterUnlock()
    }

    @Synchronized
    fun initializeAfterUnlock() {
        if (::appContainer.isInitialized || getSystemService(android.os.UserManager::class.java)?.isUserUnlocked == false) return
        // Catch up missed notices only while the class has not started.
        var startedActivities = 0
        registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) {
                val becameForeground = ++startedActivities == 1
                if (becameForeground) {
                    com.x500x.cursimple.app.reminder.ReminderGuardForegroundService.startIfEnabled(activity)
                    appScope.launch {
                        runCatching {
                            com.x500x.cursimple.app.notice.ClassNoticeGateway.catchUpIfMissed(activity.applicationContext)
                        }.onFailure { ReminderLogger.warn("class_notice.catch_up.failure", emptyMap(), it) }
                        com.x500x.cursimple.app.notice.MemoReminderScheduler.refresh(this@ClassScheduleApplication)
                        syncDateDataIfDue()
                        runCatching { HolidayEveNoticeWorker.checkTonight(activity.applicationContext) }
                            .onFailure { ReminderLogger.warn("holiday.eve_notice.check_failed", emptyMap(), it) }
                        runCatching {
                            com.x500x.cursimple.app.greeting.FestivalGreeting.postIfDue(activity.applicationContext, catchUp = true)
                        }
                    }
                }
            }

            override fun onActivityStopped(activity: android.app.Activity) {
                if (startedActivities > 0) startedActivities--
                if (startedActivities == 0) {
                    // Complete scheduling before the process can be suspended in the background.
                    val app = activity.applicationContext
                    appScope.launch {
                        runCatching { com.x500x.cursimple.app.reminder.ReminderGuardJobService.onAppBackground(app) }
                            .onFailure { ReminderLogger.warn("reminder.silent_guard.background.failure", emptyMap(), it) }
                    }
                }
            }

            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) = Unit
            override fun onActivityResumed(activity: android.app.Activity) = Unit
            override fun onActivityPaused(activity: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) = Unit
            override fun onActivityDestroyed(activity: android.app.Activity) = Unit
        })
        val diagnosticsSink = CategoryFilteredSink(this, AppDiagnosticsFileSink(this))
        AppDiagnosticsLogger.setSink(diagnosticsSink)
        ReminderLogger.setSink(diagnosticsSink)
        PluginLogger.setSink(CategoryFilteredPluginSink(this, PluginFileLogSink(this)))
        AppDiagnosticsLogger.info(
            "app.lifecycle.on_create",
            mapOf(
                "sdk" to Build.VERSION.SDK_INT,
                "android" to Build.VERSION.RELEASE,
                "packageName" to packageName,
            ),
        )
        appContainer = AppContainer(this)
        com.x500x.cursimple.feature.widget.WidgetDayChangeWatcher.register(this)
        appScope.launch(Dispatchers.IO) {
            val app = this@ClassScheduleApplication
            AlarmSyncScheduler.schedulePeriodicSync(app)
            AlarmSyncScheduler.scheduleDailyGuard(app)
            HolidayEveNoticeWorker.schedule(app)
            com.x500x.cursimple.app.greeting.FestivalGreetingWorker.schedule(app)
            com.x500x.cursimple.app.extension.ExtensionSyncWorker.schedule(app)
            LogCleanupScheduler.schedule(app)
            removeLegacyKeepAliveChannel()
        }
        appScope.launch {
            runCatching { com.x500x.cursimple.app.webdav.WebDavAutoBackupWorker.syncFromSettings(this@ClassScheduleApplication) }
        }
        appScope.launch {
            appContainer.bootstrapJob.join()
            var appliedOnce = false
            appContainer.userPreferencesRepository.preferencesFlow
                .map { prefs ->
                    if (!prefs.loaded) null else Triple(
                        prefs.autoUpdateEnabled && prefs.firstRunGuideCompleted,
                        prefs.pluginAutoUpdateCheckEnabled,
                        prefs.pluginUpdateCheckIntervalHours,
                    )
                }
                .distinctUntilChanged()
                .collect { config ->
                    val (appAuto, pluginAuto, pluginHours) = config ?: return@collect
                    val replace = appliedOnce
                    appliedOnce = true
                    runCatching {
                        com.x500x.cursimple.app.update.UpdateHeartbeatWorker.apply(
                            context = this@ClassScheduleApplication,
                            appAutoUpdateEnabled = appAuto,
                            pluginAutoUpdateEnabled = pluginAuto,
                            pluginIntervalHours = pluginHours,
                            replace = replace,
                        )
                    }.onFailure { ReminderLogger.warn("update.heartbeat.schedule_failed", emptyMap(), it) }
                }
        }
        // The notification outlet performs no network work without bound targets.
        appContainer.notificationDeliveryCoordinator
        com.x500x.cursimple.feature.widget.ComponentWidgetHooks.render = appContainer.extensionCoordinator::renderWidget
        // The widget guard supplements delayed WorkManager component sync.
        com.x500x.cursimple.feature.widget.WidgetGuardHooks.onGuardTick = {
            appContainer.extensionCoordinator.syncDueInBackground("widget_guard")
        }

        appScope.launch {
            // Hide vendor-specific duplicate providers elsewhere; query packages off the UI thread.
            applyWidgetProviderVisibility(this@ClassScheduleApplication)
        }

        appScope.launch {
            AppLocale.syncCacheFrom(this@ClassScheduleApplication, appContainer.userPreferencesRepository)
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            // Observe persisted scheduling inputs, including restores and timing parameter changes.
            appContainer.userPreferencesRepository.preferencesFlow
                .map { it.classNotice }
                .distinctUntilChanged { previous, current -> !classNoticeScheduleChanged(previous, current) }
                .collect {
                    runCatching { ClassNoticeGateway.reschedule(this@ClassScheduleApplication) }
                        .onFailure { error -> ReminderLogger.warn("class_notice.settings.reschedule.failure", emptyMap(), error) }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            // Enable silent guard alarms and jobs together; no persistent notification is needed.
            appContainer.userPreferencesRepository.preferencesFlow
                .map { it.alarmKeepAliveEnabled }
                .distinctUntilChanged()
                .collectIndexed { index, enabled ->
                    ReminderGuardJobService.applyPreference(this@ClassScheduleApplication, enabled)
                    if (!enabled) com.x500x.cursimple.app.reminder.ReminderGuardForegroundService.setEnabled(this@ClassScheduleApplication, false)
                    if (enabled) {
                        runCatching {
                            if (index == 0) AutoSilenceController.evaluate(this@ClassScheduleApplication, "startup")
                            else AlarmRuntimeMaintenance.onAlarmStarted(this@ClassScheduleApplication)
                        }
                            .onFailure { ReminderLogger.warn("reminder.silent_guard.resync.failure", emptyMap(), it) }
                    }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            combine(
                appContainer.reminderRepository.systemAlarmRecordsFlow
                    .map { records -> records.filter { it.enabled }.map { it.alarmKey to it.triggerAtMillis }.toSet() },
                appContainer.userPreferencesRepository.preferencesFlow.map { it.alarmPreNotice },
            ) { records, settings -> records to settings }
                .distinctUntilChanged()
                .collect {
                    runCatching { AlarmPreNoticeScheduler.reschedule(this@ClassScheduleApplication) }
                        .onFailure { error -> ReminderLogger.warn("alarm_pre_notice.reschedule.failure", emptyMap(), error) }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            // Force-stop clears alarms and blocks background delivery until the app is reopened.
            runCatching { appContainer.ensureAlarmRuntimeHealth() }
                .onFailure { error ->
                    ReminderLogger.warn("reminder.startup.health_check.failure", emptyMap(), error)
                }
            runCatching {
                val guardEnabled = appContainer.userPreferencesRepository.preferencesFlow.first().alarmKeepAliveEnabled
                appContainer.runSharedAlarmIntegrityCheck(ReminderSyncReason.WidgetRefresh, includeTomorrow = guardEnabled)
            }.onFailure { ReminderLogger.warn("reminder.startup.sync.failure", emptyMap(), it) }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.userPreferencesRepository.preferencesFlow
                .map { it.debugForcedDateTime }
                .distinctUntilChanged()
                .onEach { BeijingTime.setForcedNow(it) }
                .widgetRefreshes { it != null }
                .collect { appContainer.refreshWidgets() }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.userPreferencesRepository.preferencesFlow
                .map { it.appTimeZoneId }
                .distinctUntilChanged()
                .onEach { zoneId ->
                    BeijingTime.setOverrideZone(
                        zoneId?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() },
                    )
                }
                .widgetRefreshes { it != null }
                .collect { appContainer.refreshWidgets() }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.userPreferencesRepository.preferencesFlow
                .map { Triple(it.themeMode, it.themeAccent, it.themeCustomColorArgb) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    appContainer.refreshWidgetPresentation()
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            combine(
                appContainer.memoRepository.notesFlow.map { notes ->
                    notes.filter { !it.completed && it.reminders.isNotEmpty() }
                        .associate { it.id to it.reminders }
                }.distinctUntilChanged(),
                appContainer.userPreferencesRepository.preferencesFlow.map { it.appTimeZoneId }.distinctUntilChanged(),
            ) { notes, zone -> notes to zone }
                .collect { com.x500x.cursimple.app.notice.MemoReminderScheduler.refresh(this@ClassScheduleApplication) }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.memoRepository.notesFlow.distinctUntilChanged()
                .onEach { appContainer.notificationDeliveryCoordinator.onMemosChanged() }
                .widgetRefreshes()
                .collect {
                    runCatching { com.x500x.cursimple.feature.widget.MemoTodoWidgetReceiver.updateWidgets(this@ClassScheduleApplication) }
                        .onFailure { error -> AppDiagnosticsLogger.warn("widget.memo.refresh.failure", emptyMap(), error) }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.scheduleEventRepository.eventsFlow
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    runCatching { ScheduleWidgetUpdater.refreshForEvents(this@ClassScheduleApplication) }
                        .onFailure { error -> AppDiagnosticsLogger.warn("widget.events_refresh.failure", emptyMap(), error) }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            var knownEventIds: Set<String> = emptySet()
            combine(
                appContainer.scheduleEventRepository.eventsFlow,
                appContainer.userPreferencesRepository.preferencesFlow.map { it.scheduleEventReminder },
            ) { events, reminder -> events to reminder }
                .distinctUntilChanged()
                .collect { (events, _) ->
                    // Reschedule only covers surviving events; cancel alarms of events removed since the last pass.
                    // Events deleted before this process started are not tracked, and their receiver ignores them anyway.
                    val currentIds = events.mapTo(HashSet()) { it.id }
                    (knownEventIds - currentIds).forEach { removedId ->
                        runCatching { com.x500x.cursimple.app.notice.ScheduleEventReminderScheduler.cancel(this@ClassScheduleApplication, removedId) }
                    }
                    knownEventIds = currentIds
                    runCatching { com.x500x.cursimple.app.notice.ScheduleEventReminderScheduler.reschedule(this@ClassScheduleApplication) }
                        .onFailure { error -> ReminderLogger.warn("event_reminder.reschedule.failure", emptyMap(), error) }
                }
        }

        appScope.launch {
            appContainer.bootstrapJob.join()
            appContainer.widgetPreferencesRepository.themePreferencesFlow
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    appContainer.refreshWidgetPresentation()
                }
        }
    }

    /**
     * Refresh calendar data on foreground entry, with a one-hour cooldown; background launches
     * do not fetch.
     */
    private suspend fun syncDateDataIfDue() {
        val prefs = getSharedPreferences(DATE_DATA_PREFS, MODE_PRIVATE)
        val now = System.currentTimeMillis()
        appContainer.bootstrapJob.join()
        // Until holiday data has been fetched once (first launch, or earlier attempts offline), skip the cooldown.
        if (now - prefs.getLong(KEY_DATE_DATA_SYNCED_AT, 0L) in 0 until DATE_DATA_MIN_INTERVAL_MILLIS &&
            appContainer.userPreferencesRepository.preferencesFlow.first().holidayCalendar.syncedYears.isNotEmpty()
        ) return
        prefs.edit().putLong(KEY_DATE_DATA_SYNCED_AT, now).apply()
        syncHolidayCalendar()
        runCatching {
            com.x500x.cursimple.app.greeting.FestivalDataset.sync(this, dateDataDownloader())
        }.onFailure { AppDiagnosticsLogger.warn("date_data.festival_sync.failure", emptyMap(), it) }
    }

    private fun dateDataDownloader() = MirrorDownloader(
        labels = mirrorDownloaderLabels(),
        preferenceStore = SharedPrefsMirrorPreferenceStore(this),
    )

    private suspend fun syncHolidayCalendar() {
        runCatching {
            val repository = appContainer.userPreferencesRepository
            val cached = repository.preferencesFlow.first().holidayCalendar.syncedYears
            val syncer = HolidayCalendarSyncer(dateDataDownloader())
            val updated = syncer
                .sync(years = holidaySyncYears(BeijingTime.today()), cached = cached, force = true)
                .filterIsInstance<HolidaySyncOutcome.Updated>()
                .map { it.year }
            if (updated.isNotEmpty()) {
                repository.putSyncedHolidayYears(updated)
                appContainer.refreshWidgets()
            }
        }
    }

    private fun removeLegacyKeepAliveChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            getSystemService(NotificationManager::class.java)
                ?.deleteNotificationChannel(LEGACY_KEEP_ALIVE_CHANNEL_ID)
        }
    }

    private companion object {
        const val LEGACY_KEEP_ALIVE_CHANNEL_ID = "course_alarm_keep_alive"
        const val DATE_DATA_PREFS = "date_data_sync"
        const val KEY_DATE_DATA_SYNCED_AT = "synced_at"
        const val DATE_DATA_MIN_INTERVAL_MILLIS = 60 * 60 * 1000L
    }
}
