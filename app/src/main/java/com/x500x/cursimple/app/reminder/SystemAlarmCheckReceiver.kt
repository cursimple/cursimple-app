package com.x500x.cursimple.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.app.notice.MemoReminderScheduler
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.endLocalTime
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.model.ReminderSyncReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

class SystemAlarmCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runAlarmMaintenance(
            context = context,
            intent = intent,
            eventName = "reminder.system_clock.check",
        ) { app, action ->
            when (action) {
                ACTION_DAILY_NEXT_DAY_CHECK -> app.appContainer.runSystemAlarmCheck(ReminderSyncReason.DailyNextDay)
                ACTION_AFTER_CLASS_CHECK -> app.appContainer.runSystemAlarmCheck(ReminderSyncReason.AfterClassToday)
                else -> ReminderLogger.warn(
                    "reminder.system_clock.check.unknown_action",
                    mapOf("action" to action.orEmpty()),
                )
            }
        }
    }

    companion object {
        const val ACTION_DAILY_NEXT_DAY_CHECK = "com.x500x.cursimple.action.DAILY_NEXT_DAY_SYSTEM_ALARM_CHECK"
        const val ACTION_AFTER_CLASS_CHECK = "com.x500x.cursimple.action.AFTER_CLASS_SYSTEM_ALARM_CHECK"
    }
}

class SystemAlarmEnvironmentReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
    }

    override fun onReceive(context: Context, intent: Intent) {
        runAlarmMaintenance(
            context = context,
            intent = intent,
            eventName = "reminder.system_clock.environment",
        ) { app, action ->
            when (action) {
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_LOCKED_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_LOCALE_CHANGED,
                ACTION_QUICKBOOT_POWERON,
                ACTION_HTC_QUICKBOOT_POWERON,
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                    MemoReminderScheduler.refresh(
                        app,
                        reset = action != Intent.ACTION_LOCALE_CHANGED &&
                            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
                    )
                    app.appContainer.refreshScheduleOutputs(recreateAppManagedAlarms = true)
                    // Restore watchdog alarms after reboot and adjust them after exact-alarm permission changes.
                    if (intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
                        ReminderWatchdogAlarm.cancel(app)
                    }
                    ReminderGuardJobService.applyPreference(app)
                    ReminderGuardForegroundService.startIfEnabled(app)
                }
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED -> {
                    MemoReminderScheduler.refresh(app, reset = action != Intent.ACTION_DATE_CHANGED)
                    app.appContainer.refreshScheduleOutputs()
                }
                else -> ReminderLogger.warn(
                    "reminder.system_clock.environment.unknown_action",
                    mapOf("action" to action.orEmpty()),
                )
            }
        }
    }
}

private fun BroadcastReceiver.runAlarmMaintenance(
    context: Context,
    intent: Intent,
    eventName: String,
    block: suspend (ClassScheduleApplication, String?) -> Unit,
) {
    if (context.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked == false) return
    (context.applicationContext as? ClassScheduleApplication)?.initializeAfterUnlock()
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            val app = context.applicationContext as? ClassScheduleApplication
            if (app == null) {
                ReminderLogger.warn("$eventName.no_application", emptyMap())
                return@launch
            }
            block(app, intent.action)
        } catch (error: Throwable) {
            ReminderLogger.warn(
                "$eventName.failure",
                mapOf("action" to intent.action.orEmpty()),
                error,
            )
        } finally {
            pendingResult.finish()
        }
    }
}

object SystemAlarmCheckScheduler {
    fun scheduleDailyNextDayCheck(
        context: Context,
        timingProfile: TermTimingProfile,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val zone = BeijingTime.zone
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
        var target = LocalDateTime.of(now.toLocalDate(), DAILY_CHECK_TIME)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        scheduleExact(
            context = context,
            action = SystemAlarmCheckReceiver.ACTION_DAILY_NEXT_DAY_CHECK,
            requestCode = REQUEST_DAILY_NEXT_DAY_CHECK,
            triggerAtMillis = target.atZone(zone).toInstant().toEpochMilli(),
            eventName = "reminder.system_clock.check.schedule_daily",
        )
    }

    fun scheduleNextAfterClassCheck(
        context: Context,
        timingProfile: TermTimingProfile,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val zone = BeijingTime.zone
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val slotEndTimes = timingProfile.slotTimes
            .mapNotNull { runCatching { it.endLocalTime() }.getOrNull() }
            .distinct()
            .sorted()
        if (slotEndTimes.isEmpty()) return
        val target = (0..1).asSequence()
            .flatMap { dayOffset ->
                slotEndTimes.asSequence().map { endTime ->
                    LocalDateTime.of(now.toLocalDate().plusDays(dayOffset.toLong()), endTime)
                }
            }
            .firstOrNull { it.atZone(zone).toInstant().toEpochMilli() > nowMillis + MIN_FUTURE_DELAY_MILLIS }
            ?: return
        scheduleExact(
            context = context,
            action = SystemAlarmCheckReceiver.ACTION_AFTER_CLASS_CHECK,
            requestCode = REQUEST_AFTER_CLASS_CHECK,
            triggerAtMillis = target.atZone(zone).toInstant().toEpochMilli(),
            eventName = "reminder.system_clock.check.schedule_after_class",
        )
    }

    private fun scheduleExact(
        context: Context,
        action: String,
        requestCode: Int,
        triggerAtMillis: Long,
        eventName: String,
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!alarmManager.canScheduleExactAlarmCompat()) {
            ReminderLogger.warn(
                "$eventName.permission_missing",
                mapOf("sdk" to Build.VERSION.SDK_INT, "triggerAtMillis" to triggerAtMillis),
            )
            return
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCode,
            Intent(appContext, SystemAlarmCheckReceiver::class.java).apply {
                this.action = action
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
            ReminderLogger.info(eventName, mapOf("triggerAtMillis" to triggerAtMillis))
        }.onFailure { error ->
            ReminderLogger.warn(eventName + ".failure", mapOf("triggerAtMillis" to triggerAtMillis), error)
        }
    }

    private fun AlarmManager.canScheduleExactAlarmCompat(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || runCatching {
            canScheduleExactAlarms()
        }.getOrDefault(false)

    private val DAILY_CHECK_TIME: LocalTime = LocalTime.of(22, 0)
    private const val REQUEST_DAILY_NEXT_DAY_CHECK = 74_220
    private const val REQUEST_AFTER_CLASS_CHECK = 74_221
    private const val MIN_FUTURE_DELAY_MILLIS = 5_000L
}
