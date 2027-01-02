package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.ScheduledCourseQuery
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.resolveScheduleDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class CourseSessionProgress(val current: Int?, val total: Int)

internal enum class SessionProgressEmphasis { Normal, SecondToLastSession, FinalSession }

/** Highlight the last two meetings of a course: enlarge the second-to-last, and enlarge + red-bold the final. */
internal fun courseSessionEmphasis(progress: CourseSessionProgress?): SessionProgressEmphasis {
    val current = progress?.current ?: return SessionProgressEmphasis.Normal
    val total = progress.total
    if (total <= 0) return SessionProgressEmphasis.Normal
    return when (total - current) {
        0 -> SessionProgressEmphasis.FinalSession
        1 -> SessionProgressEmphasis.SecondToLastSession
        else -> SessionProgressEmphasis.Normal
    }
}

private val sessionOrder = compareBy<CourseItem>({ it.time.startNode }, { it.time.endNode }, { it.id })

/** Chronological meetings for counts and deadlines. Both exclude even moved-in classes on a holiday. */
internal inline fun forEachCourseMeeting(
    courses: List<CourseItem>,
    first: LocalDate,
    days: Long,
    termStart: LocalDate?,
    overrides: List<TemporaryScheduleOverride>,
    calendar: HolidayCalendarSettings,
    visit: (LocalDate, CourseItem) -> Unit,
) {
    if (courses.isEmpty()) return
    if (overrides.isEmpty()) {
        val byDay = courses.groupBy { it.time.dayOfWeek }
        val firstWeek = termStart?.let { resolveTermWeekNumber(it, first) }
        for (offset in 0L until days) {
            val fromMonday = first.dayOfWeek.ordinal + offset
            val candidates = byDay[(fromMonday % 7).toInt() + 1] ?: continue
            val week = firstWeek?.plus((fromMonday / 7).toInt())
            var date: LocalDate? = null
            for (course in candidates) {
                if (week != null && !course.isActiveInTermWeekNumber(week)) continue
                if (date == null) {
                    date = first.plusDays(offset)
                    if (calendar != HolidayCalendarSettings.NONE && resolveScheduleDay(date, overrides, calendar).isHoliday) break
                }
                visit(date, course)
            }
        }
        return
    }
    // A move can land on any weekday. A holiday still drops that day, including classes moved onto it.
    val query = ScheduledCourseQuery(courses, overrides, termStart)
    val seen = hashSetOf<Triple<String, Int, Int>>()
    for (offset in 0L until days) {
        val date = first.plusDays(offset)
        val day = query.resolve(date, calendar)
        if (calendar != HolidayCalendarSettings.NONE && day.isHoliday) continue
        val lessons = query.coursesOn(day)
        if (lessons.isEmpty()) continue
        seen.clear()
        for (course in lessons) {
            if (lessons.size == 1 || seen.add(Triple(course.id, course.time.startNode, course.time.endNode))) visit(date, course)
        }
    }
}

/** Count meetings, not periods, through the same rescheduling rules as the timetable. */
internal fun courseSessionProgress(
    selected: CourseItem,
    selectedDate: LocalDate,
    courses: List<CourseItem>,
    termStartDate: LocalDate?,
    maxWeekCount: Int,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    includeHolidays: Boolean = true,
): CourseSessionProgress? {
    if (termStartDate == null) return null
    val title = selected.title.trim()
    val matching = courses.filter { !it.hidden && !it.reminderOnly && it.title.trim() == title && it.category == selected.category }
        .distinctBy { it.id }
    if (matching.isEmpty()) return CourseSessionProgress(null, 0)
    val lastWeek = maxOf(1, maxWeekCount, matching.maxOf { it.weeks.maxOrNull() ?: 1 })
    // A swap can refer to a source beyond the term even when its destination is in the term.
    val sourceCourses = if (overrides.isEmpty() || matching.none { it.weeks.isEmpty() }) matching else {
        val allWeeks = (1..lastWeek).toList()
        matching.map { if (it.weeks.isEmpty()) it.copy(weeks = allWeeks) else it }
    }
    val firstDay = termStartDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val calendar = if (includeHolidays) HolidayCalendarSettings.NONE else holidayCalendar
    var total = 0
    var before = 0
    var found = false
    forEachCourseMeeting(sourceCourses, firstDay, lastWeek * 7L, termStartDate, overrides, calendar) { date, course ->
        total++
        if (date < selectedDate) before++
        if (date == selectedDate) {
            val order = sessionOrder.compare(course, selected)
            if (order < 0) before++
            if (order == 0) found = true
        }
    }
    return CourseSessionProgress(if (found) before + 1 else null, total)
}
