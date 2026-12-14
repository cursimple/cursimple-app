package com.x500x.cursimple.app.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object LogCleanupScheduler {
    private const val UNIQUE_WORK_NAME = "app_log_cleanup"
    private const val KEY_AUTO_CLEANUP = "auto_cleanup"

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(UNIQUE_WORK_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = preferences(context).getBoolean(KEY_AUTO_CLEANUP, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_AUTO_CLEANUP, enabled).apply()
        schedule(context)
    }

    fun schedule(context: Context) {
        val enabled = isEnabled(context)
        DiagnosticsStorage.configureAutoCleanup(context.cacheDir, enabled)
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<LogCleanupWorker>(
            repeatInterval = 3,
            repeatIntervalTimeUnit = TimeUnit.DAYS,
        ).build()
        manager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

class LogCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!LogCleanupScheduler.isEnabled(applicationContext)) return Result.success()
        return if (LogExporter.clearExpiredLogs(applicationContext)) {
            Result.success()
        } else {
            Result.retry()
        }
    }
}
