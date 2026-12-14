package com.x500x.cursimple.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal data class WidgetAlarmGuardSlot(
    val index: Int,
    val triggerElapsedRealtime: Long,
    val requestCode: Int,
)

internal object WidgetAlarmGuardScheduler {
    @Synchronized
    fun ensureScheduled(context: Context, afterMaintenance: Boolean = false) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = app.getSharedPreferences("widget_guard", Context.MODE_PRIVATE)
        val now = SystemClock.elapsedRealtime()
        val due = prefs.getLong("next_elapsed", 0L)
        val health = widgetGuardHealth(registeredSlotCount(app), GUARD_COUNT)
        if (!afterMaintenance && health == WidgetGuardHealth.Healthy && due > now && due - now <= GUARD_INTERVAL_MILLIS) return
        if (health != WidgetGuardHealth.Healthy) {
            ReminderLogger.info(
                "widget.alarm_guard.health",
                mapOf("health" to health.name, "expected" to GUARD_COUNT),
            )
        }
        val plan = schedulePlan(now)
        plan.forEach { slot ->
            runCatching {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME, slot.triggerElapsedRealtime, guardPendingIntent(app, slot))
            }.onFailure { error ->
                ReminderLogger.warn(
                    "widget.alarm_guard.schedule.failure",
                    mapOf(
                        "index" to slot.index,
                        "triggerElapsedRealtime" to slot.triggerElapsedRealtime,
                        "requestCode" to slot.requestCode,
                    ),
                    error,
                )
            }
        }
        prefs.edit().putLong("next_elapsed", plan.first().triggerElapsedRealtime).apply()
    }

    internal fun schedulePlan(nowElapsedRealtime: Long): List<WidgetAlarmGuardSlot> {
        return (0 until GUARD_COUNT).map { index ->
            WidgetAlarmGuardSlot(
                index = index,
                triggerElapsedRealtime = nowElapsedRealtime + GUARD_INTERVAL_MILLIS * (index + 1L),
                requestCode = requestCodeForIndex(index),
            )
        }
    }

    internal fun requestCodeForIndex(index: Int): Int =
        REQUEST_CODE_BASE + index

    private fun registeredSlotCount(context: Context): Int =
        (0 until GUARD_COUNT).count { index ->
            val intent = Intent(context, WidgetAlarmGuardReceiver::class.java).apply {
                action = ACTION_GUARD_TICK
                setPackage(context.packageName)
            }
            PendingIntent.getBroadcast(
                context,
                requestCodeForIndex(index),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) != null
        }

    private fun guardPendingIntent(context: Context, slot: WidgetAlarmGuardSlot): PendingIntent {
        val intent = Intent(context, WidgetAlarmGuardReceiver::class.java).apply {
            action = ACTION_GUARD_TICK
            setPackage(context.packageName)
            putExtra(EXTRA_INDEX, slot.index)
            putExtra(EXTRA_TRIGGER_ELAPSED_REALTIME, slot.triggerElapsedRealtime)
        }
        return PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    const val ACTION_GUARD_TICK = "com.x500x.cursimple.feature.widget.action.ALARM_GUARD_TICK"

    internal const val GUARD_INTERVAL_MILLIS = 45L * 60L * 1000L
    internal const val GUARD_COUNT = 3
    internal const val REQUEST_CODE_BASE = 6405

    private const val EXTRA_INDEX = "com.x500x.cursimple.feature.widget.extra.ALARM_GUARD_INDEX"
    private const val EXTRA_TRIGGER_ELAPSED_REALTIME =
        "com.x500x.cursimple.feature.widget.extra.ALARM_GUARD_TRIGGER_ELAPSED_REALTIME"
}

internal object WidgetAlarmGuardRunner {
    private var lastRun: Long? = null

    @Synchronized
    private fun claim(now: Long): Boolean {
        if (lastRun?.let { now - it in 0L until 60_000L } == true) return false
        lastRun = now
        return true
    }

    suspend fun run(context: Context, reason: String) {
        val app = context.applicationContext
        if (!claim(SystemClock.elapsedRealtime())) return

        WidgetAlarmGuardScheduler.ensureScheduled(app, afterMaintenance = true)

        runCatching {
            WidgetSystemAlarmSynchronizer.reconcileToday(app)
        }.onFailure { error ->
            ReminderLogger.warn(
                "widget.alarm_guard.reconcile.failure",
                mapOf("reason" to reason),
                error,
            )
        }

        // Start due component checks asynchronously without waiting for completion.
        runCatching {
            WidgetGuardHooks.onGuardTick?.invoke(app)
        }.onFailure { error ->
            ReminderLogger.warn("widget.alarm_guard.hook.failure", mapOf("reason" to reason), error)
        }

        runCatching {
            ScheduleWidgetUpdater.refreshAll(app)
        }.onFailure { error ->
            ReminderLogger.warn(
                "widget.alarm_guard.refresh_widgets.failure",
                mapOf("reason" to reason),
                error,
            )
        }
    }
}

class WidgetAlarmGuardReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val boundary = intent.action == WidgetBoundaryRefreshScheduler.ACTION_BOUNDARY
        if (!boundary && intent.action != WidgetAlarmGuardScheduler.ACTION_GUARD_TICK) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                if (boundary) {
                    ScheduleWidgetUpdater.refreshDue(context)
                } else {
                    WidgetAlarmGuardRunner.run(context.applicationContext, "alarm_guard_tick")
                }
            } catch (error: Exception) {
                ReminderLogger.warn("widget.guard.delivery.failure", mapOf("boundary" to boundary), error)
            } finally {
                pending.finish()
            }
        }
    }
}
