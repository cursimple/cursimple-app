package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDate

@Serializable
data class HolidayCalendarEntry(
    @SerialName("date") val date: String,
    @SerialName("kind") val kind: HolidayEntryKind = HolidayEntryKind.Holiday,
    @SerialName("name") val name: String = "",
) {
    @Transient internal val parsedDate: LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()
}

@Serializable
enum class HolidayEntryKind {
    @SerialName("holiday")
    Holiday,

    @SerialName("workday")
    Workday,
}

/** User [entries] override bundled declarations for the same day. */
@Serializable
data class HolidayCalendarSettings(
    @SerialName("builtInEnabled") val builtInEnabled: Boolean = true,
    @SerialName("entries") val entries: List<HolidayCalendarEntry> = emptyList(),
    /** Year-keyed downloaded holiday data takes priority over the bundled snapshot. */
    @SerialName("syncedYears") val syncedYears: List<SyncedHolidayYear> = emptyList(),
) {
    companion object {
        val NONE = HolidayCalendarSettings(builtInEnabled = false, entries = emptyList())
    }

    /** Last entry for a date wins, matching a reverse scan of [entries]. */
    @Transient
    internal val userEntriesByDate: Map<LocalDate, HolidayCalendarEntry>? = indexHolidayEntries(entries)

    /** Last downloaded year for each year, then the last entry on each date. */
    @Transient
    internal val syncedEntriesByYear: Map<Int, Map<LocalDate, HolidayCalendarEntry>>? = indexSyncedHolidayYears(syncedYears)
}

private fun indexHolidayEntries(entries: List<HolidayCalendarEntry>): Map<LocalDate, HolidayCalendarEntry>? {
    if (entries.isEmpty()) return null
    val indexed = HashMap<LocalDate, HolidayCalendarEntry>(entries.size)
    for (entry in entries) {
        val date = entry.parsedDate ?: continue
        indexed[date] = entry
    }
    return indexed
}

private fun indexSyncedHolidayYears(
    years: List<SyncedHolidayYear>,
): Map<Int, Map<LocalDate, HolidayCalendarEntry>>? {
    if (years.isEmpty()) return null
    val lastByYear = HashMap<Int, SyncedHolidayYear>(years.size)
    for (year in years) lastByYear[year.year] = year
    val indexed = HashMap<Int, Map<LocalDate, HolidayCalendarEntry>>(lastByYear.size)
    for ((year, data) in lastByYear) {
        indexed[year] = indexHolidayEntries(data.entries) ?: emptyMap()
    }
    return indexed
}

fun HolidayCalendarEntry.localDate(): LocalDate? = parsedDate

fun HolidayCalendarSettings.userEntryOn(date: LocalDate): HolidayCalendarEntry? =
    userEntriesByDate?.get(date)

fun HolidayCalendarSettings.syncedEntryOn(date: LocalDate): HolidayCalendarEntry? {
    if (!builtInEnabled) return null
    return syncedEntriesByYear?.get(date.year)?.get(date)
}

/** Whether downloaded data covers this year. */
fun HolidayCalendarSettings.hasSyncedYear(year: Int): Boolean =
    syncedYears.any { it.year == year && it.entries.isNotEmpty() }

/**
 * Use bundled data only without downloaded year coverage, avoiding mixed old and new
 * declarations.
 */
fun HolidayCalendarSettings.builtInEntryOn(date: LocalDate): HolidayCalendarEntry? = when {
    !builtInEnabled -> null
    hasSyncedYear(date.year) -> null
    else -> builtInHolidayEntryOn(date)
}

fun HolidayCalendarSettings.entryOn(date: LocalDate): HolidayCalendarEntry? =
    userEntryOn(date) ?: syncedEntryOn(date) ?: builtInEntryOn(date)

fun HolidayCalendarSettings.withEntry(entry: HolidayCalendarEntry): HolidayCalendarSettings {
    val target = entry.localDate() ?: return this
    val kept = entries.filterNot { it.localDate() == target }
    return copy(entries = kept + entry)
}

fun HolidayCalendarSettings.withoutEntryOn(date: LocalDate): HolidayCalendarSettings {
    val kept = entries.filterNot { it.localDate() == date }
    return if (kept.size == entries.size) this else copy(entries = kept)
}

fun HolidayCalendarSettings.sortedUserEntries(): List<HolidayCalendarEntry> =
    entries.sortedWith(compareBy(nullsLast<LocalDate>()) { it.localDate() })

fun HolidayCalendarSettings.entriesOfYear(year: Int): List<HolidayCalendarEntry> {
    val builtIn = if (builtInEnabled) builtInHolidayEntriesOfYear(year) else emptyList()
    val userDates: Set<LocalDate> = entries.mapNotNull { it.localDate() }.toSet()
    val merged = builtIn.filterNot { entry -> entry.localDate()?.let(userDates::contains) == true } +
        entries.filter { it.localDate()?.year == year }
    return merged.sortedWith(compareBy(nullsLast<LocalDate>()) { it.localDate() })
}
