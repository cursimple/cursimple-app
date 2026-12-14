package com.x500x.cursimple.app.notice

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Schedule one wake-up for the next class notice, then continue the chain. */
object ClassNoticeScheduler {

    internal const val ACTION_NOTICE = "com.x500x.cursimple.action.CLASS_NOTICE"
    internal const val ACTION_ENDED = "com.x500x.cursimple.action.CLASS_NOTICE_ENDED"
    private const val REQUEST_CODE_ENDED = 0x0C22
    internal const val ACTION_STARTED = "com.x500x.cursimple.action.CLASS_NOTICE_STARTED"
    internal const val ACTION_DISMISS = "com.x500x.cursimple.action.CLASS_NOTICE_DISMISS"
    internal const val ACTION_SNOOZE = "com.x500x.cursimple.action.CLASS_NOTICE_SNOOZE"
    internal const val ACTION_SKIP = "com.x500x.cursimple.action.CLASS_NOTICE_SKIP"
    internal const val ACTION_EVENING_BRIEFING = "com.x500x.cursimple.action.CLASS_NOTICE_EVENING_BRIEFING"
    internal const val ACTION_TRANSIT = "com.x500x.cursimple.action.CLASS_NOTICE_TRANSIT"
    internal const val ACTION_EXAM = "com.x500x.cursimple.action.CLASS_NOTICE_EXAM"

    const val NOTIFICATION_ID_EVENING_BRIEFING = 0x0E01
    const val NOTIFICATION_ID_TRANSIT = 0x0E02
    const val NOTIFICATION_ID_EXAM = 0x0E03

    private const val REQUEST_CODE = 0x0C1B
    private const val REQUEST_CODE_STARTED = 0x0C1C
    private const val REQUEST_CODE_DISMISS = 0x0C1D
    private const val REQUEST_CODE_SNOOZE = 0x0C1E
    private const val REQUEST_CODE_SNOOZE_FIRE = 0x0C23
    private const val REQUEST_CODE_SKIP = 0x0C1F
    private const val REQUEST_CODE_EVENING_BRIEFING = 0x0E11
    private const val REQUEST_CODE_TRANSIT = 0x0E12
    private const val REQUEST_CODE_EXAM = 0x0E13
    private const val REQUEST_CODE_EVENT = 0x0E14

    private const val EXTRA_TITLE = "title"
    private const val EXTRA_LOCATION = "location"
    private const val EXTRA_TIME_RANGE = "timeRange"
    private const val EXTRA_SLOT_LABEL = "slotLabel"
    private const val EXTRA_MINUTES = "minutes"
    internal const val EXTRA_TRIGGER_AT = "triggerAt"
    private const val EXTRA_START_AT = "startAt"
    private const val EXTRA_END_AT = "endAt"
    internal const val EXTRA_TRANSIT_TITLE = "transitTitle"
    internal const val EXTRA_TRANSIT_LOCATION = "transitLocation"
    internal const val EXTRA_EXAM_TITLE = "examTitle"
    internal const val EXTRA_EXAM_LOCATION = "examLocation"
    internal const val EXTRA_EXAM_SEAT = "examSeat"
    internal const val EXTRA_EXAM_MINUTES = "examMinutes"
    internal const val EXTRA_NOTIFICATION_ID = "notificationId"
    internal const val EXTRA_SNOOZE_FIRE = "snoozeFire"
    private const val SNOOZE_MINUTES = 10L

    /** Persistent class-notice delivery state. */
    private const val STATE_PREFS = "class_notice_schedule"

    /** Last delivered notice identity for foreground catch-up deduplication. */
    private const val KEY_LAST_POSTED = "last_posted"
    private const val KEY_LAST_TRIGGER = "last_trigger"
    private const val KEY_LAST_RECEIVED = "last_received"
    @Volatile private var registeredTrigger: Long? = null

    internal fun recordWakeup(context: Context, triggerAt: Long) {
        if (triggerAt <= 0) return
        if (registeredTrigger == triggerAt) registeredTrigger = null
        val receivedAt = System.currentTimeMillis()
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_TRIGGER, triggerAt)
            .putLong(KEY_LAST_RECEIVED, receivedAt)
            .apply()
        ReminderLogger.info("class_notice.alarm.received", mapOf("delayMillis" to receivedAt - triggerAt))
    }

    internal fun lastWakeup(context: Context): Pair<Long, Long>? {
        val state = context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).all
        val trigger = state[KEY_LAST_TRIGGER] as? Long ?: return null
        val received = state[KEY_LAST_RECEIVED] as? Long ?: return null
        return trigger to received
    }

    /** Stable course and start-time identity for duplicate suppression. */
    fun recordLastPosted(context: Context, key: String) {
        context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_POSTED, key).apply()
    }

    fun postedKey(courseTitle: String, startAtMillis: Long): String = "$courseTitle|$startAtMillis"

    fun lastPostedKey(context: Context): String? =
        context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_POSTED, null)

    /** Cancel when disabled or empty; otherwise reschedule from current data. */
    internal fun reschedule(context: Context, triggerAt: Long?) {
        val app = context.applicationContext
        if (triggerAt == null) return cancel(app)
        if (registeredTrigger == triggerAt && triggerAt - System.currentTimeMillis() in 1L..10_000L) return
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_NOTICE
            setPackage(app.packageName)
            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            putExtra(EXTRA_TRIGGER_AT, triggerAt)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        registeredTrigger = triggerAt.takeIf { setAlarm(app, triggerAt, pendingIntent) }
    }

    /** Keep transition alarms independent of the next class's reminder registration. */
    fun scheduleTransitions(context: Context, content: ClassNoticeNotifier.Content) {
        val app = context.applicationContext
        listOf(ACTION_STARTED to (REQUEST_CODE_STARTED to content.startAtMillis),
            ACTION_ENDED to (REQUEST_CODE_ENDED to content.endAtMillis)).forEach { (action, slot) ->
            if (slot.second > System.currentTimeMillis()) {
                val intent = Intent(app, ClassNoticeReceiver::class.java).setAction(action).setPackage(app.packageName)
                    .putExtra(EXTRA_TITLE, content.courseTitle).putExtra(EXTRA_LOCATION, content.location)
                    .putExtra(EXTRA_TIME_RANGE, content.timeRange).putExtra(EXTRA_SLOT_LABEL, content.slotLabel)
                    .putExtra(EXTRA_START_AT, content.startAtMillis).putExtra(EXTRA_END_AT, content.endAtMillis)
                    .putExtra(EXTRA_MINUTES, 0)
                val pending = PendingIntent.getBroadcast(app, slot.first, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                setAlarm(app, slot.second, pending)
            }
        }
    }

    fun dismissIntent(context: Context, notificationId: Int): PendingIntent {
        val app = context.applicationContext
        return PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_DISMISS xor notificationId,
            Intent(app, ClassNoticeReceiver::class.java).apply {
                action = ACTION_DISMISS
                setPackage(app.packageName)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun snoozeIntent(context: Context, content: ClassNoticeNotifier.Content): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext,
        REQUEST_CODE_SNOOZE,
        Intent(context.applicationContext, ClassNoticeReceiver::class.java).apply {
            action = ACTION_SNOOZE
            setPackage(context.packageName)
            putContentExtras(content)
            putExtra(EXTRA_SNOOZE_FIRE, false)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun skipIntent(context: Context, notificationId: Int): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext,
        REQUEST_CODE_SKIP xor notificationId,
        Intent(context.applicationContext, ClassNoticeReceiver::class.java).apply {
            action = ACTION_SKIP
            setPackage(context.packageName)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun canSnooze(startAtMillis: Long, now: Long = System.currentTimeMillis()): Boolean =
        startAtMillis > now + SNOOZE_MINUTES * 60_000L

    internal fun scheduleSnoozeForReceiver(context: Context, content: ClassNoticeNotifier.Content): Boolean {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        if (!canSnooze(content.startAtMillis, now)) return false
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_SNOOZE
            setPackage(app.packageName)
            putContentExtras(content)
            putExtra(EXTRA_SNOOZE_FIRE, true)
        }
        val pending = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_SNOOZE_FIRE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return setAlarm(app, now + SNOOZE_MINUTES * 60_000L, pending)
    }

    private fun Intent.putContentExtras(content: ClassNoticeNotifier.Content) {
        putExtra(EXTRA_TITLE, content.courseTitle)
        putExtra(EXTRA_LOCATION, content.location)
        putExtra(EXTRA_TIME_RANGE, content.timeRange)
        putExtra(EXTRA_SLOT_LABEL, content.slotLabel)
        putExtra(EXTRA_MINUTES, content.minutesUntilStart)
        putExtra(EXTRA_START_AT, content.startAtMillis)
        putExtra(EXTRA_END_AT, content.endAtMillis)
    }

    internal fun setAlarm(app: Context, triggerAt: Long, pendingIntent: PendingIntent): Boolean {
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return false
        return runCatching {
            if (canScheduleExactAlarms(app)) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    return@runCatching
                } catch (error: SecurityException) {
                    ReminderLogger.warn("class_notice.schedule.exact_denied", emptyMap(), error)
                }
            }
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }.onFailure { error ->
            ReminderLogger.warn("class_notice.schedule.failure", emptyMap(), error)
        }.isSuccess
    }

    fun cancel(context: Context) {
        registeredTrigger = null
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_NOTICE
            setPackage(app.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        runCatching {
            app.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun eventIntent(context: Context, eventId: String, occurrenceDate: String? = null, noCreate: Boolean = false): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext,
        REQUEST_CODE_EVENT xor eventId.hashCode(),
        Intent(context.applicationContext, ScheduleEventReminderReceiver::class.java).apply {
            action = ScheduleEventReminderScheduler.ACTION_EVENT_REMINDER
            setPackage(context.packageName)
            putExtra(ScheduleEventReminderScheduler.EXTRA_EVENT_ID, eventId)
            occurrenceDate?.let { putExtra(ScheduleEventReminderScheduler.EXTRA_OCCURRENCE_DATE, it) }
        },
        PendingIntent.FLAG_IMMUTABLE or if (noCreate) PendingIntent.FLAG_NO_CREATE else PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun scheduleEveningBriefing(context: Context, triggerAtMillis: Long) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_EVENING_BRIEFING
            setPackage(app.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_EVENING_BRIEFING,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (triggerAtMillis <= System.currentTimeMillis()) return
        setAlarm(app, triggerAtMillis, pendingIntent)
    }

    fun cancelEveningBriefing(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_EVENING_BRIEFING
            setPackage(app.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_EVENING_BRIEFING,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        runCatching {
            app.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun scheduleTransitReminder(context: Context, triggerAtMillis: Long, nextTitle: String, nextLocation: String) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_TRANSIT
            setPackage(app.packageName)
            putExtra(EXTRA_TRANSIT_TITLE, nextTitle)
            putExtra(EXTRA_TRANSIT_LOCATION, nextLocation)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_TRANSIT,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (triggerAtMillis <= System.currentTimeMillis()) return
        setAlarm(app, triggerAtMillis, pendingIntent)
    }

    fun cancelTransitReminder(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_TRANSIT
            setPackage(app.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_TRANSIT,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        runCatching {
            app.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun scheduleExamAlert(
        context: Context,
        triggerAtMillis: Long,
        examTitle: String,
        location: String,
        seat: String,
        minutesUntil: Int,
    ) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_EXAM
            setPackage(app.packageName)
            putExtra(EXTRA_EXAM_TITLE, examTitle)
            putExtra(EXTRA_EXAM_LOCATION, location)
            putExtra(EXTRA_EXAM_SEAT, seat)
            putExtra(EXTRA_EXAM_MINUTES, minutesUntil)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_EXAM,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (triggerAtMillis <= System.currentTimeMillis()) return
        setAlarm(app, triggerAtMillis, pendingIntent)
    }

    fun cancelExamAlert(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, ClassNoticeReceiver::class.java).apply {
            action = ACTION_EXAM
            setPackage(app.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE_EXAM,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        runCatching {
            app.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun cancelAll(context: Context) {
        cancel(context)
        cancelEveningBriefing(context)
        cancelTransitReminder(context)
        cancelExamAlert(context)
        val app = context.applicationContext
        listOf(ACTION_STARTED to REQUEST_CODE_STARTED, ACTION_ENDED to REQUEST_CODE_ENDED,
            ACTION_SNOOZE to REQUEST_CODE_SNOOZE, ACTION_SNOOZE to REQUEST_CODE_SNOOZE_FIRE).forEach { (action, request) ->
            val pending = PendingIntent.getBroadcast(app, request, Intent(app, ClassNoticeReceiver::class.java).setAction(action).setPackage(app.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)
            if (pending != null) { app.getSystemService(AlarmManager::class.java)?.cancel(pending); pending.cancel() }
        }
        ClassNoticeNotifier.cancel(app)
    }

    internal fun contentFrom(intent: Intent): ClassNoticeNotifier.Content? {
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return null
        return ClassNoticeNotifier.Content(
            courseTitle = title,
            location = intent.getStringExtra(EXTRA_LOCATION).orEmpty(),
            timeRange = intent.getStringExtra(EXTRA_TIME_RANGE).orEmpty(),
            slotLabel = intent.getStringExtra(EXTRA_SLOT_LABEL).orEmpty(),
            minutesUntilStart = intent.getIntExtra(EXTRA_MINUTES, 0),
            startAtMillis = intent.getLongExtra(EXTRA_START_AT, 0L),
            endAtMillis = intent.getLongExtra(EXTRA_END_AT, 0L),
            inProgress = intent.action == ACTION_STARTED,
        )
    }
}

internal fun UpcomingClass.timeRangeText(): String {
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "${two(startAt.hour)}:${two(startAt.minute)}-${two(endAt.hour)}:${two(endAt.minute)}"
}

class ClassNoticeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ClassNoticeScheduler.ACTION_NOTICE) {
            ClassNoticeScheduler.recordWakeup(context, intent.getLongExtra(ClassNoticeScheduler.EXTRA_TRIGGER_AT, 0L))
        }
        if (intent.action == ClassNoticeScheduler.ACTION_DISMISS) {
            val id = intent.getIntExtra(ClassNoticeScheduler.EXTRA_NOTIFICATION_ID, 0)
            if (id != 0) ClassNoticeNotifier.cancel(context, id) else ClassNoticeNotifier.cancel(context)
            return
        }
        val kind = when (intent.action) {
            ClassNoticeScheduler.ACTION_EVENING_BRIEFING -> ScheduledClassNoticeKind.EveningBriefing
            ClassNoticeScheduler.ACTION_TRANSIT -> ScheduledClassNoticeKind.Transit
            ClassNoticeScheduler.ACTION_EXAM -> ScheduledClassNoticeKind.Exam
            else -> null
        }
        if (kind != null) {
            val app = context.applicationContext
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                try {
                    if (kind == ScheduledClassNoticeKind.EveningBriefing) {
                        ClassNoticeGateway.deliverEveningBriefing(app)
                    } else if (shouldDeliverScheduledClassNotice(
                            ClassNoticeGateway.preferences(app), kind, ClassNoticeNotifier.canPostNotifications(app),
                        )) {
                        if (kind == ScheduledClassNoticeKind.Transit) {
                            val title = intent.getStringExtra(ClassNoticeScheduler.EXTRA_TRANSIT_TITLE).orEmpty()
                            val location = intent.getStringExtra(ClassNoticeScheduler.EXTRA_TRANSIT_LOCATION).orEmpty()
                            if (title.isNotBlank()) ClassNoticeNotifier.notifyTransitReminder(app, title, location)
                        } else {
                            val title = intent.getStringExtra(ClassNoticeScheduler.EXTRA_EXAM_TITLE).orEmpty()
                            val location = intent.getStringExtra(ClassNoticeScheduler.EXTRA_EXAM_LOCATION).orEmpty()
                            val seat = intent.getStringExtra(ClassNoticeScheduler.EXTRA_EXAM_SEAT).orEmpty()
                            val minutes = intent.getIntExtra(ClassNoticeScheduler.EXTRA_EXAM_MINUTES, 45)
                            if (title.isNotBlank()) ClassNoticeNotifier.notifyExamAlert(app, title, location, seat, minutes)
                        }
                    }
                } catch (error: Throwable) {
                    ReminderLogger.warn("class_notice.deliver.failure", mapOf("kind" to kind), error)
                } finally {
                    // Re-read all settings under the scheduling lock; preserve other enabled notices.
                    try {
                        ClassNoticeGateway.reschedule(app)
                    } catch (error: Throwable) {
                        ReminderLogger.warn("class_notice.reschedule.failure", mapOf("kind" to kind), error)
                    } finally {
                        pending.finish()
                    }
                }
            }
            return
        }
        if (intent.action == ClassNoticeScheduler.ACTION_SKIP) {
            val id = intent.getIntExtra(ClassNoticeScheduler.EXTRA_NOTIFICATION_ID, 0)
            if (id != 0) ClassNoticeNotifier.cancel(context, id) else ClassNoticeNotifier.cancel(context)
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                runCatching { ClassNoticeGateway.reschedule(context.applicationContext) }
            }
            return
        }
        if (intent.action == ClassNoticeScheduler.ACTION_SNOOZE &&
            !intent.getBooleanExtra(ClassNoticeScheduler.EXTRA_SNOOZE_FIRE, false)
        ) {
            val content = ClassNoticeScheduler.contentFrom(intent) ?: return
            if (ClassNoticeScheduler.scheduleSnoozeForReceiver(context, content)) {
                ClassNoticeNotifier.cancelIfCurrent(context, content)
            }
            return
        }
        val scheduled = ClassNoticeScheduler.contentFrom(intent)
        if (intent.action == ClassNoticeScheduler.ACTION_ENDED) {
            if (scheduled != null) ClassNoticeNotifier.cancelIfCurrent(context, scheduled)
            return
        }
        val app = context.applicationContext
        val pending = goAsync()
        val courseReminder = intent.action == ClassNoticeScheduler.ACTION_NOTICE || intent.action == ClassNoticeScheduler.ACTION_SNOOZE
        val wakeLock = if (courseReminder) {
            runCatching {
                app.getSystemService(PowerManager::class.java)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cursimple:class_notice")
                    ?.apply { acquire(8_000L) }
            }.getOrNull()
        } else null
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    ClassNoticeScheduler.ACTION_STARTED -> {
                        val content = scheduled ?: return@launch
                        val preferences = ClassNoticeGateway.preferences(app)
                        if (shouldDeliverScheduledClassNotice(
                                preferences, ScheduledClassNoticeKind.Course, ClassNoticeNotifier.canPostNotifications(app),
                            )) {
                            ClassNoticeNotifier.notify(app, content, preferences, ClassNoticeGateway.theme(app))
                        }
                    }
                    ClassNoticeScheduler.ACTION_NOTICE, ClassNoticeScheduler.ACTION_SNOOZE -> {
                        val snoozed = scheduled?.takeIf { intent.action == ClassNoticeScheduler.ACTION_SNOOZE }
                        val key = snoozed?.let { ClassNoticeScheduler.postedKey(it.courseTitle, it.startAtMillis) }
                        ClassNoticeGateway.reschedule(app, key)
                    }
                }
            } catch (error: Throwable) {
                ReminderLogger.warn("class_notice.deliver.failure", emptyMap(), error)
            } finally {
                if (wakeLock?.isHeld == true) runCatching { wakeLock.release() }
                try {
                    if (courseReminder) ClassNoticeOverlay.awaitShown()
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
