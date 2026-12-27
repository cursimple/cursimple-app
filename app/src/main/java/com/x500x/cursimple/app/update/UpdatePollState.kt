package com.x500x.cursimple.app.update

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Persist automatic-check timing across foreground coroutine restarts. */
class UpdatePollStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun lastCheckAtMillis(): Long = prefs.getLong(KEY_LAST_CHECK_AT, 0L)

    fun setLastCheckAtMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_CHECK_AT, millis).apply()
    }

    fun lastFailureAtMillis(): Long = prefs.getLong(KEY_LAST_FAILURE_AT, 0L)

    fun setLastFailureAtMillis(millis: Long) {
        prefs.edit().putLong(KEY_LAST_FAILURE_AT, millis).apply()
    }

    fun lastCheckIncludedPrerelease(): Boolean? =
        if (prefs.contains(KEY_LAST_CHANNEL_BETA)) prefs.getBoolean(KEY_LAST_CHANNEL_BETA, false) else null

    fun setLastCheckIncludedPrerelease(includePrerelease: Boolean) {
        prefs.edit().putBoolean(KEY_LAST_CHANNEL_BETA, includePrerelease).apply()
    }

    fun invalidateFor(versionCode: Int) {
        if (prefs.getInt(KEY_VERSION_CODE, -1) == versionCode) return
        prefs.edit()
            .putInt(KEY_VERSION_CODE, versionCode)
            .putLong(KEY_LAST_CHECK_AT, 0L)
            .putLong(KEY_LAST_FAILURE_AT, 0L)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "app_update_poll"
        const val KEY_LAST_CHECK_AT = "last_full_check_at"
        const val KEY_LAST_FAILURE_AT = "last_failure_at"
        const val KEY_VERSION_CODE = "version_code"
        const val KEY_LAST_CHANNEL_BETA = "last_channel_beta"
    }
}

/**
 * Whether this process has performed its initial check; startup bypasses the periodic interval.
 */
object UpdateAutoCheckSession {
    @Volatile
    var checkedThisLaunch: Boolean = false
}

const val APP_UPDATE_HEARTBEAT_HOURS: Long = 6L

/** Fixed long heartbeat interval for automatic app update checks. */
const val UPDATE_RECHECK_INTERVAL_MILLIS: Long = APP_UPDATE_HEARTBEAT_HOURS * 60 * 60 * 1000L

/** Retry interval after an automatic app update check fails. */
const val UPDATE_RETRY_AFTER_FAILURE_MILLIS: Long = 15 * 60 * 1000L

/** Short cooldown to avoid duplicate checks on rapid configuration changes or system dialogs. */
const val UPDATE_FOREGROUND_MIN_GAP_MILLIS: Long = 20 * 1000L

private const val UPDATE_MIN_SLEEP_MILLIS: Long = 1_000L

/**
 * Check immediately when entering the foreground (subject to a short anti-bounce cooldown),
 * retry failures after [retryAfterFailureMillis], and recheck successes on a fixed
 * [recheckIntervalMillis] heartbeat.
 */
fun autoUpdateCheckDue(
    nowMillis: Long,
    checkedThisLaunch: Boolean,
    lastCheckAtMillis: Long,
    lastFailureAtMillis: Long,
    channelChanged: Boolean = false,
    foregroundEntry: Boolean = false,
    recheckIntervalMillis: Long = UPDATE_RECHECK_INTERVAL_MILLIS,
    retryAfterFailureMillis: Long = UPDATE_RETRY_AFTER_FAILURE_MILLIS,
    foregroundMinGapMillis: Long = UPDATE_FOREGROUND_MIN_GAP_MILLIS,
): Boolean = when {
    !checkedThisLaunch || channelChanged -> true
    foregroundEntry -> {
        val lastAttemptAt = maxOf(lastCheckAtMillis, lastFailureAtMillis)
        lastAttemptAt <= 0L || nowMillis < lastAttemptAt || nowMillis - lastAttemptAt >= foregroundMinGapMillis
    }
    lastFailureAtMillis > lastCheckAtMillis ->
        nowMillis < lastFailureAtMillis || nowMillis - lastFailureAtMillis >= retryAfterFailureMillis
    else ->
        lastCheckAtMillis <= 0L || nowMillis < lastCheckAtMillis || nowMillis - lastCheckAtMillis >= recheckIntervalMillis
}

/** Exact sleep duration until the next fixed heartbeat or failure retry while staying in foreground. */
fun nextAutoUpdateDelayMillis(
    nowMillis: Long,
    lastCheckAtMillis: Long,
    lastFailureAtMillis: Long,
    recheckIntervalMillis: Long = UPDATE_RECHECK_INTERVAL_MILLIS,
    retryAfterFailureMillis: Long = UPDATE_RETRY_AFTER_FAILURE_MILLIS,
): Long {
    val safeInterval = recheckIntervalMillis.coerceAtLeast(UPDATE_MIN_SLEEP_MILLIS)
    val remaining = when {
        lastFailureAtMillis > lastCheckAtMillis -> (lastFailureAtMillis + retryAfterFailureMillis) - nowMillis
        lastCheckAtMillis > 0L -> (lastCheckAtMillis + safeInterval) - nowMillis
        else -> safeInterval
    }
    return remaining.coerceIn(UPDATE_MIN_SLEEP_MILLIS, safeInterval)
}

/** Shared WorkManager periodic heartbeat hours across app and installed plugin/component checks. */
internal fun resolveUpdateHeartbeatHours(
    appAutoUpdateEnabled: Boolean,
    pluginAutoUpdateEnabled: Boolean,
    pluginIntervalHours: Int,
): Long? {
    val appHours = if (appAutoUpdateEnabled) APP_UPDATE_HEARTBEAT_HOURS else null
    val pluginHours = if (pluginAutoUpdateEnabled) pluginIntervalHours.coerceIn(1, 24).toLong() else null
    return listOfNotNull(appHours, pluginHours).minOrNull()
}

/**
 * Serializes foreground and background automatic app update checks so both paths re-evaluate
 * due state under one lock, avoid duplicate network fetches, and never let stale checks clobber
 * newer poll timestamps or channel metadata.
 */
internal object AppUpdateCheckCoordinator {
    private val checkMutex = Mutex()

    suspend fun checkIfDue(
        pollStore: UpdatePollStore,
        versionCode: Int,
        betaUpdatesEnabled: Boolean,
        foregroundEntry: Boolean,
        checkedThisLaunch: () -> Boolean,
        nowMillis: () -> Long = System::currentTimeMillis,
        runCheck: suspend (Boolean) -> AppUpdateCheckResult,
        onResult: suspend (AppUpdateCheckResult) -> Unit,
    ): AppUpdateCheckResult? = checkMutex.withLock {
        pollStore.invalidateFor(versionCode)
        val due = autoUpdateCheckDue(
            nowMillis = nowMillis(),
            checkedThisLaunch = checkedThisLaunch(),
            lastCheckAtMillis = pollStore.lastCheckAtMillis(),
            lastFailureAtMillis = pollStore.lastFailureAtMillis(),
            channelChanged = pollStore.lastCheckIncludedPrerelease()
                ?.let { it != betaUpdatesEnabled } ?: false,
            foregroundEntry = foregroundEntry,
        )
        if (!due) return@withLock null

        val result = runCheck(betaUpdatesEnabled)
        UpdateAutoCheckSession.checkedThisLaunch = true
        pollStore.setLastCheckIncludedPrerelease(betaUpdatesEnabled)
        when (result) {
            is AppUpdateCheckResult.Available,
            AppUpdateCheckResult.UpToDate,
            AppUpdateCheckResult.NoRelease,
            is AppUpdateCheckResult.Rollback,
            -> pollStore.setLastCheckAtMillis(nowMillis())
            else -> pollStore.setLastFailureAtMillis(nowMillis())
        }
        onResult(result)
        result
    }
}
