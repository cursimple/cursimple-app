package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDate
import java.time.LocalTime

/**
 * Date-and-time events are independent of course periods and terms; insert temporary display
 * bands outside configured class hours.
 */
@Serializable
data class ScheduleEvent(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    /** 「2026-09-25」 */
    @SerialName("date") val date: String,
    /** 「12:10」 */
    @SerialName("startTime") val startTime: String,
    @SerialName("endTime") val endTime: String,
    @SerialName("location") val location: String = "",
    @SerialName("note") val note: String = "",
    /** Repeat weekly from [date]. */
    @SerialName("repeatWeekly") val repeatWeekly: Boolean = false,
    /** Inclusive repeat end; null means unbounded. */
    @SerialName("repeatUntil") val repeatUntil: String? = null,
    /** Dates picked week by week; when set they are the only days the event occurs. */
    @SerialName("weekDates") val weekDates: List<String> = emptyList(),
    @SerialName("colorArgb") val colorArgb: Long? = null,
    /** With [colorArgb]: blend from the fill to this color, top to bottom. */
    @SerialName("colorEndArgb") val colorEndArgb: Long? = null,
    /** Outline color (ARGB); null keeps the default soft outline. */
    @SerialName("borderArgb") val borderArgb: Long? = null,
    @SerialName("source") val source: ScheduleEventSource? = null,
    /** Null follows the global event-reminder preference, zero disables this event. */
    @SerialName("reminderMinutes") val reminderMinutes: Int? = null,
) {
    @Transient val localDate: LocalDate? = parseDate(date)
    @Transient val startLocalTime: LocalTime? = parseClock(startTime)
    @Transient val endLocalTime: LocalTime? = parseClock(endTime)
    @Transient val repeatUntilDate: LocalDate? = repeatUntil?.let(::parseDate)

    val startMinute: Int? get() = startLocalTime?.let { it.hour * 60 + it.minute }
    val endMinute: Int? get() = endLocalTime?.let { it.hour * 60 + it.minute }

    /** Require end after start on the same day; cross-midnight events are unsupported. */
    @Transient val isValid: Boolean = localDate != null && startLocalTime != null && endLocalTime != null &&
        startLocalTime < endLocalTime && title.isNotBlank()

    @Transient val pickedDates: List<LocalDate> = if (weekDates.isEmpty()) emptyList() else weekDates.mapNotNull(::parseDate).sorted()

    val isRecurring: Boolean get() = repeatWeekly || weekDates.size > 1

    /** Term weeks of [pickedDates], counted from [termStart]'s Monday. */
    fun termWeeks(termStart: LocalDate): List<Int> =
        pickedDates.map { resolveTermWeekNumber(termStart, it) }.distinct().sorted()

    fun occursOn(day: LocalDate): Boolean {
        val first = localDate ?: return false
        if (!isValid) return false
        if (weekDates.isNotEmpty()) return pickedDates.binarySearch(day) >= 0
        if (!repeatWeekly) return day == first
        if (day.isBefore(first) || day.dayOfWeek != first.dayOfWeek) return false
        return repeatUntilDate == null || day <= repeatUntilDate
    }

    /** The library also orders unfinished drafts by date, independently of clock validity. */
    fun nextOccurrence(today: LocalDate): LocalDate? {
        val first = localDate ?: return null
        if (weekDates.isNotEmpty()) {
            val index = pickedDates.binarySearch(today)
            return if (index >= 0) today else pickedDates.getOrNull(index.inv())
        }
        if (!repeatWeekly) return first.takeIf { it >= today }
        if (repeatUntilDate != null && today > repeatUntilDate) return null
        val next = if (first >= today) first else today.plusDays((first.toEpochDay() - today.toEpochDay()).mod(7L))
        return next.takeIf { repeatUntilDate == null || it <= repeatUntilDate }
    }

    /** Visit each occupied day once, without building a date for every day of the window. */
    inline fun forEachOccurrenceOffset(start: LocalDate, dayCount: Long, visit: (Long) -> Unit) {
        if (!isValid || dayCount <= 0) return
        val origin = start.toEpochDay()
        if (weekDates.isNotEmpty()) {
            val found = pickedDates.binarySearch(start)
            var index = if (found >= 0) found else found.inv()
            var previous = -1L
            while (index < pickedDates.size) {
                val offset = pickedDates[index++].toEpochDay() - origin
                if (offset >= dayCount) break
                if (offset != previous) visit(offset)
                previous = offset
            }
            return
        }
        val first = localDate!!.toEpochDay() - origin
        if (!repeatWeekly) {
            if (first in 0 until dayCount) visit(first)
            return
        }
        val limit = repeatUntilDate?.let { minOf(dayCount, it.toEpochDay() - origin + 1) } ?: dayCount
        var offset = if (first < 0) first.mod(7L) else first
        while (offset < limit) {
            visit(offset)
            offset += 7
        }
    }

    private fun parseDate(raw: String): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun parseClock(raw: String): LocalTime? = runCatching {
        val text = raw.trim()
        val colon = text.indexOf(':')
        if (colon < 1) return null
        // Retain the old numeric suffix validation for imported times such as 09:05:00.
        if (text.indexOf(':', colon + 1) >= 0) {
            val parts = text.split(':').map { it.toInt() }
            LocalTime.of(parts[0], parts[1])
        } else {
            val hour = text.substring(0, colon).toIntOrNull() ?: return null
            val minute = text.substring(colon + 1).toIntOrNull() ?: return null
            LocalTime.of(hour, minute)
        }
    }.getOrNull()
}

/** The [dayOfWeek] in each of [weeks], counting week 1 from the Monday of [termStart]. */
fun termWeekDates(termStart: LocalDate, dayOfWeek: java.time.DayOfWeek, weeks: Collection<Int>): List<LocalDate> {
    val monday = termStart.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    return weeks.distinct().sorted().map { monday.plusWeeks(it - 1L).plusDays(dayOfWeek.value - 1L) }
}

@Serializable
data class ScheduleEventSource(
    val componentId: String,
    val itemId: String,
)

private val occurrenceOrder = compareBy<ScheduleEvent>({ it.startLocalTime }, { it.endLocalTime }, { it.title })

fun List<ScheduleEvent>.occurrenceCounts(start: LocalDate, dayCount: Int): IntArray {
    val counts = IntArray(dayCount)
    for (event in this) event.forEachOccurrenceOffset(start, dayCount.toLong()) { counts[it.toInt()]++ }
    return counts
}

fun List<ScheduleEvent>.occurrencesByDay(start: LocalDate, dayCount: Int): List<List<ScheduleEvent>> {
    if (isEmpty()) return List(dayCount) { emptyList() }
    val days = List(dayCount) { ArrayList<ScheduleEvent>() }
    for (event in this) event.forEachOccurrenceOffset(start, dayCount.toLong()) { days[it.toInt()].add(event) }
    for (day in days) if (day.size > 1) day.sortWith(occurrenceOrder)
    return days
}

fun List<ScheduleEvent>.occurrencesOn(day: LocalDate): List<ScheduleEvent> {
    if (isEmpty()) return emptyList()
    return filterTo(ArrayList()) { it.occursOn(day) }.apply { sortWith(occurrenceOrder) }
}
