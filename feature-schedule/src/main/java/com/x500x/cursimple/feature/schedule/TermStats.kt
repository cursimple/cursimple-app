package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.data.attendance.AttendanceData
import com.x500x.cursimple.core.data.attendance.AttendanceStatus
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseOccurrenceIndex
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

data class CourseTermStat(val title: String, val total: Int, val done: Int)

fun CourseTermStat.progressFraction(): Float =
    if (total <= 0) 0f else done.coerceIn(0, total).toFloat() / total

internal enum class ClassFilter { All, Early, Evening, Weekend }

internal class StatSession(val occurrence: ScheduledCourseOccurrence, val week: Int, val done: Boolean) {
    val title = occurrence.title.trim()
    val weekday = occurrence.date.dayOfWeek.value - 1
    val periods = occurrence.course.time.run { (endNode - startNode + 1).coerceAtLeast(1) }
    val early = occurrence.start?.let { it.hour < 9 } ?: (occurrence.course.time.startNode <= 2)
    val evening = occurrence.start?.let { it.hour >= 18 } ?: (occurrence.course.time.startNode >= 7)

    fun matches(filter: ClassFilter) = when (filter) {
        ClassFilter.All -> true
        ClassFilter.Early -> early
        ClassFilter.Evening -> evening
        ClassFilter.Weekend -> weekday >= 5
    }
}

/** The actual calendar date selects the week, the original date selects weekly overrides. */
class TermStats internal constructor(
    internal val firstMonday: LocalDate,
    internal val today: LocalDate,
    internal val sessions: List<StatSession>,
    private val attendance: AttendanceData,
    weekCount: Int,
) {
    val totalSessions = sessions.size
    val perWeek: List<Int>
    val perDay: List<Int>
    val courses: List<CourseTermStat>
    val doneSessions: Int
    val earlyMorningSessions: Int
    val eveningSessions: Int
    val weekendSessions: Int
    val classDays: Int
    val totalPeriods: Int
    val attended: Int
    val missed: Int
    val leave: Int
    val peakWeekIndex: Int? get() = perWeek.indices.maxByOrNull { perWeek[it] }?.takeIf { perWeek[it] > 0 }
    val peakDay: DayOfWeek? get() = perDay.indices.maxByOrNull { perDay[it] }?.takeIf { perDay[it] > 0 }?.let { DayOfWeek.of(it + 1) }
    val attendanceRate: Double? get() {
        val marked = attended + missed + leave
        return if (marked == 0) null else attended.toDouble() / marked
    }

    init {
        val weeks = IntArray(weekCount)
        val days = IntArray(7)
        class Counts(var total: Int = 0, var done: Int = 0)
        val totals = mutableMapOf<String, Counts>()
        var completed = 0
        var early = 0
        var evening = 0
        var periods = 0
        var teachingDays = 0
        var present = 0
        var absent = 0
        var onLeave = 0
        var lastDate: LocalDate? = null
        var attendanceDate: String? = null
        // Marks have one key per base title and calendar day, even for two lessons on that day.
        val marked = if (attendance.records.isEmpty()) null else mutableSetOf<String>()
        for (session in sessions) {
            val occurrence = session.occurrence
            if (occurrence.date != lastDate) {
                lastDate = occurrence.date
                teachingDays++
                marked?.clear()
                attendanceDate = if (marked != null && occurrence.date <= today) occurrence.date.toString() else null
            }
            weeks[session.week - 1]++
            days[session.weekday]++
            periods += session.periods
            if (session.early) early++
            if (session.evening) evening++
            val counts = totals.getOrPut(session.title) { Counts() }
            counts.total++
            if (session.done) {
                counts.done++
                completed++
            }
            if (marked != null && attendanceDate != null) {
                val key = memoCourseKey(occurrence.course.title)
                if (marked.add(key)) {
                    when (attendance.marks[key to attendanceDate]) {
                        AttendanceStatus.Present -> present++
                        AttendanceStatus.Absent -> absent++
                        AttendanceStatus.Leave -> onLeave++
                        null -> Unit
                    }
                }
            }
        }
        perWeek = weeks.asList()
        perDay = days.asList()
        earlyMorningSessions = early
        eveningSessions = evening
        weekendSessions = days[5] + days[6]
        classDays = teachingDays
        totalPeriods = periods
        doneSessions = completed
        courses = totals.map { (title, counts) -> CourseTermStat(title, counts.total, counts.done) }
            .sortedWith(compareByDescending<CourseTermStat> { it.total }.thenBy { it.title })
        attended = present
        missed = absent
        leave = onLeave
    }

    internal fun filterBy(filter: ClassFilter): TermStats = when (filter) {
        ClassFilter.All -> this
        else -> subset(sessions.filter { it.matches(filter) })
    }

    fun forWeek(week: Int): TermStats {
        require(week in 1..perWeek.size)
        // The timetable is already in date order. Slice it without copying the sessions.
        val start = (0 until (week - 1)).sumOf { perWeek[it] }
        return subset(sessions.subList(start, start + perWeek[week - 1]))
    }

    private fun subset(items: List<StatSession>) = TermStats(firstMonday, today, items, attendance, perWeek.size)
}

fun computeTermStats(
    courses: List<CourseItem>,
    termStart: LocalDate?,
    today: LocalDate,
    lastWeek: Int,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    attendance: AttendanceData,
    timing: TermTimingProfile? = null,
    time: LocalTime = LocalTime.MAX,
): TermStats? {
    if (termStart == null || lastWeek <= 0) return null
    val active = courses.filterNot { it.hidden || it.reminderOnly || it.purged }
    val firstDay = termStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val sessions = buildList {
        if (active.isEmpty()) return@buildList
        val index = CourseOccurrenceIndex(active, timing, termStart, overrides, holidayCalendar)
        for (day in 0 until lastWeek * 7) {
            val date = firstDay.plusDays(day.toLong())
            for (lesson in index.on(date)) {
                val done = date < today || (date == today && (lesson.end ?: LocalTime.MAX) <= time)
                add(StatSession(lesson, day / 7 + 1, done))
            }
        }
    }
    return TermStats(firstDay, today, sessions, attendance, lastWeek)
}

/** Same week bounds as the picker: only fall back to the default length for undated courses. */
fun termLastWeek(courses: List<CourseItem>, extraWeeks: Int, minimum: Int): Int {
    val last = courses.asSequence().filterNot { it.hidden || it.reminderOnly || it.purged }
        .mapNotNull { it.weeks.maxOrNull() }.maxOrNull() ?: minimum
    return (last.coerceAtLeast(1).toLong() + extraWeeks.coerceAtLeast(0)).coerceAtMost(520).toInt()
}
