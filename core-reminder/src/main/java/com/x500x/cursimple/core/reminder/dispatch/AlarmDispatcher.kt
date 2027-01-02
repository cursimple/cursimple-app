package com.x500x.cursimple.core.reminder.dispatch

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.reminder.model.AlarmDispatchChannel
import com.x500x.cursimple.core.reminder.model.AlarmDispatchResult
import com.x500x.cursimple.core.reminder.model.AlarmDismissResult
import com.x500x.cursimple.core.reminder.model.ReminderMessage
import com.x500x.cursimple.core.reminder.model.ReminderPlan
import com.x500x.cursimple.core.reminder.model.ReminderAlarmBackend
import com.x500x.cursimple.core.reminder.model.AlarmAlertMode
import com.x500x.cursimple.core.reminder.model.SystemAlarmRecord
import com.x500x.cursimple.core.reminder.model.reminderNotificationTitleText
import com.x500x.cursimple.core.reminder.model.reminderPlanMessageText
import com.x500x.cursimple.core.reminder.model.reminderPlanTitleText
import com.x500x.cursimple.core.reminder.model.systemAlarmKey
import com.x500x.cursimple.core.reminder.model.systemAlarmLabel
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import com.x500x.cursimple.core.reminder.R
import java.time.Instant

interface AlarmDispatcher {
    suspend fun dispatch(plan: ReminderPlan): AlarmDispatchResult
}

interface AlarmDismisser {
    suspend fun dismiss(record: SystemAlarmRecord): AlarmDismissResult
}

fun interface AlarmRegistrationVerifier {
    fun isRegistered(record: SystemAlarmRecord): Boolean
}

fun interface ForegroundActivityStartGate {
    fun canStartActivity(): Boolean
}

/**
 * Background Activity launches require foreground visibility on supported platform versions.
 */
class ProcessImportanceActivityStartGate : ForegroundActivityStartGate {
    override fun canStartActivity(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return runCatching {
            val state = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(state)
            state.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }.getOrDefault(false)
    }
}

object SystemAlarmClockMessages {
    val DISPATCH_REQUIRES_FOREGROUND: ReminderMessage = ReminderMessage.SystemClockDispatchRequiresForeground
    val DISMISS_REQUIRES_FOREGROUND: ReminderMessage = ReminderMessage.SystemClockDismissRequiresForeground
}

object AppAlarmClockIntents {
    const val ACTION_TRIGGER = "com.x500x.cursimple.action.APP_ALARM_TRIGGER"
    const val ACTION_RING = "com.x500x.cursimple.action.ALARM_RING"
    const val RECEIVER_CLASS_NAME = "com.x500x.cursimple.app.reminder.AppAlarmReceiver"
    const val SERVICE_CLASS_NAME = "com.x500x.cursimple.app.reminder.AlarmRingingService"
    const val EXTRA_ALARM_KEY = "com.x500x.cursimple.extra.ALARM_KEY"
    const val EXTRA_RULE_ID = "com.x500x.cursimple.extra.RULE_ID"
    const val EXTRA_PLUGIN_ID = "com.x500x.cursimple.extra.PLUGIN_ID"
    const val EXTRA_PLAN_ID = "com.x500x.cursimple.extra.PLAN_ID"
    const val EXTRA_COURSE_ID = "com.x500x.cursimple.extra.COURSE_ID"
    const val EXTRA_TRIGGER_AT_MILLIS = "com.x500x.cursimple.extra.TRIGGER_AT_MILLIS"
    const val EXTRA_TITLE = "com.x500x.cursimple.extra.TITLE"
    const val EXTRA_MESSAGE = "com.x500x.cursimple.extra.MESSAGE"
    const val EXTRA_RINGTONE_URI = "com.x500x.cursimple.extra.RINGTONE_URI"
    const val EXTRA_ALERT_MODE = "com.x500x.cursimple.extra.ALERT_MODE"
    const val EXTRA_RING_DURATION_SECONDS = "com.x500x.cursimple.extra.RING_DURATION_SECONDS"
    const val EXTRA_REPEAT_INTERVAL_SECONDS = "com.x500x.cursimple.extra.REPEAT_INTERVAL_SECONDS"
    const val EXTRA_REPEAT_COUNT = "com.x500x.cursimple.extra.REPEAT_COUNT"
    const val EXTRA_ALLOW_ON_HOLIDAY = "com.x500x.cursimple.extra.ALLOW_ON_HOLIDAY"
}

class AppAlarmClockDispatcher(
    private val context: Context,
) : AlarmDispatcher {
    override suspend fun dispatch(plan: ReminderPlan): AlarmDispatchResult {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val decision = alarmScheduleDecision(canScheduleExact = canScheduleExactAlarms(appContext))
        val alarmKey = plan.systemAlarmKey()
        val requestCode = alarmKey.hashCode() and Int.MAX_VALUE
        val serviceIntent = appAlarmServiceIntent(appContext, plan, alarmKey)
        val operation = appAlarmServicePendingIntent(appContext, requestCode, serviceIntent)
        val showIntent = appAlarmShowIntent(appContext, alarmKey, requestCode)
        ReminderLogger.info(
            "reminder.app_alarm_clock.dispatch.start",
            mapOf(
                "ruleId" to plan.ruleId,
                "planId" to plan.planId,
                "requestCode" to requestCode,
                "triggerAtMillis" to plan.triggerAtMillis,
                "primaryChannel" to decision.primary.name,
                "backupChannel" to decision.backup,
            ),
        )
        return runCatching {
            when (decision.primary) {
                AlarmPrimaryChannel.AlarmClock -> alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(plan.triggerAtMillis, showIntent),
                    operation,
                )
                // Use windowed fallback when exact scheduling is rejected.
                AlarmPrimaryChannel.Window -> alarmManager.setWindow(
                    AlarmManager.RTC_WAKEUP,
                    plan.triggerAtMillis,
                    FALLBACK_WINDOW_MILLIS,
                    operation,
                )
            }
            if (decision.backup) {
                scheduleBackupChannel(appContext, alarmManager, plan, requestCode, serviceIntent)
            }
            ReminderLogger.info(
                "reminder.app_alarm_clock.dispatch.success",
                mapOf(
                    "ruleId" to plan.ruleId,
                    "planId" to plan.planId,
                    "requestCode" to requestCode,
                    "primaryChannel" to decision.primary.name,
                    "backupChannel" to decision.backup,
                ),
            )
            AlarmDispatchResult(
                channel = AlarmDispatchChannel.AppAlarmClock,
                succeeded = true,
                message = when (decision.primary) {
                    AlarmPrimaryChannel.AlarmClock -> context.getString(R.string.reminder_app_alarm_set)
                    AlarmPrimaryChannel.Window -> context.getString(R.string.reminder_app_alarm_set_windowed)
                },
            )
        }.getOrElse {
            val message = when (it) {
                is SecurityException -> context.getString(R.string.reminder_exact_alarm_denied)
                else -> it.message ?: context.getString(R.string.reminder_app_alarm_set_failed)
            }
            ReminderLogger.warn(
                "reminder.app_alarm_clock.dispatch.failure",
                mapOf("ruleId" to plan.ruleId, "planId" to plan.planId, "reason" to message),
                it,
            )
            AlarmDispatchResult(
                channel = AlarmDispatchChannel.AppAlarmClock,
                succeeded = false,
                message = message,
            )
        }
    }
}

class AppAlarmClockDismisser(
    private val context: Context,
) : AlarmDismisser {
    override suspend fun dismiss(record: SystemAlarmRecord): AlarmDismissResult {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val requestCode = record.requestCode ?: (record.alarmKey.hashCode() and Int.MAX_VALUE)
        val serviceIntent = appAlarmServiceIntent(appContext, record)
        val pendingIntent = appAlarmServicePendingIntent(appContext, requestCode, serviceIntent)
        val legacyReceiverIntent = legacyAppAlarmReceiverIntent(appContext, record, requestCode)
        ReminderLogger.info(
            "reminder.app_alarm_clock.dismiss.start",
            mapOf(
                "ruleId" to record.ruleId,
                "planId" to record.planId,
                "alarmKey" to record.alarmKey,
                "requestCode" to requestCode,
                "triggerAtMillis" to record.triggerAtMillis,
            ),
        )
        return runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            cancelBackupChannel(appContext, alarmManager, serviceIntent, requestCode)
            alarmManager.cancel(legacyReceiverIntent)
            legacyReceiverIntent.cancel()
            ReminderLogger.info(
                "reminder.app_alarm_clock.dismiss.success",
                mapOf("ruleId" to record.ruleId, "planId" to record.planId, "alarmKey" to record.alarmKey),
            )
            AlarmDismissResult(
                alarmKey = record.alarmKey,
                succeeded = true,
                message = context.getString(R.string.reminder_app_alarm_cancelled),
            )
        }.getOrElse {
            val message = it.message ?: context.getString(R.string.reminder_app_alarm_cancel_failed)
            ReminderLogger.warn(
                "reminder.app_alarm_clock.dismiss.failure",
                mapOf("ruleId" to record.ruleId, "planId" to record.planId, "alarmKey" to record.alarmKey),
                it,
            )
            AlarmDismissResult(
                alarmKey = record.alarmKey,
                succeeded = false,
                message = message,
            )
        }
    }
}

class AppAlarmClockRegistrationVerifier(
    private val context: Context,
) : AlarmRegistrationVerifier {
    override fun isRegistered(record: SystemAlarmRecord): Boolean {
        if (record.backend != ReminderAlarmBackend.AppAlarmClock) return true
        val appContext = context.applicationContext
        val requestCode = record.requestCode ?: (record.alarmKey.hashCode() and Int.MAX_VALUE)
        return appAlarmServicePendingIntentOrNull(
            context = appContext,
            requestCode = requestCode,
            intent = appAlarmServiceIntent(appContext, record),
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) != null
    }
}

class SystemAlarmClockDispatcher(
    private val context: Context,
    private val foregroundGate: ForegroundActivityStartGate = ProcessImportanceActivityStartGate(),
) : AlarmDispatcher {
    override suspend fun dispatch(plan: ReminderPlan): AlarmDispatchResult {
        if (!foregroundGate.canStartActivity()) {
            ReminderLogger.warn(
                "reminder.system_clock.dispatch.foreground_unavailable",
                mapOf(
                    "ruleId" to plan.ruleId,
                    "planId" to plan.planId,
                    "triggerAtMillis" to plan.triggerAtMillis,
                ),
            )
            return AlarmDispatchResult(
                channel = AlarmDispatchChannel.SystemClockApp,
                succeeded = false,
                message = "",
                localizedMessage = SystemAlarmClockMessages.DISPATCH_REQUIRES_FOREGROUND,
            )
        }
        val trigger = Instant.ofEpochMilli(plan.triggerAtMillis).atZone(BeijingTime.zone)
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(android.provider.AlarmClock.EXTRA_HOUR, trigger.hour)
            putExtra(android.provider.AlarmClock.EXTRA_MINUTES, trigger.minute)
            putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, plan.systemAlarmLabel())
            if (!plan.ringtoneUri.isNullOrBlank()) {
                putExtra(android.provider.AlarmClock.EXTRA_RINGTONE, plan.ringtoneUri)
            }
            putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
        }
        ReminderLogger.info(
            "reminder.system_clock.dispatch.start",
            mapOf("ruleId" to plan.ruleId, "planId" to plan.planId, "triggerAtMillis" to plan.triggerAtMillis),
        )
        return runCatching {
            context.startActivity(intent)
            ReminderLogger.info(
                "reminder.system_clock.dispatch.success",
                mapOf("ruleId" to plan.ruleId, "planId" to plan.planId),
            )
            AlarmDispatchResult(
                channel = AlarmDispatchChannel.SystemClockApp,
                succeeded = true,
                message = context.getString(R.string.reminder_system_clock_create_accepted),
            )
        }.getOrElse {
            val message = when (it) {
                is ActivityNotFoundException -> context.getString(R.string.reminder_system_clock_unavailable)
                is SecurityException -> context.getString(R.string.reminder_system_clock_create_denied)
                else -> it.message ?: context.getString(R.string.reminder_system_clock_create_failed)
            }
            ReminderLogger.warn(
                "reminder.system_clock.dispatch.failure",
                mapOf("ruleId" to plan.ruleId, "planId" to plan.planId, "reason" to message),
                it,
            )
            AlarmDispatchResult(
                channel = AlarmDispatchChannel.SystemClockApp,
                succeeded = false,
                message = message,
            )
        }
    }
}

private const val FALLBACK_WINDOW_MILLIS = 10 * 60 * 1000L

/** Independent idle-allowed backup alarm; the arrival ledger suppresses duplicate delivery. */
private fun scheduleBackupChannel(
    context: Context,
    alarmManager: AlarmManager,
    plan: ReminderPlan,
    primaryRequestCode: Int,
    serviceIntent: Intent,
) {
    val backupCode = backupRequestCode(primaryRequestCode)
    val operation = appAlarmServicePendingIntent(context, backupCode, serviceIntent)
    runCatching {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.triggerAtMillis, operation)
    }.onFailure { error ->
        ReminderLogger.warn(
            "reminder.app_alarm_clock.dispatch.backup_failure",
            mapOf("ruleId" to plan.ruleId, "planId" to plan.planId, "requestCode" to backupCode),
            error,
        )
    }
}

private fun cancelBackupChannel(
    context: Context,
    alarmManager: AlarmManager,
    serviceIntent: Intent,
    primaryRequestCode: Int,
) {
    val operation = appAlarmServicePendingIntentOrNull(
        context = context,
        requestCode = backupRequestCode(primaryRequestCode),
        intent = serviceIntent,
        flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    ) ?: return
    alarmManager.cancel(operation)
    operation.cancel()
}

private fun appAlarmServicePendingIntent(
    context: Context,
    requestCode: Int,
    intent: Intent,
): PendingIntent = appAlarmServicePendingIntentOrNull(
    context = context,
    requestCode = requestCode,
    intent = intent,
    flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
) ?: error("App alarm PendingIntent was not created")

private fun appAlarmServicePendingIntentOrNull(
    context: Context,
    requestCode: Int,
    intent: Intent,
    flags: Int,
): PendingIntent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        PendingIntent.getForegroundService(context.applicationContext, requestCode, intent, flags)
    } else {
        PendingIntent.getService(context.applicationContext, requestCode, intent, flags)
    }

private fun appAlarmServiceIntent(
    context: Context,
    plan: ReminderPlan,
    alarmKey: String,
): Intent = buildRingServiceIntent(
    context = context,
    alarmKey = alarmKey,
    ruleId = plan.ruleId,
    pluginId = plan.pluginId,
    planId = plan.planId,
    courseId = plan.courseId,
    triggerAtMillis = plan.triggerAtMillis,
    allowOnHoliday = plan.allowOnHoliday,
    title = context.reminderPlanTitleText(plan),
    message = context.reminderPlanMessageText(plan),
    ringtoneUri = plan.ringtoneUri,
    alertMode = plan.alertMode,
    ringDurationSeconds = plan.ringDurationSeconds,
    repeatIntervalSeconds = plan.repeatIntervalSeconds,
    repeatCount = plan.repeatCount,
)

private fun appAlarmServiceIntent(
    context: Context,
    record: SystemAlarmRecord,
): Intent = buildRingServiceIntent(
    context = context,
    alarmKey = record.alarmKey,
    ruleId = record.ruleId,
    pluginId = record.pluginId,
    planId = record.planId,
    courseId = record.courseId,
    triggerAtMillis = record.triggerAtMillis,
    allowOnHoliday = record.allowOnHoliday,
    title = record.titleContent?.let { context.reminderNotificationTitleText(it) } ?: record.displayTitle.orEmpty(),
    message = record.message,
    ringtoneUri = record.ringtoneUriOverride,
    alertMode = record.alertModeOverride,
    ringDurationSeconds = record.ringDurationSeconds,
    repeatIntervalSeconds = record.repeatIntervalSeconds,
    repeatCount = record.repeatCount,
)

private fun buildRingServiceIntent(
    context: Context,
    alarmKey: String,
    ruleId: String,
    pluginId: String,
    planId: String,
    courseId: String?,
    triggerAtMillis: Long,
    allowOnHoliday: Boolean,
    title: String,
    message: String,
    ringtoneUri: String?,
    alertMode: AlarmAlertMode?,
    ringDurationSeconds: Int?,
    repeatIntervalSeconds: Int?,
    repeatCount: Int?,
): Intent = Intent(AppAlarmClockIntents.ACTION_RING).apply {
    component = ComponentName(context.packageName, AppAlarmClockIntents.SERVICE_CLASS_NAME)
    putExtra(AppAlarmClockIntents.EXTRA_ALARM_KEY, alarmKey)
    putExtra(AppAlarmClockIntents.EXTRA_RULE_ID, ruleId)
    putExtra(AppAlarmClockIntents.EXTRA_PLUGIN_ID, pluginId)
    putExtra(AppAlarmClockIntents.EXTRA_PLAN_ID, planId)
    putExtra(AppAlarmClockIntents.EXTRA_COURSE_ID, courseId)
    putExtra(AppAlarmClockIntents.EXTRA_TRIGGER_AT_MILLIS, triggerAtMillis)
    putExtra(AppAlarmClockIntents.EXTRA_ALLOW_ON_HOLIDAY, allowOnHoliday)
    putExtra(AppAlarmClockIntents.EXTRA_TITLE, title)
    putExtra(AppAlarmClockIntents.EXTRA_MESSAGE, message)
    putExtra(AppAlarmClockIntents.EXTRA_RINGTONE_URI, ringtoneUri)
    alertMode?.let { putExtra(AppAlarmClockIntents.EXTRA_ALERT_MODE, it.name) }
    ringDurationSeconds?.let { putExtra(AppAlarmClockIntents.EXTRA_RING_DURATION_SECONDS, it) }
    repeatIntervalSeconds?.let { putExtra(AppAlarmClockIntents.EXTRA_REPEAT_INTERVAL_SECONDS, it) }
    repeatCount?.let { putExtra(AppAlarmClockIntents.EXTRA_REPEAT_COUNT, it) }
}

private fun legacyAppAlarmReceiverIntent(
    context: Context,
    record: SystemAlarmRecord,
    requestCode: Int,
): PendingIntent =
    PendingIntent.getBroadcast(
        context.applicationContext,
        requestCode,
        Intent(AppAlarmClockIntents.ACTION_TRIGGER).apply {
            component = ComponentName(context.packageName, AppAlarmClockIntents.RECEIVER_CLASS_NAME)
            putExtra(AppAlarmClockIntents.EXTRA_ALARM_KEY, record.alarmKey)
            putExtra(AppAlarmClockIntents.EXTRA_RULE_ID, record.ruleId)
            putExtra(AppAlarmClockIntents.EXTRA_PLUGIN_ID, record.pluginId)
            putExtra(AppAlarmClockIntents.EXTRA_PLAN_ID, record.planId)
            putExtra(AppAlarmClockIntents.EXTRA_COURSE_ID, record.courseId)
            putExtra(AppAlarmClockIntents.EXTRA_TRIGGER_AT_MILLIS, record.triggerAtMillis)
            putExtra(AppAlarmClockIntents.EXTRA_MESSAGE, record.message)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

private fun appAlarmShowIntent(
    context: Context,
    alarmKey: String,
    requestCode: Int,
): PendingIntent {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(Intent.ACTION_MAIN).apply {
            setPackage(context.packageName)
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
    launchIntent.putExtra(AppAlarmClockIntents.EXTRA_ALARM_KEY, alarmKey)
    return PendingIntent.getActivity(
        context.applicationContext,
        requestCode,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class SystemAlarmClockDismisser(
    private val context: Context,
    private val foregroundGate: ForegroundActivityStartGate = ProcessImportanceActivityStartGate(),
) : AlarmDismisser {
    override suspend fun dismiss(record: SystemAlarmRecord): AlarmDismissResult {
        if (!foregroundGate.canStartActivity()) {
            ReminderLogger.warn(
                "reminder.system_clock.dismiss.foreground_unavailable",
                mapOf(
                    "ruleId" to record.ruleId,
                    "planId" to record.planId,
                    "alarmKey" to record.alarmKey,
                ),
            )
            return AlarmDismissResult(
                alarmKey = record.alarmKey,
                succeeded = false,
                message = "",
                localizedMessage = SystemAlarmClockMessages.DISMISS_REQUIRES_FOREGROUND,
            )
        }
        val label = record.alarmLabel ?: record.message
        val intent = Intent(android.provider.AlarmClock.ACTION_DISMISS_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(android.provider.AlarmClock.EXTRA_ALARM_SEARCH_MODE, android.provider.AlarmClock.ALARM_SEARCH_MODE_LABEL)
            putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label)
        }
        ReminderLogger.info(
            "reminder.system_clock.dismiss.start",
            mapOf(
                "ruleId" to record.ruleId,
                "planId" to record.planId,
                "alarmKey" to record.alarmKey,
                "triggerAtMillis" to record.triggerAtMillis,
            ),
        )
        return runCatching {
            context.startActivity(intent)
            ReminderLogger.info(
                "reminder.system_clock.dismiss.success",
                mapOf("ruleId" to record.ruleId, "planId" to record.planId, "alarmKey" to record.alarmKey),
            )
            AlarmDismissResult(
                alarmKey = record.alarmKey,
                succeeded = true,
                message = context.getString(R.string.reminder_system_clock_delete_accepted),
            )
        }.getOrElse {
            val message = when (it) {
                is ActivityNotFoundException -> context.getString(R.string.reminder_system_clock_unavailable)
                is SecurityException -> context.getString(R.string.reminder_system_clock_delete_denied)
                else -> it.message ?: context.getString(R.string.reminder_system_clock_delete_failed)
            }
            ReminderLogger.warn(
                "reminder.system_clock.dismiss.failure",
                mapOf("ruleId" to record.ruleId, "planId" to record.planId, "alarmKey" to record.alarmKey, "reason" to message),
                it,
            )
            AlarmDismissResult(
                alarmKey = record.alarmKey,
                succeeded = false,
                message = message,
            )
        }
    }
}
