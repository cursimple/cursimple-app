package com.x500x.cursimple.app.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.app.download.SharedPrefsMirrorPreferenceStore
import com.x500x.cursimple.app.download.mirrorDownloaderLabels
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.feature.plugin.checkInstalledPluginUpdatesInBackground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Long-interval background heartbeat for app and installed plugin/component update checks.
 * Complements immediate foreground-open checks so update badges and release notes stay fresh
 * even when the app has been closed for hours.
 */
class UpdateHeartbeatWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ClassScheduleApplication ?: return Result.success()
        app.initializeAfterUnlock()
        val container = runCatching { app.appContainer }.getOrNull() ?: return Result.success()
        container.bootstrapJob.join()

        val prefs = container.userPreferencesRepository.preferencesFlow.first { it.loaded }
        val appAutoEnabled = prefs.autoUpdateEnabled && prefs.firstRunGuideCompleted
        if (appAutoEnabled) {
            try {
                checkAppUpdateIfDue(container, prefs.betaUpdatesEnabled, prefs.ignoredUpdateVersionCode)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ReminderLogger.warn("update.heartbeat.app_check_failed", emptyMap(), failure)
            }
        }

        if (prefs.pluginAutoUpdateCheckEnabled) {
            try {
                val persisted = checkInstalledPluginUpdatesInBackground(
                    pluginManager = container.pluginManager,
                    gitHubRegistryRepository = container.gitHubRegistryRepository,
                    userPreferencesRepository = container.userPreferencesRepository,
                )
                if (!persisted) {
                    ReminderLogger.info("update.heartbeat.plugin_check_skipped_or_unpersisted", emptyMap())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ReminderLogger.warn("update.heartbeat.plugin_check_failed", emptyMap(), failure)
            }
        }

        return Result.success()
    }

    private suspend fun checkAppUpdateIfDue(
        container: com.x500x.cursimple.app.AppContainer,
        betaUpdatesEnabled: Boolean,
        ignoredVersionCode: Int?,
    ) {
        val pollStore = UpdatePollStore(applicationContext)
        val checker = AppUpdateChecker(
            notesLanguageTag = announcementLocale(applicationContext),
            downloaderLabels = applicationContext.mirrorDownloaderLabels(),
            mirrorStore = SharedPrefsMirrorPreferenceStore(applicationContext),
        )
        AppUpdateCheckCoordinator.checkIfDue(
            pollStore = pollStore,
            versionCode = BuildConfig.VERSION_CODE,
            betaUpdatesEnabled = betaUpdatesEnabled,
            foregroundEntry = false,
            checkedThisLaunch = { true },
            runCheck = { includeBeta -> checker.check(includePrerelease = includeBeta) },
            onResult = { result ->
                when (result) {
                    is AppUpdateCheckResult.Available -> {
                        container.userPreferencesRepository.setUpdateNotice(
                            versionCode = result.info.versionCode,
                            versionName = result.info.versionName,
                            expectedBetaChannel = betaUpdatesEnabled,
                        )
                        val notice = UpdateNoticeState(
                            versionCode = result.info.versionCode,
                            versionName = result.info.versionName,
                            ignoredVersionCode = ignoredVersionCode,
                        )
                        if (shouldShowUpdateBadge(notice, BuildConfig.VERSION_CODE)) {
                            releasePrefetcher(applicationContext, checker)
                                .prefetch(result.info.tagName, result.info.releaseNotes)
                        }
                    }
                    AppUpdateCheckResult.UpToDate,
                    AppUpdateCheckResult.NoRelease,
                    is AppUpdateCheckResult.Rollback,
                    -> container.userPreferencesRepository.clearUpdateNotice(betaUpdatesEnabled)
                    else -> Unit
                }
            },
        )
    }

    companion object {
        private const val WORK_NAME = "update_heartbeat_periodic"

        fun apply(
            context: Context,
            appAutoUpdateEnabled: Boolean,
            pluginAutoUpdateEnabled: Boolean,
            pluginIntervalHours: Int,
            replace: Boolean = false,
        ) {
            val manager = WorkManager.getInstance(context.applicationContext)
            val intervalHours = resolveUpdateHeartbeatHours(
                appAutoUpdateEnabled = appAutoUpdateEnabled,
                pluginAutoUpdateEnabled = pluginAutoUpdateEnabled,
                pluginIntervalHours = pluginIntervalHours,
            )
            if (intervalHours == null) {
                manager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<UpdateHeartbeatWorker>(intervalHours, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setInitialDelay(intervalHours, TimeUnit.HOURS)
                .build()
            val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
            manager.enqueueUniquePeriodicWork(WORK_NAME, policy, request)
        }
    }
}
