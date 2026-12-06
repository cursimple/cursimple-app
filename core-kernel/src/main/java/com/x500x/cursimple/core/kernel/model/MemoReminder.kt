package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@Serializable
data class MemoReminder(
    @SerialName("startsAt") val startsAt: String,
    @SerialName("repeat") val repeat: MemoReminderRepeat = MemoReminderRepeat.Once,
) {
    val startDateTime: LocalDateTime?
        get() = runCatching { LocalDateTime.parse(startsAt) }.getOrNull()

    /** Reminders follow the app's wall clock. A short month uses its last day. */
    fun nextAfter(after: Instant, zone: ZoneId): Instant? {
        val start = startDateTime?.withNano(0) ?: return null
        // Exclude unrepresentable alarm timestamps from malformed or hand-edited backups.
        if (start.year !in 1..9999) return null
        val first = start.atZone(zone).toInstant()
        if (first > after) return first
        if (repeat == MemoReminderRepeat.Once) return null

        val today = after.atZone(zone).toLocalDate()
        val month = YearMonth.from(today)
        val date = when (repeat) {
            MemoReminderRepeat.Once -> return null
            MemoReminderRepeat.Daily -> today
            MemoReminderRepeat.Weekly -> today.plusDays(
                Math.floorMod(start.dayOfWeek.value - today.dayOfWeek.value, 7).toLong(),
            )
            MemoReminderRepeat.Monthly -> month.reminderDay(start.dayOfMonth)
        }
        fun atTime(day: LocalDate) = day.atTime(start.toLocalTime()).atZone(zone).toInstant()
        val candidate = atTime(date)
        if (candidate > after) return candidate
        return atTime(when (repeat) {
            MemoReminderRepeat.Once -> return null
            MemoReminderRepeat.Daily -> date.plusDays(1)
            MemoReminderRepeat.Weekly -> date.plusWeeks(1)
            MemoReminderRepeat.Monthly -> month.plusMonths(1).reminderDay(start.dayOfMonth)
        })
    }
}

private fun YearMonth.reminderDay(day: Int): LocalDate = atDay(day.coerceAtMost(lengthOfMonth()))

@Serializable
enum class MemoReminderRepeat {
    @SerialName("once") Once,
    @SerialName("daily") Daily,
    @SerialName("weekly") Weekly,
    @SerialName("monthly") Monthly,
}

fun MemoNote.nextReminderAfter(after: Instant, zone: ZoneId): Instant? =
    if (completed) null else reminders.mapNotNull { it.nextAfter(after, zone) }.minOrNull()
