package com.x500x.cursimple.app.notice

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.app.MainActivity
import com.x500x.cursimple.core.data.AppLocale
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.nextReminderAfter
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.permission.MEMO_REMINDER_CHANNEL_ID
import com.x500x.cursimple.core.reminder.permission.canPostMemoReminders
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import com.x500x.cursimple.feature.widget.WidgetDeepLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal object MemoReminderScheduler {
    private const val NEXT = "next"
    private const val LAST_DELIVERED = "lastDelivered"
    private val lateWindow = TimeUnit.HOURS.toMillis(2)
    private val mutex = Mutex()
    private var registered: Pair<Long, Boolean>? = null

    // Calls may arrive from DataStore, the environment receiver or the alarm itself.
    suspend fun refresh(app: ClassScheduleApplication, reset: Boolean = false) =
        reconcile(app, reset = reset)

    suspend fun deliver(app: ClassScheduleApplication, triggerAt: Long) =
        reconcile(app, delivery = triggerAt)

    private suspend fun reconcile(app: ClassScheduleApplication, reset: Boolean = false, delivery: Long? = null) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    updateAlarms(app, reset, delivery)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    ReminderLogger.warn("memo_reminder.failure", emptyMap(), error)
                }
            }
        }
    }

    private fun MemoNote.isDueAt(triggerAt: Long, zone: ZoneId): Boolean =
        nextReminderAfter(Instant.ofEpochMilli(triggerAt - 1), zone)?.toEpochMilli() == triggerAt

    @SuppressLint("ScheduleExactAlarm", "MissingPermission")
    private suspend fun updateAlarms(app: ClassScheduleApplication, reset: Boolean, delivery: Long?) {
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val state = app.getSharedPreferences("memo_reminder_alarms", Context.MODE_PRIVATE)
        val notes = app.appContainer.memoRepository.notesFlow.first()
        val zone = resolveAppTimeZone(app.appContainer.userPreferencesRepository.preferencesFlow.first().appTimeZoneId)
        val now = System.currentTimeMillis()
        val previous = state.getLong(NEXT, 0)
        val lastDelivered = state.getLong(LAST_DELIVERED, 0)
        if (delivery != null && delivery in (now - lateWindow)..now && delivery != lastDelivered) {
            val due = notes.filter { it.isDueAt(delivery, zone) }
            if (due.isNotEmpty()) {
                state.edit().putLong(LAST_DELIVERED, delivery).apply()
                due.forEach { note ->
                    runCatching { post(app, note) }
                        .onFailure { ReminderLogger.warn("memo_reminder.post.failure", emptyMap(), it) }
                }
            }
        }

        val currentTime = Instant.ofEpochMilli(now)
        val next = notes.asSequence().mapNotNull { it.nextReminderAfter(currentTime, zone) }
            .minOrNull()?.toEpochMilli() ?: 0
        if (previous != 0L && (reset || previous != next)) {
            // A due broadcast can already be queued when the app starts. Let its receiver
            // validate it against the current rules, including after an inexact wakeup.
            val stillDue = !reset && previous != delivery && previous in (now - lateWindow)..now &&
                notes.any { it.isDueAt(previous, zone) }
            if (!stillDue) {
                alarmIntent(app, previous, noCreate = true)?.let { pending ->
                    alarms.cancel(pending)
                    pending.cancel()
                }
            }
            registered = null
        }
        if (next == 0L) {
            if (previous != 0L) state.edit().remove(NEXT).apply()
            return
        }

        val exact = canScheduleExactAlarms(app)
        if (registered == (next to exact)) return
        val pending = requireNotNull(alarmIntent(app, next))
        var exactRegistered = exact
        if (exact) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            } catch (_: SecurityException) {
                exactRegistered = false
            }
        }
        if (!exactRegistered) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        state.edit().putLong(NEXT, next).apply()
        registered = next to exactRegistered
    }

    private fun alarmIntent(context: Context, triggerAt: Long, noCreate: Boolean = false): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, MemoReminderReceiver::class.java)
                .setData(Uri.fromParts("memo-reminder", triggerAt.toString(), null)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT or
                (if (noCreate) PendingIntent.FLAG_NO_CREATE else 0),
        )

    @SuppressLint("MissingPermission")
    private fun post(app: ClassScheduleApplication, note: MemoNote) {
        if (!canPostMemoReminders(app)) return
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        val context = AppLocale.wrap(app)
        val label = context.getString(R.string.memo_reminder_channel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(MEMO_REMINDER_CHANNEL_ID, label, NotificationManager.IMPORTANCE_DEFAULT).apply {
                    enableVibration(false)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
                },
            )
        }
        val open = PendingIntent.getActivity(
            app,
            0,
            Intent(app, MainActivity::class.java)
                .setData(Uri.fromParts("memo-note", note.id, null))
                .putExtra(WidgetDeepLinks.EXTRA_OPEN_MEMO, note.id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(app, MEMO_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(note.title.ifBlank { context.getString(R.string.memo_reminder_untitled) })
            .setContentText(label)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify("memo:${note.id}", 0, notification)
    }
}

class MemoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val triggerAt = intent.data?.schemeSpecificPart?.toLongOrNull()?.takeIf { it > 0 } ?: return
        val app = context.applicationContext as? ClassScheduleApplication ?: return
        app.initializeAfterUnlock()
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MemoReminderScheduler.deliver(app, triggerAt)
            } finally {
                result.finish()
            }
        }
    }
}
