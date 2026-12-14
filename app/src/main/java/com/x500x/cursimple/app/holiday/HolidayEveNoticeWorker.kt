package com.x500x.cursimple.app.holiday

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.app.MainActivity
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.reminder.model.ReminderSyncReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class HolidayEveNoticeWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        checkTonight(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "holiday_eve_notice"
        private val NOTICE_TIME: LocalTime = LocalTime.of(20, 0)
        private val noticeLock = Mutex()

        /** Worker and foreground catch-up share per-date deduplication. */
        suspend fun checkTonight(context: Context) = noticeLock.withLock {
            val now = BeijingTime.nowDateTime()
            if (now.toLocalTime().isBefore(NOTICE_TIME)) return@withLock
            val app = context.applicationContext
            val tomorrow = now.toLocalDate().plusDays(1).toString()
            val state = app.getSharedPreferences("holiday_eve_messages", Context.MODE_PRIVATE)
            if (state.getString("last_date", null) == tomorrow) return@withLock
            val prefs = DataStoreUserPreferencesRepository(app).preferencesFlow.first()
            val records = com.x500x.cursimple.core.data.reminder.DataStoreReminderRepository(app).getSystemAlarmRecords()
            val notice = holidayEveNotice(
                today = now.toLocalDate(),
                holidayCalendar = prefs.holidayCalendar,
                temporaryScheduleOverrides = prefs.temporaryScheduleOverrides,
                skipRemindersOnHoliday = prefs.skipRemindersOnHoliday,
                mutedDates = prefs.reminderMutedDates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet(),
                reminderCountOn = { date -> records.count {
                    it.enabled && !it.allowOnHoliday && Instant.ofEpochMilli(it.triggerAtMillis).atZone(BeijingTime.zone).toLocalDate() == date
                } },
            )
            val posted = when (notice) {
                is HolidayEveNotice.AutoSkip -> {
                    val name = notice.holidayNameRes?.let(app::getString)
                        ?: notice.holidayName?.takeIf(String::isNotBlank) ?: app.getString(R.string.holiday_eve_generic_name)
                    HolidayAlarmNotifier.postTomorrow(app, name)
                }
                is HolidayEveNotice.SuggestMute -> app.postHolidayEveNotice(notice)
                HolidayEveNotice.None -> false
            }
            if (posted) state.edit().putString("last_date", tomorrow).apply()
        }

        fun schedule(context: Context) {
            val now = BeijingTime.nowDateTime()
            val target = if (now.toLocalTime().isBefore(NOTICE_TIME)) {
                LocalDateTime.of(now.toLocalDate(), NOTICE_TIME)
            } else {
                LocalDateTime.of(now.toLocalDate().plusDays(1), NOTICE_TIME)
            }
            val request = PeriodicWorkRequestBuilder<HolidayEveNoticeWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(Duration.between(now, target).toMillis().coerceAtLeast(0L), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}

private const val CHANNEL_ID = "holiday_eve_notice"
private const val NOTIFICATION_ID = 0x48454E
internal const val EXTRA_MUTE_DATE = "mute_date"

private fun Context.postHolidayEveNotice(notice: HolidayEveNotice.SuggestMute): Boolean {
    // Skip construction when notification permission is unavailable.
    if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    createHolidayEveChannel()
    val holidayName = notice.holidayNameRes?.let(::getString)
        ?: notice.holidayName?.takeIf { it.isNotBlank() }
        ?: getString(R.string.holiday_eve_generic_name)
    val muteIntent = PendingIntent.getBroadcast(
        this,
        notice.date.hashCode(),
        Intent(this, HolidayEveMuteReceiver::class.java).putExtra(EXTRA_MUTE_DATE, notice.date.toString()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val openIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.holiday_eve_notice_title, holidayName))
        .setContentText(
            resources.getQuantityString(
                R.plurals.holiday_eve_notice_body,
                notice.reminderCount,
                notice.reminderCount,
            ),
        )
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(openIntent)
        .addAction(0, getString(R.string.holiday_eve_notice_action_mute), muteIntent)
        .build()
    return runCatching {
        NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
    }.isSuccess
}

private fun Context.createHolidayEveChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.holiday_eve_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}

class HolidayEveMuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val date = intent.getStringExtra(EXTRA_MUTE_DATE) ?: return
        val appContext = context.applicationContext
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        val pending = goAsync()
        // Use asynchronous IO for muting and rescheduling; blocking onReceive risks ANR.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                DataStoreUserPreferencesRepository(appContext)
                    .setReminderMuted(date, muted = true)
                (appContext as? ClassScheduleApplication)
                    ?.appContainer
                    ?.runSharedAlarmIntegrityCheck(ReminderSyncReason.WidgetRefresh, includeTomorrow = false)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
