package com.x500x.cursimple.feature.schedule

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.x500x.cursimple.feature.schedule.R
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.kernel.model.CourseOccurrenceIndex
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.nodeRange
import com.x500x.cursimple.core.kernel.model.holidayNameResOfName
import com.x500x.cursimple.core.kernel.mood.dayMood
import com.x500x.cursimple.core.kernel.mood.dayMoodLine
import androidx.compose.ui.platform.LocalContext
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal typealias TodayOverviewItem = ScheduledCourseOccurrence
internal data class TodayCourseConflict(val first: TodayOverviewItem, val second: TodayOverviewItem)

internal data class TodayOverviewState(
    val date: LocalDate,
    val current: TodayOverviewItem?,
    val next: TodayOverviewItem?,
    val remaining: Int,
    val total: Int,
    val holiday: Boolean,
    val holidayNameRes: Int? = null,
    val tomorrowHoliday: Boolean = false,
    /** Whether tomorrow has any class; null when not computed. */
    val tomorrowHasClasses: Boolean? = null,
    val currentProgress: Float = 0f,
    val courses: List<TodayOverviewItem> = emptyList(),
    val conflicts: List<TodayCourseConflict> = emptyList(),
    val minutesUntilNext: Long? = null,
    val currentMinutesLeft: Long? = null,
    val weekKnown: Boolean = true,
    val now: LocalTime = LocalTime.MIDNIGHT,
    val makeUpWeekdayRes: Int? = null,
    val freeSlots: List<TodayFreeSlot> = emptyList(),
) {
    val unknownTimeCount: Int get() = courses.count { !it.hasTime }
}

internal data class TodayFreeSlot(
    val startNode: Int,
    val endNode: Int,
    val descriptionRes: Int,
    val label: String? = null,
)

internal fun computeTodayFreeSlots(
    courses: List<TodayOverviewItem>,
    maxNode: Int = 12,
    slotRanges: List<IntRange> = emptyList(),
    slotLabels: Map<IntRange, String> = emptyMap(),
): List<TodayFreeSlot> {
    val occupied = BooleanArray(maxNode + 1)
    courses.forEach { item ->
        val range = item.course.time.nodeRange()
        for (n in range.first.coerceAtLeast(1)..range.last.coerceAtMost(maxNode)) {
            occupied[n] = true
        }
    }
    if (slotRanges.isNotEmpty()) {
        return slotRanges.mapNotNull { range ->
            val bounded = range.first.coerceAtLeast(1)..range.last.coerceAtMost(maxNode)
            if (bounded.isEmpty() || bounded.any { occupied[it] }) return@mapNotNull null
            TodayFreeSlot(
                startNode = bounded.first,
                endNode = bounded.last,
                descriptionRes = R.string.schedule_today_free_nodes,
                label = slotLabels[range]?.takeIf { it.isNotBlank() },
            )
        }
    }
    if (courses.isEmpty()) {
        return listOf(TodayFreeSlot(1, maxNode, R.string.schedule_today_free_all_day))
    }
    val spans = mutableListOf<IntRange>()
    var start = -1
    for (n in 1..maxNode) {
        if (!occupied[n]) {
            if (start == -1) start = n
        } else {
            if (start != -1) {
                spans += start until n
                start = -1
            }
        }
    }
    if (start != -1) spans += start..maxNode

    return spans.map { span ->
        val res = when {
            span.first == 1 && span.last >= 4 -> R.string.schedule_today_free_morning
            span.first <= 5 && span.last >= 8 -> R.string.schedule_today_free_afternoon
            span.first >= 9 -> R.string.schedule_today_free_evening
            else -> R.string.schedule_today_free_nodes
        }
        TodayFreeSlot(span.first, span.last, res)
    }
}

internal fun buildTodayOverview(
    now: LocalDateTime,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): TodayOverviewState = todayScheduleSnapshot(
    date = now.toLocalDate(),
    courses = courses,
    timingProfile = timingProfile,
    termStartDate = termStartDate,
    overrides = overrides,
    holidayCalendar = holidayCalendar,
).at(now)

/**
 * Date-stable half of the overview. The clock fields in [at] are the only part that changes
 * during a minute tick, so the schedule screen can keep this across those ticks.
 */
internal class TodayScheduleSnapshot(
    val date: LocalDate,
    val courses: List<TodayOverviewItem>,
    val holiday: Boolean,
    val holidayNameRes: Int?,
    val tomorrowHoliday: Boolean,
    val tomorrowHasClasses: Boolean,
    val weekKnown: Boolean,
    val makeUpWeekdayRes: Int?,
    val freeSlots: List<TodayFreeSlot>,
    val conflicts: List<TodayCourseConflict>,
) {
    fun at(now: LocalDateTime): TodayOverviewState {
        val time = now.toLocalTime()
        var current: TodayOverviewItem? = null
        var next: TodayOverviewItem? = null
        var remaining = 0
        for (item in courses) {
            if (!item.hasTime) continue
            val start = item.start ?: continue
            val end = item.end ?: continue
            if (current == null && !time.isBefore(start) && time.isBefore(end)) current = item
            if (start.isAfter(time)) {
                if (next == null) next = item
                remaining++
            }
        }
        val progress = current?.let {
            val totalSeconds = Duration.between(it.start, it.end).seconds.coerceAtLeast(1L)
            val passedSeconds = Duration.between(it.start, time).seconds
            (passedSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)
        } ?: 0f
        fun minutesLeft(until: LocalTime?) = until?.let {
            (Duration.between(time, it).seconds.coerceAtLeast(0L) + 59L) / 60L
        }
        return TodayOverviewState(
            date = date,
            current = current,
            next = next,
            remaining = remaining,
            total = courses.size,
            holiday = holiday,
            holidayNameRes = holidayNameRes,
            tomorrowHoliday = tomorrowHoliday,
            tomorrowHasClasses = tomorrowHasClasses,
            currentProgress = progress,
            courses = courses,
            conflicts = conflicts,
            minutesUntilNext = minutesLeft(next?.start),
            currentMinutesLeft = minutesLeft(current?.end),
            weekKnown = weekKnown,
            now = time,
            makeUpWeekdayRes = makeUpWeekdayRes,
            freeSlots = freeSlots,
        )
    }
}

internal fun todayScheduleSnapshot(
    date: LocalDate,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    termStartDate: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): TodayScheduleSnapshot {
    val occurrences = CourseOccurrenceIndex(courses, timingProfile, termStartDate, overrides, holidayCalendar)
    val coursesToday = occurrences.on(date)
    val conflicts = buildList {
        for (i in coursesToday.indices) for (j in i + 1 until coursesToday.size) {
            val a = coursesToday[i]
            val b = coursesToday[j]
            if (a.course.id == b.course.id) continue
            val overlaps = if (a.hasTime && b.hasTime) {
                a.start!!.isBefore(b.end) && b.start!!.isBefore(a.end)
            } else {
                val left = a.course.time.nodeRange()
                val right = b.course.time.nodeRange()
                left.first <= right.last && right.first <= left.last
            }
            if (overlaps) add(TodayCourseConflict(a, b))
        }
    }
    val day = occurrences.resolve(date)
    val tomorrow = date.plusDays(1)
    val makeUpWeekdayRes = if (!day.isHoliday && day.sourceDate.dayOfWeek != day.date.dayOfWeek) {
        scheduleWeekdayFullRes(day.sourceDate.dayOfWeek.value)
    } else null
    val slotRanges = timingProfile?.slotTimes.orEmpty().map { it.startNode..it.endNode }
    val slotLabels = timingProfile?.slotTimes.orEmpty().associate {
        it.startNode..it.endNode to it.label.ifBlank { "第${it.startNode}节" }
    }
    return TodayScheduleSnapshot(
        date = date,
        courses = coursesToday,
        holiday = day.isHoliday,
        holidayNameRes = day.holidayNameRes ?: day.holidayName?.let(::holidayNameResOfName),
        tomorrowHoliday = occurrences.resolve(tomorrow).isHoliday,
        tomorrowHasClasses = occurrences.on(tomorrow).isNotEmpty(),
        weekKnown = termStartDate != null,
        makeUpWeekdayRes = makeUpWeekdayRes,
        freeSlots = computeTodayFreeSlots(
            courses = coursesToday,
            maxNode = slotRanges.maxOfOrNull { it.last } ?: 12,
            slotRanges = slotRanges,
            slotLabels = slotLabels,
        ),
        conflicts = conflicts,
    )
}

internal data class TodayCountdown(val ending: Boolean, val secondsLeft: Long)

/** Live countdown to the current class end, else the next start; [now] runs ahead of the minute-level state. */
internal fun TodayOverviewState.countdownAt(now: LocalTime): TodayCountdown? {
    val target = current?.end ?: next?.start ?: return null
    return TodayCountdown(ending = current != null, secondsLeft = Duration.between(now, target).seconds.coerceAtLeast(0L))
}

/** Class times are whole minutes, so the overview refreshes right on each minute. */
internal fun millisToNextMinute(now: LocalDateTime): Long = 60_000L - (now.second * 1_000L + now.nano / 1_000_000L)

private val overviewClock = DateTimeFormatter.ofPattern("HH:mm")
internal fun clockText(clock: LocalTime?): String = clock?.format(overviewClock).orEmpty()

@Composable
internal fun occurrenceInfo(occurrence: ScheduledCourseOccurrence, display: ScheduleDisplayPreferences): String = listOfNotNull(
    if (occurrence.hasTime) "${clockText(occurrence.start)}–${clockText(occurrence.end)}" else stringResource(R.string.schedule_today_time_missing),
    occurrence.location.takeIf { display.locationVisible && it.isNotBlank() },
    occurrence.teacher.takeIf { display.teacherVisible && it.isNotBlank() },
).joinToString("  ")

/** Empty-state messages require known day state and no active or upcoming classes. */
@Composable
internal fun todayMoodLine(state: TodayOverviewState): String? {
    if (!state.weekKnown) return null
    val mood = dayMood(
        now = LocalDateTime.of(state.date, state.now),
        isHoliday = state.holiday,
        holidayNameRes = state.holidayNameRes,
        tomorrowHoliday = state.tomorrowHoliday,
        tomorrowHasClasses = state.tomorrowHasClasses,
        totalCourses = state.total,
        hasMoreToday = state.current != null || state.next != null || state.unknownTimeCount > 0,
        timeSensitive = true,
    ) ?: return null
    return LocalContext.current.dayMoodLine(state.date, mood)
}
