package com.x500x.cursimple.app.mcp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ClassScheduleApplication
import com.x500x.cursimple.app.MainActivity
import com.x500x.cursimple.core.data.AppLocale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ScheduleMcpStatus { Stopped, Starting, Running, NotificationsBlocked, Failed }

class ScheduleMcpService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var serverJob: Job? = null
    private val server get() = (application as ClassScheduleApplication).appContainer.scheduleMcp

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = intent?.getStringExtra(EXTRA_TOKEN)
        if (intent?.action == STOP || token == null) {
            finish(ScheduleMcpStatus.Stopped)
            return START_NOT_STICKY
        }
        if (!canNotify(this)) {
            ensureChannel(this)
            promoteForeground()
            finish(ScheduleMcpStatus.NotificationsBlocked)
            return START_NOT_STICKY
        }
        if (serverJob?.isActive == true || server.connection.value != null) return START_REDELIVER_INTENT
        if (!promoteForeground()) {
            finish(ScheduleMcpStatus.Failed)
            return START_NOT_STICKY
        }
        state.value = ScheduleMcpStatus.Starting
        server.setServiceActive(true)
        serverJob = scope.launch {
            try {
                server.start(token = token)
                state.value = ScheduleMcpStatus.Running
                server.connection.collect { if (it == null) finish(ScheduleMcpStatus.Failed) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                finish(ScheduleMcpStatus.Failed)
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun promoteForeground(): Boolean = runCatching {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
    }.isSuccess

    private fun notification() = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(getString(R.string.schedule_mcp_title))
        .setContentText(getString(R.string.schedule_mcp_notification))
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setSilent(true)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setContentIntent(PendingIntent.getActivity(this, NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(0, getString(R.string.schedule_mcp_stop), PendingIntent.getService(this, NOTIFICATION_ID,
            Intent(this, ScheduleMcpService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    private fun finish(status: ScheduleMcpStatus) {
        serverJob?.cancel()
        serverJob = null
        server.setServiceActive(false)
        state.value = status
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serverJob = null
        scope.cancel()
        server.setServiceActive(false)
        if (state.value == ScheduleMcpStatus.Running || state.value == ScheduleMcpStatus.Starting) {
            state.value = ScheduleMcpStatus.Stopped
        }
        super.onDestroy()
    }

    companion object {
        internal const val CHANNEL = "schedule_mcp_service"
        private const val NOTIFICATION_ID = 0x0C28
        private const val STOP = "com.x500x.cursimple.action.STOP_SCHEDULE_MCP"
        private const val EXTRA_TOKEN = "schedule_mcp_token"
        private val state = MutableStateFlow(ScheduleMcpStatus.Stopped)
        internal val status = state.asStateFlow()

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.schedule_mcp_title),
                    NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false) },
            )
        }

        private fun canNotify(context: Context): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT < 26) return true
            ensureChannel(context)
            return context.getSystemService(NotificationManager::class.java)
                .getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        internal fun notificationSettingsChannelId(context: Context): String? {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return null
            if (Build.VERSION.SDK_INT < 26) return null
            ensureChannel(context)
            return CHANNEL
        }

        internal fun clearError() {
            if (state.value == ScheduleMcpStatus.Failed || state.value == ScheduleMcpStatus.NotificationsBlocked) {
                state.value = ScheduleMcpStatus.Stopped
            }
        }

        internal fun start(context: Context) {
            if (state.value in setOf(ScheduleMcpStatus.Running, ScheduleMcpStatus.Starting)) return
            if (!canNotify(context)) {
                state.value = ScheduleMcpStatus.NotificationsBlocked
                return
            }
            state.value = ScheduleMcpStatus.Starting
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, ScheduleMcpService::class.java)
                    .putExtra(EXTRA_TOKEN, newScheduleMcpToken()))
            }.onFailure { state.value = ScheduleMcpStatus.Failed }
        }

        internal fun stop(context: Context) {
            val stopped = context.stopService(Intent(context, ScheduleMcpService::class.java))
            if (!stopped && state.value == ScheduleMcpStatus.Starting) {
                state.value = ScheduleMcpStatus.Stopped
            }
        }

    }
}
