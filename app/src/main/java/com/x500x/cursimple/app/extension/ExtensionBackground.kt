package com.x500x.cursimple.app.extension

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.data.toLocale
import com.x500x.cursimple.core.plugin.install.isPluginInstallEnabled
import com.x500x.cursimple.feature.plugin.home.PluginHomeRefresh
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.feature.plugin.extension.ExtensionData
import com.x500x.cursimple.feature.plugin.extension.nextIgnoredDeadline
import com.x500x.cursimple.feature.plugin.extension.isIgnored
import com.x500x.cursimple.feature.plugin.extension.isNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Network-constrained worker checks due components and opted-in school plugin homes.
 */
class ExtensionSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? ClassScheduleApplication)?.appContainer ?: return Result.success()
        try {
            container.extensionCoordinator.syncDue()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            ReminderLogger.warn("extension.worker.failed", emptyMap(), failure)
        }
        val installed = container.pluginManager.getInstalledPlugins()
        val enabled = container.userPreferencesRepository.preferencesFlow.first().enabledPluginIds
        val language = (AppLocale.current(applicationContext).toLocale()
            ?: applicationContext.resources.configuration.locales[0]).toLanguageTag()
        for (record in installed.filter { !it.isExtension && isPluginInstallEnabled(it, enabled, installed) }) {
            PluginHomeRefresh.refreshDue(applicationContext, record, language) {
                val current = container.pluginManager.getInstalledPlugins()
                val keys = container.userPreferencesRepository.preferencesFlow.first().enabledPluginIds
                current.any { it.packageRevision == record.packageRevision && isPluginInstallEnabled(it, keys, current) }
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "extension_feed_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ExtensionSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** Wake for a reminder or overdue-visibility change without requiring exact-alarm access. */
object ExtensionDueScheduler {

    fun reschedule(context: Context, all: Collection<ExtensionData>, now: Long) {
        val next = nextWakeAt(all, now)
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        if (next == null) { alarms.cancel(pending); return }
        runCatching {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        }.onFailure { ReminderLogger.warn("extension.due.schedule_failed", emptyMap(), it) }
    }

    internal fun nextWakeAt(all: Collection<ExtensionData>, now: Long): Long? {
        val reminder = all.asSequence()
            .filter { it.loggedIn && it.host.dueReminderHours > 0 }
            .flatMap { data ->
                data.items.asSequence()
                    .filter { !it.done && !it.historical && !it.isNotice() && !data.isIgnored(it, now) && "${it.id}@${it.dueAt}" !in data.remindedKeys }
                    .mapNotNull { item -> item.dueAt?.takeIf { it > now } }
                    .map { due -> (due - data.host.dueReminderHours * 3_600_000L).coerceAtLeast(now + 60_000L) }
            }
            .minOrNull()
        return listOfNotNull(reminder, nextIgnoredDeadline(all, now)).minOrNull()
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ExtensionDueReceiver::class.java).setAction(ACTION_DUE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal const val ACTION_DUE = "com.x500x.cursimple.action.EXTENSION_DUE"
    private const val REQUEST_CODE = 0x0E71
}

class ExtensionDueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ExtensionDueScheduler.ACTION_DUE) return
        val container = (context.applicationContext as? ClassScheduleApplication)?.appContainer ?: return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                container.extensionCoordinator.fireDueReminders()
            } catch (error: Throwable) {
                ReminderLogger.warn("extension.due.fire_failed", emptyMap(), error)
            } finally {
                pending.finish()
            }
        }
    }
}
