package com.x500x.cursimple.feature.widget

import android.content.Context
import com.x500x.cursimple.core.data.widget.WidgetThemePreferences
import com.x500x.cursimple.core.data.widget.classSlotLabelOfIndex
import com.x500x.cursimple.core.data.widget.classSlotLabelText
import java.time.LocalDate
import java.time.YearMonth

internal data class CalendarWidgetData(
    val mode: CalendarWidgetMode,
    val offset: Int,
    val today: LocalDate,
    val anchor: LocalDate,
    val weekIndex: Int?,
    val termStartMissing: Boolean,
    val week: CalendarWeekData?,
    val month: CalendarMonthData?,
    val widgetTheme: WidgetThemePreferences,
    val termId: String = "",
    val refreshAtMillis: Long?,
)

internal object CalendarWidgetDataSource {

    suspend fun load(context: Context, batch: WidgetScheduleBatch, mode: CalendarWidgetMode, offset: Int): CalendarWidgetData {
        val snapshot = batch.read(context)
        val userPrefs = snapshot.prefs
        val timingProfile = snapshot.timing
        val widgetTheme = snapshot.theme
        val clock = snapshot.clock
        val now = clock.now
        val today = clock.today
        val termStart = snapshot.termStart
        val courseIndex = snapshot.courseIndex
        val events = batch.events(context)

        fun dayOf(date: LocalDate): CalendarDay {
            val resolved = resolveWidgetScheduleDay(
                targetDate = date,
                termStart = termStart,
                temporaryScheduleOverrides = userPrefs.temporaryScheduleOverrides,
                holidayCalendar = userPrefs.holidayCalendar,
                courseIndex = courseIndex,
            )
            val weekIndex = resolveWeekIndex(date, termStart)
            return CalendarDay(
                date = date,
                isToday = date == today,
                onHoliday = resolved.onHoliday,
                makeUpWorkday = resolved.makeUpWorkday,
                courses = resolved.courses,
                eventCount = events.count { it.occursOn(date) },
                weekIndex = weekIndex,
                courseEndWarningMode = userPrefs.scheduleDisplay.courseEndWarningMode,
            )
        }

        return when (mode) {
            CalendarWidgetMode.Week -> {
                val weekStart = weekStartOf(today).plusWeeks(offset.toLong())
                val allDays = (0L until 7L).map { dayOf(weekStart.plusDays(it)) }
                val days = visibleWeekDays(allDays, userPrefs.scheduleDisplay.weekendVisible)
                val rows = calendarRows(
                    profileSlots = timingProfile?.slotTimes.orEmpty(),
                    days = days,
                    labelOf = { slot, index -> context.classSlotLabelText(slot, index) },
                    fallbackLabel = { node -> context.classSlotLabelOfIndex(node) },
                )
                CalendarWidgetData(
                    mode = mode,
                    offset = offset,
                    today = today,
                    anchor = weekStart,
                    weekIndex = resolveWeekIndex(weekStart, termStart),
                    termStartMissing = termStart == null,
                    week = CalendarWeekData(
                        days = days,
                        blocks = days.map(::calendarBlocksOf),
                        // Use the locale-wrapped Context, not applicationContext.
                        rows = rows,
                        currentRows = calendarCurrentRows(rows, days, now.toLocalTime()),
                    ),
                    month = null,
                    widgetTheme = widgetTheme,
                    termId = snapshot.termId,
                    refreshAtMillis = clock.nextRefresh {
                        if (days.any { it.isToday && !it.onHoliday }) {
                            rows.forEach { span(looseClock(it.startTime), looseClock(it.endTime), soon = false) }
                        }
                    },
                )
            }
            CalendarWidgetMode.Month -> {
                val month = YearMonth.from(today).plusMonths(offset.toLong())
                CalendarWidgetData(
                    mode = mode,
                    offset = offset,
                    today = today,
                    anchor = month.atDay(1),
                    weekIndex = resolveWeekIndex(month.atDay(1), termStart),
                    termStartMissing = termStart == null,
                    week = null,
                    month = CalendarMonthData(month, monthGridDates(month).map(::dayOf)),
                    widgetTheme = widgetTheme,
                    refreshAtMillis = clock.nextRefresh {},
                )
            }
        }
    }
}
