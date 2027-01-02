package com.x500x.cursimple.feature.schedule

import androidx.annotation.StringRes
import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.core.kernel.calendar.CalendarFestival
import com.x500x.cursimple.core.kernel.calendar.ChineseCalendarSignals
import com.x500x.cursimple.core.kernel.calendar.SolarTerm
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.holidayNameResOfName
import com.x500x.cursimple.core.kernel.model.ScheduleDayResolution
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal sealed interface ScheduleBannerContent {
    data class UpcomingClass(
        val occurrence: ScheduledCourseOccurrence,
        val minutesUntil: Long,
        val date: LocalDate,
    ) : ScheduleBannerContent

    data class MakeupWorkday(@StringRes val weekdayRes: Int) : ScheduleBannerContent

    data class Festival(val festival: CalendarFestival) : ScheduleBannerContent

    data class ConfiguredHoliday(@StringRes val holidayNameRes: Int?) : ScheduleBannerContent

    data class SolarTermBanner(val term: SolarTerm) : ScheduleBannerContent

    data class EarlyClassTomorrow(
        val occurrence: ScheduledCourseOccurrence,
        val tomorrowDate: LocalDate,
    ) : ScheduleBannerContent

    data class ClassesDoneToday(val completedCount: Int) : ScheduleBannerContent

    data object LateNight : ScheduleBannerContent
}

internal data class ScheduleBannerTip(
    val id: String,
    val content: ScheduleBannerContent,
) {
    val clickableCourse: Pair<CourseItem, LocalDate>?
        get() = when (content) {
            is ScheduleBannerContent.UpcomingClass -> content.occurrence.course to content.date
            is ScheduleBannerContent.EarlyClassTomorrow -> content.occurrence.course to content.tomorrowDate
            else -> null
        }
}

private val EARLY_CLASS_CUTOFF: LocalTime = LocalTime.of(8, 35)
private val EVENING_EARLY_CLASS_START: LocalTime = LocalTime.of(20, 30)
private val LATE_NIGHT_START: LocalTime = LocalTime.of(23, 30)
private val LATE_NIGHT_END: LocalTime = LocalTime.of(5, 0)
private val CLASSES_DONE_START: LocalTime = LocalTime.of(12, 0)

private val QUIET_START = LocalTime.of(7, 0)
private val QUIET_END = LocalTime.of(18, 0)

/** One general tip per day. A class reminder belongs to its actual occurrence. */
internal fun resolveScheduleBannerTip(
    now: LocalDateTime,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    preferences: ScheduleBannerPreferences,
    dismissedIds: Set<String> = emptySet(),
    suppressUpcomingClass: Boolean = false,
    todayCourses: List<ScheduledCourseOccurrence> = scheduledCourseOccurrencesOn(
        now.toLocalDate(), courses, timingProfile, termStartDate, overrides, holidayCalendar,
    ),
    tomorrowCourses: List<ScheduledCourseOccurrence>? = null,
    resolvedDay: ScheduleDayResolution? = null,
): ScheduleBannerTip? {
    if (!preferences.enabled) return null
    val date = now.toLocalDate()
    val time = now.toLocalTime()
    if (todayCourses.any { it.hasTime && time >= it.start!! && time < it.end!! }) return null
    val next = todayCourses.firstOrNull { it.hasTime && it.start!! > time }
    if (preferences.upcomingClassEnabled && next != null) {
        val minutes = java.time.Duration.between(time.withSecond(0).withNano(0), next.start).toMinutes()
        if (minutes in 1L..preferences.upcomingClassMinutes.toLong()) {
            val id = "upcoming:$date:${next.course.id}:${next.course.time.startNode}"
            if (suppressUpcomingClass || id in dismissedIds) return null
            return ScheduleBannerTip(id, ScheduleBannerContent.UpcomingClass(next, minutes, date))
        }
    }
    if (todayCourses.isNotEmpty() && time >= QUIET_START && time < QUIET_END) return null
    if (dismissedIds.any { !it.startsWith("upcoming:") }) return null
    if (preferences.festivalsEnabled) {
        val day = resolvedDay?.takeIf { it.date == date } ?: resolveScheduleDay(date, overrides, holidayCalendar)
        if (!day.isHoliday && day.sourceDate.dayOfWeek != date.dayOfWeek) {
            return ScheduleBannerTip("makeup:$date", ScheduleBannerContent.MakeupWorkday(scheduleWeekdayFullRes(day.sourceDate.dayOfWeek.value)))
        }
        ChineseCalendarSignals.festivalOn(date)?.let { festival ->
            return ScheduleBannerTip("festival:$date:${festival.name}", ScheduleBannerContent.Festival(festival))
        }
        if (day.isHoliday) {
            val name = day.holidayNameRes ?: day.holidayName?.let(::holidayNameResOfName)
            return ScheduleBannerTip("holiday:$date", ScheduleBannerContent.ConfiguredHoliday(name))
        }
    }
    if (preferences.solarTermsEnabled) {
        ChineseCalendarSignals.solarTermOn(date)?.let { term ->
            return ScheduleBannerTip("solar:$date:${term.name}", ScheduleBannerContent.SolarTermBanner(term))
        }
    }
    if (!preferences.dailyTipsEnabled) return null
    if (time >= LATE_NIGHT_START || time < LATE_NIGHT_END) {
        return ScheduleBannerTip("late-night:$date", ScheduleBannerContent.LateNight)
    }
    if (termStartDate == null) return null
    if (time >= EVENING_EARLY_CLASS_START) {
        val tomorrow = date.plusDays(1)
        val first = (tomorrowCourses ?: scheduledCourseOccurrencesOn(
            tomorrow, courses, timingProfile, termStartDate, overrides, holidayCalendar,
        )).firstOrNull { it.hasTime } ?: return null
        if (first.start!! <= EARLY_CLASS_CUTOFF) {
            return ScheduleBannerTip("early-tomorrow:$date:${first.course.id}", ScheduleBannerContent.EarlyClassTomorrow(first, tomorrow))
        }
    } else if (time >= CLASSES_DONE_START && todayCourses.isNotEmpty() && next == null && todayCourses.all { it.hasTime }) {
        return ScheduleBannerTip("done-today:$date", ScheduleBannerContent.ClassesDoneToday(todayCourses.size))
    }
    return null
}
