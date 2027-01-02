package com.x500x.cursimple.app.term

import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber

private val CHINA_TIME_ZONES = setOf(
    "Asia/Shanghai",
    "Asia/Chongqing",
    "Asia/Harbin",
    "Asia/Kashgar",
    "Asia/Urumqi",
    "Asia/Hong_Kong",
    "Asia/Macau",
    "Asia/Taipei",
)

/** Suggest the next common term boundary without changing a saved preference. */
fun suggestedTermStartDate(today: LocalDate, zone: ZoneId, locale: Locale): LocalDate {
    val country = locale.country.uppercase(Locale.ROOT)
    val chinaAcademicCalendar = locale.language.equals("zh", ignoreCase = true) ||
        country in setOf("CN", "HK", "MO", "TW") ||
        zone.id in CHINA_TIME_ZONES
    val southernHemisphere = zone.id.startsWith("Australia/") ||
        zone.id.startsWith("Pacific/") ||
        country in setOf("AU", "NZ", "ZA", "AR", "CL", "UY", "BR", "PE")
    val boundaries = when {
        chinaAcademicCalendar -> listOf(2 to 15, 9 to 1)
        southernHemisphere -> listOf(2 to 1, 7 to 15)
        else -> listOf(1 to 15, 9 to 1)
    }
    return boundaries
        .flatMap { (month, day) ->
            listOf(
                LocalDate.of(today.year, month, day),
                LocalDate.of(today.year + 1, month, day),
            )
        }
        .filter { !it.isBefore(today) }
        .minWith(compareBy<LocalDate> { java.time.temporal.ChronoUnit.DAYS.between(today, it) }.thenBy { it })
}

/** Explicit user term dates, including clearing, take precedence over plugin defaults. */
fun resolveCanonicalTermStart(
    userDecided: Boolean,
    termStart: LocalDate?,
    pluginTermStart: LocalDate?,
    today: LocalDate? = null,
): LocalDate? {
    if (userDecided) return termStart
    // Expire legacy automatic defaults only; explicit historical terms remain untouched.
    val candidate = pluginTermStart ?: termStart
    if (candidate != null && today != null && resolveTermWeekNumber(candidate, today) > 30) return null
    if (pluginTermStart != null) return pluginTermStart
    return termStart
}

fun isTermStartFromPlugin(userDecided: Boolean, termStart: LocalDate?): Boolean =
    !userDecided && termStart != null
