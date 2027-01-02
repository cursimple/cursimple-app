package com.x500x.cursimple.app.notice

import com.x500x.cursimple.core.data.EventReminderPreferences
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class EventReminderPlan(
    val eventId: String,
    val occurrenceDate: String,
    val triggerAtMillis: Long,
    val advanceMinutes: Int,
    val title: String,
    val location: String,
    val startTime: String,
    val endTime: String,
)

object ScheduleEventReminderPlanner {
    fun nextReminder(
        event: ScheduleEvent,
        now: ZonedDateTime,
        global: EventReminderPreferences,
        zone: ZoneId = now.zone,
    ): EventReminderPlan? {
        if (!global.enabled || !event.isValid || event.reminderMinutes == -1) return null
        val advance = EventReminderPreferences.coerceAdvanceMinutes(
            event.reminderMinutes ?: global.advanceMinutes,
        )
        val first = event.localDate ?: return null
        val start = event.startLocalTime ?: return null
        val today = now.toLocalDate()
        event.forEachOccurrenceOffset(today, 370) { offset ->
            val date = today.plusDays(offset)
            // Reminders honor the original start and cutoff even for imported picked dates.
            if (date < first) return@forEachOccurrenceOffset
            if (event.repeatUntilDate?.let { date > it } == true) return null
            val trigger = ZonedDateTime.of(date, start, zone).minusMinutes(advance.toLong())
            if (trigger.isAfter(now)) return plan(event, date, advance, trigger)
        }
        return null
    }

    fun planForOccurrence(
        event: ScheduleEvent,
        occurrenceDate: String,
        global: EventReminderPreferences,
        zone: ZoneId,
    ): EventReminderPlan? {
        if (!global.enabled || !event.isValid || event.reminderMinutes == -1) return null
        val occurrence = LocalDate.parse(occurrenceDate)
        if (!event.occursOn(occurrence)) return null
        val advance = EventReminderPreferences.coerceAdvanceMinutes(event.reminderMinutes ?: global.advanceMinutes)
        val start = event.startLocalTime ?: return null
        return plan(event, occurrence, advance, ZonedDateTime.of(occurrence, start, zone).minusMinutes(advance.toLong()))
    }

    private fun plan(event: ScheduleEvent, occurrence: LocalDate, advance: Int, trigger: ZonedDateTime) =
        EventReminderPlan(
            eventId = event.id,
            occurrenceDate = occurrence.toString(),
            triggerAtMillis = trigger.toInstant().toEpochMilli(),
            advanceMinutes = advance,
            title = event.title,
            location = event.location,
            startTime = event.startTime,
            endTime = event.endTime,
        )
}
