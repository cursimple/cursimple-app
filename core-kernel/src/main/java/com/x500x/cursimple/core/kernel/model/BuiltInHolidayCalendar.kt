package com.x500x.cursimple.core.kernel.model

import com.x500x.cursimple.core.kernel.R
import java.time.LocalDate

/**
 * Bundled public holiday fallback; make-up class assignments remain user-configured because
 * workday notices do not specify courses.
 */
private val BUILT_IN_HOLIDAY_ENTRIES: List<BuiltInHoliday> = listOf(
    BuiltInHoliday("2026-01-01", "元旦", R.string.kernel_holiday_new_year),
    BuiltInHoliday("2026-01-02", "元旦", R.string.kernel_holiday_new_year),
    BuiltInHoliday("2026-01-03", "元旦", R.string.kernel_holiday_new_year),
    BuiltInHoliday("2026-02-15", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-16", "除夕", R.string.kernel_holiday_spring_festival_eve),
    BuiltInHoliday("2026-02-17", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-18", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-19", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-20", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-21", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-22", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-02-23", "春节", R.string.kernel_holiday_spring_festival),
    BuiltInHoliday("2026-04-04", "清明节", R.string.kernel_holiday_qingming),
    BuiltInHoliday("2026-04-05", "清明节", R.string.kernel_holiday_qingming),
    BuiltInHoliday("2026-04-06", "清明节", R.string.kernel_holiday_qingming),
    BuiltInHoliday("2026-05-01", "劳动节", R.string.kernel_holiday_labour_day),
    BuiltInHoliday("2026-05-02", "劳动节", R.string.kernel_holiday_labour_day),
    BuiltInHoliday("2026-05-03", "劳动节", R.string.kernel_holiday_labour_day),
    BuiltInHoliday("2026-05-04", "劳动节", R.string.kernel_holiday_labour_day),
    BuiltInHoliday("2026-05-05", "劳动节", R.string.kernel_holiday_labour_day),
    BuiltInHoliday("2026-06-19", "端午节", R.string.kernel_holiday_dragon_boat),
    BuiltInHoliday("2026-06-20", "端午节", R.string.kernel_holiday_dragon_boat),
    BuiltInHoliday("2026-06-21", "端午节", R.string.kernel_holiday_dragon_boat),
    BuiltInHoliday("2026-09-25", "中秋节", R.string.kernel_holiday_mid_autumn),
    BuiltInHoliday("2026-09-26", "中秋节", R.string.kernel_holiday_mid_autumn),
    BuiltInHoliday("2026-09-27", "中秋节", R.string.kernel_holiday_mid_autumn),
    BuiltInHoliday("2026-10-01", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-02", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-03", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-04", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-05", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-06", "国庆节", R.string.kernel_holiday_national_day),
    BuiltInHoliday("2026-10-07", "国庆节", R.string.kernel_holiday_national_day),
)

/** Localized resource IDs are runtime-only and must not be persisted. */
private class BuiltInHoliday(date: String, name: String, val nameRes: Int) {
    val entry = HolidayCalendarEntry(date, HolidayEntryKind.Holiday, name)
}

private val BUILT_IN_HOLIDAY_INDEX: Map<LocalDate, BuiltInHoliday> by lazy {
    buildMap(BUILT_IN_HOLIDAY_ENTRIES.size) {
        for (holiday in BUILT_IN_HOLIDAY_ENTRIES) {
            holiday.entry.localDate()?.let { put(it, holiday) }
        }
    }
}

val builtInHolidayYears: List<Int> by lazy {
    BUILT_IN_HOLIDAY_INDEX.keys.map { it.year }.distinct().sorted()
}

fun builtInHolidayEntryOn(date: LocalDate): HolidayCalendarEntry? = BUILT_IN_HOLIDAY_INDEX[date]?.entry

fun builtInHolidayNameResOn(date: LocalDate): Int? = BUILT_IN_HOLIDAY_INDEX[date]?.nameRes

fun builtInHolidayEntriesOfYear(year: Int): List<HolidayCalendarEntry> = buildList {
    for ((date, holiday) in BUILT_IN_HOLIDAY_INDEX) if (date.year == year) add(holiday.entry)
}
