package com.x500x.cursimple.core.kernel.calendar

import com.x500x.cursimple.core.kernel.R
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.sin

/** Broad seasonal grouping used to tint solar-term banners subtly. */
enum class SolarSeason { Spring, Summer, Autumn, Winter }

/**
 * The 24 traditional East Asian solar terms, resolved astronomically in UTC+8 (Beijing Time).
 */
enum class SolarTerm(
    val solarLongitudeDeg: Int,
    internal val approxMonth: Int,
    internal val approxDay: Int,
    val season: SolarSeason,
    val nameRes: Int,
    val tipRes: Int,
) {
    MinorCold(285, 1, 6, SolarSeason.Winter, R.string.solar_term_minor_cold, R.string.solar_term_tip_minor_cold),
    MajorCold(300, 1, 20, SolarSeason.Winter, R.string.solar_term_major_cold, R.string.solar_term_tip_major_cold),
    StartOfSpring(315, 2, 4, SolarSeason.Spring, R.string.solar_term_start_of_spring, R.string.solar_term_tip_start_of_spring),
    RainWater(330, 2, 19, SolarSeason.Spring, R.string.solar_term_rain_water, R.string.solar_term_tip_rain_water),
    AwakeningOfInsects(345, 3, 6, SolarSeason.Spring, R.string.solar_term_awakening_of_insects, R.string.solar_term_tip_awakening_of_insects),
    SpringEquinox(0, 3, 21, SolarSeason.Spring, R.string.solar_term_spring_equinox, R.string.solar_term_tip_spring_equinox),
    PureBrightness(15, 4, 5, SolarSeason.Spring, R.string.solar_term_pure_brightness, R.string.solar_term_tip_pure_brightness),
    GrainRain(30, 4, 20, SolarSeason.Spring, R.string.solar_term_grain_rain, R.string.solar_term_tip_grain_rain),
    StartOfSummer(45, 5, 5, SolarSeason.Summer, R.string.solar_term_start_of_summer, R.string.solar_term_tip_start_of_summer),
    GrainBuds(60, 5, 21, SolarSeason.Summer, R.string.solar_term_grain_buds, R.string.solar_term_tip_grain_buds),
    GrainInEar(75, 6, 6, SolarSeason.Summer, R.string.solar_term_grain_in_ear, R.string.solar_term_tip_grain_in_ear),
    SummerSolstice(90, 6, 21, SolarSeason.Summer, R.string.solar_term_summer_solstice, R.string.solar_term_tip_summer_solstice),
    MinorHeat(105, 7, 7, SolarSeason.Summer, R.string.solar_term_minor_heat, R.string.solar_term_tip_minor_heat),
    MajorHeat(120, 7, 23, SolarSeason.Summer, R.string.solar_term_major_heat, R.string.solar_term_tip_major_heat),
    StartOfAutumn(135, 8, 7, SolarSeason.Autumn, R.string.solar_term_start_of_autumn, R.string.solar_term_tip_start_of_autumn),
    EndOfHeat(150, 8, 23, SolarSeason.Autumn, R.string.solar_term_end_of_heat, R.string.solar_term_tip_end_of_heat),
    WhiteDew(165, 9, 8, SolarSeason.Autumn, R.string.solar_term_white_dew, R.string.solar_term_tip_white_dew),
    AutumnEquinox(180, 9, 23, SolarSeason.Autumn, R.string.solar_term_autumn_equinox, R.string.solar_term_tip_autumn_equinox),
    ColdDew(195, 10, 8, SolarSeason.Autumn, R.string.solar_term_cold_dew, R.string.solar_term_tip_cold_dew),
    FrostsDescent(210, 10, 23, SolarSeason.Autumn, R.string.solar_term_frosts_descent, R.string.solar_term_tip_frosts_descent),
    StartOfWinter(225, 11, 7, SolarSeason.Winter, R.string.solar_term_start_of_winter, R.string.solar_term_tip_start_of_winter),
    MinorSnow(240, 11, 22, SolarSeason.Winter, R.string.solar_term_minor_snow, R.string.solar_term_tip_minor_snow),
    MajorSnow(255, 12, 7, SolarSeason.Winter, R.string.solar_term_major_snow, R.string.solar_term_tip_major_snow),
    WinterSolstice(270, 12, 22, SolarSeason.Winter, R.string.solar_term_winter_solstice, R.string.solar_term_tip_winter_solstice),
}

/** Public and traditional festivals surfaced in the schedule banner. */
enum class CalendarFestival(
    val nameRes: Int,
    val tipRes: Int,
) {
    NewYear(R.string.festival_new_year, R.string.festival_tip_new_year),
    SpringFestivalEve(R.string.festival_spring_eve, R.string.festival_tip_spring_eve),
    SpringFestival(R.string.festival_spring, R.string.festival_tip_spring),
    LanternFestival(R.string.festival_lantern, R.string.festival_tip_lantern),
    Qingming(R.string.festival_qingming, R.string.festival_tip_qingming),
    LabourDay(R.string.festival_labour, R.string.festival_tip_labour),
    YouthDay(R.string.festival_youth, R.string.festival_tip_youth),
    ChildrensDay(R.string.festival_children, R.string.festival_tip_children),
    DragonBoat(R.string.festival_dragon_boat, R.string.festival_tip_dragon_boat),
    Qixi(R.string.festival_qixi, R.string.festival_tip_qixi),
    TeachersDay(R.string.festival_teachers, R.string.festival_tip_teachers),
    MidAutumn(R.string.festival_mid_autumn, R.string.festival_tip_mid_autumn),
    NationalDay(R.string.festival_national, R.string.festival_tip_national),
    DoubleNinth(R.string.festival_double_ninth, R.string.festival_tip_double_ninth),
    Christmas(R.string.festival_christmas, R.string.festival_tip_christmas),
    Laba(R.string.festival_laba, R.string.festival_tip_laba),
}

/** Simple lunar month/day coordinates (non-leap months only for festival matching). */
data class ChineseLunarDate(
    val lunarYear: Int,
    val month: Int,
    val day: Int,
    val isLeapMonth: Boolean,
    val isYearEve: Boolean,
)

/**
 * Pure Kotlin calendar utilities for solar terms and Chinese lunar/solar festivals.
 */
object ChineseCalendarSignals {
    private const val LUNAR_START_YEAR = 2020
    private val LUNAR_BASE_DATE: LocalDate = LocalDate.of(2020, 1, 25)

    // Bitmask per lunar year (2020..2050, verified against UTC+8 Chinese astronomical calendar):
    // bits 0..3: leap month (1..12, or 0 for none)
    // bit 16: leap month has 30 days (otherwise 29)
    // bit (16 - m) for m in 1..12: regular month m has 30 days (otherwise 29)
    private val LUNAR_YEAR_MASKS = intArrayOf(
        0x07954, 0x06AA0, 0x0AD50, 0x05B52, 0x04B60,
        0x0A6E6, 0x0A4E0, 0x0D260, 0x0EA65, 0x0D530,
        0x05AA0, 0x076A3, 0x096D0, 0x04AFB, 0x04AD0,
        0x0A4D0, 0x1D0B6, 0x0D250, 0x0D520, 0x0DD45,
        0x0B5A0, 0x056D0, 0x055B2, 0x049B0, 0x0A577,
        0x0A4B0, 0x0AA50, 0x1B255, 0x06D20, 0x0ADA0,
        0x14B63,
    )

    fun solarTermOn(date: LocalDate): SolarTerm? {
        val year = date.year
        val month = date.monthValue
        return SolarTerm.entries.firstOrNull { term ->
            term.approxMonth == month && solarTermDate(year, term) == date
        }
    }

    /** Compute the exact Beijing-time Gregorian date of [term] in [year]. */
    fun solarTermDate(year: Int, term: SolarTerm): LocalDate {
        var jde = gregorianToJd(year, term.approxMonth, term.approxDay)
        val target = term.solarLongitudeDeg.toDouble()
        repeat(6) {
            val current = apparentSolarLongitudeDeg(jde)
            val diff = ((target - current + 540.0) % 360.0) - 180.0
            jde += diff / 0.9856474
        }
        // Approximate Delta-T (~69.2s for 2020..2035) and convert to UTC+8 calendar day.
        val jdUtc = jde - 69.2 / 86400.0
        val jdn = floor(jdUtc + 0.5 + 8.0 / 24.0).toLong()
        return LocalDate.ofEpochDay(jdn - 2440588L)
    }

    /** Convert [date] into its Chinese lunar month/day within the supported 2020..2050 table. */
    fun lunarDateOf(date: LocalDate): ChineseLunarDate? {
        var offset = (date.toEpochDay() - LUNAR_BASE_DATE.toEpochDay()).toInt()
        if (offset < 0) return null
        for (i in LUNAR_YEAR_MASKS.indices) {
            val mask = LUNAR_YEAR_MASKS[i]
            val daysInYear = lunarYearDays(mask)
            if (offset < daysInYear) {
                val lunarYear = LUNAR_START_YEAR + i
                val isEve = offset == daysInYear - 1
                val leapMonth = mask and 0xF
                var remaining = offset
                for (month in 1..12) {
                    val regularDays = regularMonthDays(mask, month)
                    if (remaining < regularDays) {
                        return ChineseLunarDate(lunarYear, month, remaining + 1, isLeapMonth = false, isYearEve = isEve)
                    }
                    remaining -= regularDays
                    if (leapMonth == month) {
                        val leapDays = leapMonthDays(mask)
                        if (remaining < leapDays) {
                            return ChineseLunarDate(lunarYear, month, remaining + 1, isLeapMonth = true, isYearEve = isEve)
                        }
                        remaining -= leapDays
                    }
                }
                return null
            }
            offset -= daysInYear
        }
        return null
    }

    /** Return the primary traditional or public festival on [date], if any. */
    fun festivalOn(date: LocalDate): CalendarFestival? {
        // Traditional lunar festivals take priority when overlapping a minor solar date.
        val lunar = lunarDateOf(date)
        if (lunar != null) {
            if (lunar.isYearEve) return CalendarFestival.SpringFestivalEve
            if (!lunar.isLeapMonth) {
                when (lunar.month to lunar.day) {
                    1 to 1 -> return CalendarFestival.SpringFestival
                    1 to 15 -> return CalendarFestival.LanternFestival
                    5 to 5 -> return CalendarFestival.DragonBoat
                    7 to 7 -> return CalendarFestival.Qixi
                    8 to 15 -> return CalendarFestival.MidAutumn
                    9 to 9 -> return CalendarFestival.DoubleNinth
                    12 to 8 -> return CalendarFestival.Laba
                }
            }
        }
        // Qingming is both a solar term and a traditional public festival.
        if (date.monthValue == 4 && solarTermDate(date.year, SolarTerm.PureBrightness) == date) {
            return CalendarFestival.Qingming
        }
        return when (date.monthValue to date.dayOfMonth) {
            1 to 1 -> CalendarFestival.NewYear
            5 to 1 -> CalendarFestival.LabourDay
            5 to 4 -> CalendarFestival.YouthDay
            6 to 1 -> CalendarFestival.ChildrensDay
            9 to 10 -> CalendarFestival.TeachersDay
            10 to 1 -> CalendarFestival.NationalDay
            12 to 25 -> CalendarFestival.Christmas
            else -> null
        }
    }

    private fun regularMonthDays(mask: Int, month: Int): Int =
        if ((mask and (0x10000 shr month)) != 0) 30 else 29

    private fun leapMonthDays(mask: Int): Int =
        if ((mask and 0xF) == 0) 0 else if ((mask and 0x10000) != 0) 30 else 29

    private fun lunarYearDays(mask: Int): Int {
        var total = leapMonthDays(mask)
        for (m in 1..12) total += regularMonthDays(mask, m)
        return total
    }

    private fun gregorianToJd(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = y / 100
        val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun apparentSolarLongitudeDeg(jde: Double): Double {
        val t = (jde - 2451545.0) / 36525.0
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val mRad = Math.toRadians(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)
        val trueLong = l0 + c
        val omegaRad = Math.toRadians(125.04 - 1934.136 * t)
        val apparent = trueLong - 0.00569 - 0.00478 * sin(omegaRad)
        return ((apparent % 360.0) + 360.0) % 360.0
    }
}
