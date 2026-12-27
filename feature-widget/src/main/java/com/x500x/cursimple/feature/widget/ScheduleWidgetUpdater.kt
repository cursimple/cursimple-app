package com.x500x.cursimple.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object ScheduleWidgetUpdater {
    private val refreshLock = Mutex()

    suspend fun refreshAll(context: Context) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        refreshLock.withLock { refresh(app, null) }
        PendingTaskWidgetReceiver.updateWidgets(app)
        MemoTodoWidgetReceiver.updateWidgets(app)
    }

    /** Events only reach the day list and the calendar. */
    suspend fun refreshForEvents(context: Context) = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        refreshLock.withLock {
            ScheduleWidgetDataSource.invalidate()
            val batch = WidgetScheduleBatch()
            ScheduleGlanceWidgetReceiver.updateBatch(app, null, batch)
            CalendarWidgetReceiver.updateBatch(app, null, batch)
        }
    }

    internal suspend fun refreshDue(context: Context) = refreshLock.withLock {
        val app = context.applicationContext
        val due = WidgetBoundaryRefreshScheduler.due(app, System.currentTimeMillis())
        if (due.isEmpty()) return@withLock
        try {
            refresh(app, due)
        } finally {
            WidgetBoundaryRefreshScheduler.ensureScheduled(app)
        }
    }

    private suspend fun refresh(app: Context, due: Map<String, IntArray>?) {
        val batch = WidgetScheduleBatch()
        if (due == null || "next" in due || CourseCapsuleWidgetReceiver.CATALOG_ID in due) {
            NextCourseDataSource.invalidate()
            val data = if (due == null || "next" in due) {
                NextCourseGlanceWidgetReceiver.updateWidgetsAndGetData(app, due?.get("next"), batch)
            } else null
            if (due == null || CourseCapsuleWidgetReceiver.CATALOG_ID in due) {
                CourseCapsuleWidgetReceiver.updateWidgets(app, due?.get(CourseCapsuleWidgetReceiver.CATALOG_ID), data, batch)
            }
        }
        if (due == null || "today" in due) {
            ScheduleWidgetDataSource.invalidate()
            ScheduleGlanceWidgetReceiver.updateBatch(app, due?.get("today"), batch)
        }
        if (due == null || "reminder" in due) {
            ReminderDataSource.invalidate()
            ReminderGlanceWidgetReceiver.updateWidgets(app, due?.get("reminder"))
        }
        if (due == null || CalendarWidgetReceiver.CATALOG_ID in due) {
            CalendarWidgetReceiver.updateBatch(app, due?.get(CalendarWidgetReceiver.CATALOG_ID), batch)
        }
    }
}

object ScheduleWidgetWorkScheduler {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<ScheduleWidgetRefreshWorker>(
            repeatInterval = 30,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
        ScheduleWidgetRefreshAlarmScheduler.cancel(context)
        WidgetBoundaryRefreshScheduler.initialize(context)
        WidgetAlarmGuardScheduler.ensureScheduled(context)
    }

    private const val UNIQUE_WORK_NAME = "schedule_widget_refresh"
}

object ScheduleWidgetRefreshAlarmScheduler {
    fun cancel(context: Context) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = refreshPendingIntent(app, PendingIntent.FLAG_NO_CREATE) ?: return
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }.onFailure { error ->
            ReminderLogger.warn("widget.refresh_alarm.cancel.failure", emptyMap(), error)
        }
    }

    private fun refreshPendingIntent(context: Context, extraFlags: Int = 0): PendingIntent? {
        val intent = Intent(context, ScheduleWidgetRefreshReceiver::class.java).apply {
            action = ACTION_REFRESH
            setPackage(context.packageName)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or extraFlags,
        )
    }

    const val ACTION_REFRESH = "com.x500x.cursimple.feature.widget.action.REFRESH_WIDGETS"
    private const val REQUEST_CODE = 5305
}

class ScheduleWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ScheduleWidgetRefreshAlarmScheduler.ACTION_REFRESH) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val app = context.applicationContext
                runCatching {
                    WidgetAlarmGuardRunner.run(
                        context = app,
                        reason = "legacy_refresh_alarm",
                    )
                }.onFailure { error ->
                    ReminderLogger.warn("widget.refresh_alarm.run.failure", emptyMap(), error)
                }
                ScheduleWidgetRefreshAlarmScheduler.cancel(app)
            } finally {
                pending.finish()
            }
        }
    }
}

class ScheduleWidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            ScheduleWidgetRefreshAlarmScheduler.cancel(applicationContext)
            WidgetAlarmGuardRunner.run(
                context = applicationContext,
                reason = "periodic_worker",
            )
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
