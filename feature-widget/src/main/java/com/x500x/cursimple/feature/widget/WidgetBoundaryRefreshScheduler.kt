package com.x500x.cursimple.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms

internal object WidgetBoundaryRefreshScheduler {
    const val ACTION_BOUNDARY = "com.x500x.cursimple.feature.widget.action.REFRESH_DUE"
    private const val REQUEST_CODE = 6420
    private const val PREFS = "widget_refresh_deadlines"
    @Volatile private var nextCheckAt = 0L
    private var scheduledAt: Long? = null
    private var exact = false
    private var initialized = false

    private fun deadlines(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mayBeDue(now: Long) = now >= nextCheckAt

    @Synchronized
    fun record(context: Context, type: String, ids: IntArray, at: Long?) {
        val prefs = deadlines(context)
        val edit = prefs.edit()
        for (id in ids) {
            val key = "$type:$id"
            if (at == null) edit.remove(key) else edit.putLong(key, at)
        }
        edit.apply()
        schedule(context)
    }

    @Synchronized
    fun remove(context: Context, ids: IntArray) {
        val prefs = deadlines(context)
        val edit = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.substringAfter(':').toIntOrNull()?.let { it in ids } == true) edit.remove(key)
        }
        edit.apply()
        schedule(context)
    }

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("widget_guard", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("legacy_boundaries_removed", false)) {
            val legacy = Intent(app, WidgetAlarmGuardReceiver::class.java)
                .setAction(WidgetAlarmGuardScheduler.ACTION_GUARD_TICK).setPackage(app.packageName)
            for (index in 0 until 6) {
                val operation = PendingIntent.getBroadcast(app, REQUEST_CODE + index, legacy,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: continue
                app.getSystemService(AlarmManager::class.java)?.cancel(operation)
                operation.cancel()
            }
            prefs.edit().putBoolean("legacy_boundaries_removed", true).apply()
        }
        schedule(context)
        initialized = true
    }

    @Synchronized
    fun due(context: Context, now: Long): Map<String, IntArray> {
        val prefs = deadlines(context)
        val overdue = prefs.all.filterValues { it is Long && it <= now }
        if (overdue.isEmpty()) return emptyMap()
        val manager = AppWidgetManager.getInstance(context)
        val edit = prefs.edit()
        val groups = mutableMapOf<String, MutableList<Int>>()
        val entries = WidgetCatalog.entries(context).associateBy { it.id }
        for (key in overdue.keys) {
            val type = key.substringBefore(':')
            val id = key.substringAfter(':').toIntOrNull()
            val entry = entries[type]
            val provider = id?.let { manager.getAppWidgetInfo(it)?.provider }
            if (id == null || entry == null || provider == null ||
                provider != entry.provider && provider !in entry.vendorProviders) {
                edit.remove(key)
            } else {
                groups.getOrPut(type) { mutableListOf() }.add(id)
                edit.putLong(key, now + 60_000L)
            }
        }
        edit.apply()
        if (groups.isEmpty()) schedule(context)
        return groups.mapValues { it.value.toIntArray() }
    }

    @Synchronized
    fun ensureScheduled(context: Context) = schedule(context)

    private fun schedule(context: Context) {
        val app = context.applicationContext
        val at = deadlines(app).all.values.filterIsInstance<Long>().minOrNull()
        nextCheckAt = at ?: Long.MAX_VALUE
        val useExact = at != null && canScheduleExactAlarms(app)
        if (scheduledAt == at && exact == useExact && at != null) return
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(app, WidgetAlarmGuardReceiver::class.java).setAction(ACTION_BOUNDARY).setPackage(app.packageName)
        val flags = if (at == null) PendingIntent.FLAG_NO_CREATE else PendingIntent.FLAG_UPDATE_CURRENT
        val operation = PendingIntent.getBroadcast(app, REQUEST_CODE, intent, flags or PendingIntent.FLAG_IMMUTABLE)
        scheduledAt = null
        if (operation == null) return
        runCatching {
            if (at == null) {
                manager.cancel(operation)
                operation.cancel()
                return
            }
            exact = useExact
            if (useExact) {
                try {
                    manager.setExact(AlarmManager.RTC, at, operation)
                } catch (_: SecurityException) {
                    exact = false
                    manager.set(AlarmManager.RTC, at, operation)
                }
            } else {
                manager.set(AlarmManager.RTC, at, operation)
            }
            scheduledAt = at
        }.onFailure { error ->
            ReminderLogger.warn("widget.boundary_refresh.schedule.failure", mapOf("triggerAtMillis" to at), error)
        }
    }
}
