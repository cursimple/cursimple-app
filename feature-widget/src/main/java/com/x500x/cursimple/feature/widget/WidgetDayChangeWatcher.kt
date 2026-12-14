package com.x500x.cursimple.feature.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object WidgetDayChangeWatcher {

    @Volatile
    private var registered = false

    fun register(context: Context) {
        if (registered) return
        registered = true
        val app = context.applicationContext
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            if (!canScheduleExactAlarms(app)) addAction(Intent.ACTION_TIME_TICK)
        }
        runCatching {
            ContextCompat.registerReceiver(app, Receiver(), filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }.onFailure { error ->
            registered = false
            ReminderLogger.warn("widget.day_change_watcher.register_failure", emptyMap(), error)
        }
    }

    private class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!WidgetBoundaryRefreshScheduler.mayBeDue(System.currentTimeMillis())) return
            val app = context.applicationContext
            if (intent.action == Intent.ACTION_TIME_TICK && app.getSystemService(PowerManager::class.java)?.isInteractive != true) return
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                try {
                    ScheduleWidgetUpdater.refreshDue(app)
                } catch (error: Throwable) {
                    ReminderLogger.warn(
                        "widget.day_change_watcher.refresh_failure",
                        mapOf("action" to intent.action.orEmpty()),
                        error,
                    )
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
