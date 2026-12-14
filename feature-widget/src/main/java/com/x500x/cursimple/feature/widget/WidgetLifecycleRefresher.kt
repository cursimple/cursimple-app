package com.x500x.cursimple.feature.widget

import android.content.Context
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal object WidgetLifecycleRefresher {
    fun onWidgetUpdated(context: Context, reason: String) {
        refresh(
            context = context,
            reason = reason,
            refreshWidgets = false,
        )
    }

    fun onWidgetSetChanged(context: Context, reason: String) {
        refresh(
            context = context,
            reason = reason,
            refreshWidgets = true,
        )
    }

    private fun refresh(
        context: Context,
        reason: String,
        refreshWidgets: Boolean,
    ) {
        val appContext = context.applicationContext
        // Run scheduling and storage off broadcast main threads, including frequent resize callbacks.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            runCatching {
                WidgetCatalog.notifyInstalledChanged(appContext)
            }.onFailure { error ->
                ReminderLogger.warn(
                    "widget.lifecycle.installed_changed.failure",
                    mapOf("reason" to reason),
                    error,
                )
            }
            if (refreshWidgets) {
                runCatching {
                    ScheduleWidgetWorkScheduler.schedule(appContext)
                    ScheduleWidgetUpdater.refreshDue(appContext)
                }.onFailure { error ->
                    ReminderLogger.warn(
                        "widget.lifecycle.refresh_due.failure",
                        mapOf("reason" to reason),
                        error,
                    )
                }
            }
        }
    }
}
