package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.data.UserPreferences
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

internal const val NEXT_COUNTDOWN_MINUTES = 600L
internal const val DAY_MILLIS = 86_400_000L

internal fun remainingMinutes(millis: Long): Long =
    if (millis <= 0) 0 else (millis - 1) / 60_000L + 1

internal fun UserPreferences.widgetClock(): WidgetClock {
    val zone = resolveAppTimeZone(appTimeZoneId)
    return WidgetClock(debugForcedDateTime?.atZone(zone) ?: ZonedDateTime.now(zone), debugForcedDateTime != null)
}

internal class WidgetClock(private val instant: ZonedDateTime, val simulated: Boolean = false) {
    val now = instant.toLocalDateTime()
    val today = now.toLocalDate()
    val nowMillis = instant.toInstant().toEpochMilli()
    val zone = instant.zone

    fun millis(time: LocalDateTime): Long = time.atZone(zone).toInstant().toEpochMilli()

    fun nextRefresh(build: Boundaries.() -> Unit): Long? {
        if (simulated) return null
        return Boundaries().apply(build).next
    }

    inner class Boundaries {
        var next = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            private set

        fun consider(at: Long) {
            if (at > nowMillis && at < next) next = at
        }

        fun span(start: LocalTime?, end: LocalTime?, soon: Boolean = true) {
            if (start == null || end == null || start == end) return
            val startMillis = millis(today.atTime(start))
            if (soon) consider(startMillis - SOON_THRESHOLD_MINUTES * 60_000L)
            consider(startMillis)
            if (end > start) consider(millis(today.atTime(end)))
        }

        fun nextCourse(row: NextCourseRow) {
            val start = row.startAt?.let(::millis) ?: return
            val end = row.endAt?.let(::millis) ?: return
            if (row.isFocus) consider(start - NEXT_COUNTDOWN_MINUTES * 60_000L)
            consider(start - SOON_THRESHOLD_MINUTES * 60_000L)
            consider(start)
            consider(end)
        }

        fun capsule(state: CourseCapsuleState?) {
            val row = state?.course ?: return
            if (state.inProgress) {
                row.endAt?.let { consider(millis(it)) }
            } else {
                val start = row.startAt?.let(::millis) ?: return
                consider(start - CAPSULE_WARNING_MINUTES * 60_000L)
                consider(start)
            }
        }

        fun reminder(trigger: Long) {
            val days = (trigger - nowMillis) / DAY_MILLIS
            if (days > 0) consider(trigger - days * DAY_MILLIS + 1L)
            consider(trigger + 1L)
        }
    }
}
