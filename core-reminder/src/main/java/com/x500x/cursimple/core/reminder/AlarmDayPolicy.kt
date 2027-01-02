package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import java.time.Instant
import java.time.ZoneId

enum class AlarmDaySuppression { Holiday, MutedDate }

fun alarmDaySuppression(
    triggerAtMillis: Long,
    allowOnHoliday: Boolean,
    zone: ZoneId,
    policy: ReminderDayPolicy,
    calendar: HolidayCalendarSettings,
    overrides: List<TemporaryScheduleOverride> = emptyList(),
): AlarmDaySuppression? {
    val date = Instant.ofEpochMilli(triggerAtMillis).atZone(zone).toLocalDate()
    if (date in policy.mutedDates) return AlarmDaySuppression.MutedDate
    if (allowOnHoliday || !policy.skipOnHoliday) return null
    return if (resolveScheduleDay(date, overrides, calendar).isHoliday) AlarmDaySuppression.Holiday else null
}
