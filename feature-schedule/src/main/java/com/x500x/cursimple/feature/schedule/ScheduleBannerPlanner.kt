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
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal const val SCHEDULE_BANNER_PRIORITY_UPCOMING = 50
internal const val SCHEDULE_BANNER_PRIORITY_MAKEUP = 40
internal const val SCHEDULE_BANNER_PRIORITY_FESTIVAL = 30
internal const val SCHEDULE_BANNER_PRIORITY_SOLAR_TERM = 20
internal const val SCHEDULE_BANNER_PRIORITY_DAILY_TIP = 10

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
    val priority: Int,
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

/**
 * Resolve the single highest-priority contextual banner tip for the schedule screen.
 * Dismissed IDs and session suppression prevent lower-priority cards from popping immediately
 * after the user taps close, while allowing a fresh upcoming-class reminder later in the day.
 */
internal fun resolveScheduleBannerTip(
    now: LocalDateTime,
    todayOverview: TodayOverviewState,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    preferences: ScheduleBannerPreferences,
    dismissedIds: Set<String> = emptySet(),
    suppressedMaxPriority: Int = 0,
    suppressUpcomingClass: Boolean = false,
): ScheduleBannerTip? {
    if (!preferences.enabled) return null
    val date = now.toLocalDate()
    val time = now.toLocalTime()
    val candidates = mutableListOf<ScheduleBannerTip>()

    // 1. Upcoming class within configured lead window.
    if (preferences.upcomingClassEnabled && !suppressUpcomingClass) {
        val next = todayOverview.next
        val minutes = todayOverview.minutesUntilNext
        if (next != null && minutes != null && minutes in 1L..preferences.upcomingClassMinutes.toLong()) {
            candidates += ScheduleBannerTip(
                id = "upcoming:$date:${next.course.id}:${next.course.time.startNode}",
                priority = SCHEDULE_BANNER_PRIORITY_UPCOMING,
                content = ScheduleBannerContent.UpcomingClass(next, minutes, date),
            )
        }
    }

    // 2. Makeup workday following another weekday's timetable.
    if (preferences.festivalsEnabled && todayOverview.makeUpWeekdayRes != null) {
        candidates += ScheduleBannerTip(
            id = "makeup:$date",
            priority = SCHEDULE_BANNER_PRIORITY_MAKEUP,
            content = ScheduleBannerContent.MakeupWorkday(todayOverview.makeUpWeekdayRes),
        )
    }

    // 3. Traditional/public festival or configured holiday day.
    val festival = ChineseCalendarSignals.festivalOn(date)
    if (preferences.festivalsEnabled) {
        if (festival != null) {
            candidates += ScheduleBannerTip(
                id = "festival:$date:${festival.name}",
                priority = SCHEDULE_BANNER_PRIORITY_FESTIVAL,
                content = ScheduleBannerContent.Festival(festival),
            )
        } else if (todayOverview.holiday) {
            candidates += ScheduleBannerTip(
                id = "holiday:$date",
                priority = SCHEDULE_BANNER_PRIORITY_FESTIVAL,
                content = ScheduleBannerContent.ConfiguredHoliday(todayOverview.holidayNameRes),
            )
        }
    }

    // 4. 24 solar terms (skip duplicate Qingming when already surfaced as a festival).
    if (preferences.solarTermsEnabled) {
        val solarTerm = ChineseCalendarSignals.solarTermOn(date)
        val duplicatedByFestival = solarTerm == SolarTerm.PureBrightness &&
            preferences.festivalsEnabled &&
            festival == CalendarFestival.Qingming
        if (solarTerm != null && !duplicatedByFestival) {
            candidates += ScheduleBannerTip(
                id = "solar:$date:${solarTerm.name}",
                priority = SCHEDULE_BANNER_PRIORITY_SOLAR_TERM,
                content = ScheduleBannerContent.SolarTermBanner(solarTerm),
            )
        }
    }

    // 5. Gentle contextual daily tips.
    if (preferences.dailyTipsEnabled) {
        when {
            time >= LATE_NIGHT_START || time < LATE_NIGHT_END -> {
                candidates += ScheduleBannerTip(
                    id = "late-night:$date",
                    priority = SCHEDULE_BANNER_PRIORITY_DAILY_TIP,
                    content = ScheduleBannerContent.LateNight,
                )
            }
            time >= EVENING_EARLY_CLASS_START && todayOverview.weekKnown -> {
                val tomorrow = date.plusDays(1)
                val firstTomorrow = scheduledCourseOccurrencesOn(
                    date = tomorrow,
                    courses = courses,
                    timingProfile = timingProfile,
                    termStartDate = termStartDate,
                    overrides = overrides,
                    holidayCalendar = holidayCalendar,
                ).filter { it.hasTime }.minByOrNull { it.start!! }
                if (firstTomorrow != null && !firstTomorrow.start!!.isAfter(EARLY_CLASS_CUTOFF)) {
                    candidates += ScheduleBannerTip(
                        id = "early-tomorrow:$date:${firstTomorrow.course.id}",
                        priority = SCHEDULE_BANNER_PRIORITY_DAILY_TIP,
                        content = ScheduleBannerContent.EarlyClassTomorrow(firstTomorrow, tomorrow),
                    )
                }
            }
            time >= CLASSES_DONE_START && todayOverview.weekKnown && todayOverview.total > 0 &&
                todayOverview.current == null && todayOverview.next == null -> {
                candidates += ScheduleBannerTip(
                    id = "done-today:$date",
                    priority = SCHEDULE_BANNER_PRIORITY_DAILY_TIP,
                    content = ScheduleBannerContent.ClassesDoneToday(todayOverview.total),
                )
            }
        }
    }

    return candidates
        .asSequence()
        .filter { it.id !in dismissedIds && it.priority > suppressedMaxPriority }
        .maxByOrNull { it.priority }
}

/**
 * Cap session-local suppression below upcoming-class priority so dismissing a class banner
 * still permits a later distinct class to appear while keeping lower-priority tips quiet.
 */
internal fun nextSuppressedPriority(currentFloor: Int, dismissedPriority: Int): Int =
    maxOf(currentFloor, dismissedPriority.coerceAtMost(SCHEDULE_BANNER_PRIORITY_UPCOMING - 1))
