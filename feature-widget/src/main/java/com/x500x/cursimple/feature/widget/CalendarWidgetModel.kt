package com.x500x.cursimple.feature.widget

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseEndWarning
import com.x500x.cursimple.core.kernel.model.courseEndWarning
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

internal enum class CalendarWidgetMode { Week, Month }

internal data class CalendarCourseBlock(
    val id: String,
    val title: String,
    val location: String,
    val startNode: Int,
    val endNode: Int,
    val isExam: Boolean,
    val colorSeed: String,
    val inactive: Boolean,
    val endWarning: CourseEndWarning = CourseEndWarning.None,
    val lane: Int = 0,
    val laneCount: Int = 1,
)

internal data class CalendarDay(
    val date: LocalDate,
    val isToday: Boolean,
    val onHoliday: Boolean,
    val makeUpWorkday: Boolean,
    val courses: List<CourseItem>,
    val eventCount: Int,
    val weekIndex: Int? = null,
    val courseEndWarningMode: com.x500x.cursimple.core.kernel.model.CourseEndWarningMode = com.x500x.cursimple.core.kernel.model.CourseEndWarningMode.Off,
) {
    val hasExam: Boolean get() = !onHoliday && courses.any { it.category == CourseCategory.Exam }
    val classCount: Int get() = if (onHoliday) 0 else courses.count { it.category != CourseCategory.Exam }
}

/** One timing-profile row with its current localized or user-defined label. */
internal data class CalendarRow(
    val startNode: Int,
    val endNode: Int,
    val label: String,
    val startTime: String,
    val endTime: String = "",
)

internal data class CalendarWeekData(
    val days: List<CalendarDay>,
    val blocks: List<List<CalendarCourseBlock>>,
    val rows: List<CalendarRow>,
    val currentRows: Set<Int> = emptySet(),
) {
    /**
     * Resolve span rows around timing gaps by the nearest containing start and end boundaries.
     */
    fun rowSpanOf(block: CalendarCourseBlock): IntRange? {
        val top = rows.indexOfFirst { it.endNode >= block.startNode }.takeIf { it >= 0 } ?: return null
        val bottom = rows.indexOfLast { it.startNode <= block.endNode }.takeIf { it >= 0 } ?: return null
        return if (bottom >= top) top..bottom else null
    }
}

internal data class CalendarMonthData(
    val month: YearMonth,
    val days: List<CalendarDay>,
) {
    val rows: Int get() = days.size / 7
    fun inMonth(day: CalendarDay): Boolean = day.date.year == month.year && day.date.monthValue == month.monthValue
}

internal fun weekStartOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

internal fun monthGridDates(month: YearMonth): List<LocalDate> {
    val first = weekStartOf(month.atDay(1))
    val last = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    return List((last.toEpochDay() - first.toEpochDay()).toInt() + 1) { first.plusDays(it.toLong()) }
}

/** Hide empty weekends only when no classes, events or workday overrides require them. */
internal fun visibleWeekDays(days: List<CalendarDay>, weekendVisible: Boolean): List<CalendarDay> {
    if (weekendVisible) return days
    for (index in 5 until days.size) {
        val day = days[index]
        if (day.courses.isNotEmpty() || day.eventCount > 0 || day.makeUpWorkday) return days
    }
    return days.take(5)
}

/**
 * Use sorted timing rows and localized labels; pad uncovered course periods and limit empty
 * default rows.
 */
internal fun calendarRows(
    profileSlots: List<ClassSlotTime>,
    days: List<CalendarDay>,
    labelOf: (slot: ClassSlotTime, index: Int) -> String,
    fallbackLabel: (node: Int) -> String,
    maxDefaultRows: Int = 10,
): List<CalendarRow> {
    val lastCourseNode = days.maxOfOrNull { day -> day.courses.maxOfOrNull { it.time.endNode } ?: 0 } ?: 0
    val sorted = profileSlots.sortedWith(
        compareBy({ looseClock(it.startTime) ?: LocalTime.MAX }, { it.startNode }, { it.endNode }),
    )
    val base = sorted.mapIndexed { index, slot ->
        CalendarRow(slot.startNode, slot.endNode, labelOf(slot, index + 1), slot.startTime.trim(), slot.endTime.trim())
    }
    val coveredMax = sorted.maxOfOrNull { it.endNode } ?: 0
    val extraUntil = if (base.isEmpty()) maxOf(lastCourseNode, maxDefaultRows) else lastCourseNode
    val extras = (coveredMax + 1..extraUntil).map { node -> CalendarRow(node, node, fallbackLabel(node), "") }
    val all = base + extras
    val lastNeeded = all.indexOfLast { it.startNode <= lastCourseNode }
    val keep = maxOf(lastNeeded + 1, minOf(all.size, maxDefaultRows), minOf(all.size, MIN_CALENDAR_ROWS))
    return all.take(keep)
}

private const val MIN_CALENDAR_ROWS = 4

/** Highlight only actual timing intervals in the current week; class breaks remain unmarked. */
internal fun calendarCurrentRows(rows: List<CalendarRow>, days: List<CalendarDay>, now: LocalTime): Set<Int> {
    val today = days.firstOrNull { it.isToday } ?: return emptySet()
    if (today.onHoliday) return emptySet()
    return rows.indices.filterTo(linkedSetOf()) { index ->
        val start = looseClock(rows[index].startTime)
        val end = looseClock(rows[index].endTime)
        start != null && end != null && end.isAfter(start) && !now.isBefore(start) && now.isBefore(end)
    }
}

internal fun calendarBlocksOf(day: CalendarDay): List<CalendarCourseBlock> {
    val sorted = day.courses
        .filter { it.time.startNode >= 1 && it.time.endNode >= it.time.startNode }
        .sortedWith(compareBy({ it.time.startNode }, { -it.time.endNode }, { it.title }))
    return buildList {
        val laneEnds = mutableListOf<Int>()
        val cluster = mutableListOf<CalendarCourseBlock>()
        var clusterEnd = 0

        fun finishCluster() {
            // All connected overlaps share a column subdivision, even where some lanes are empty.
            cluster.forEach { add(it.copy(laneCount = laneEnds.size)) }
            cluster.clear()
            laneEnds.clear()
        }

        for (course in sorted) {
            if (course.time.startNode > clusterEnd) finishCluster()
            clusterEnd = maxOf(clusterEnd, course.time.endNode)
            val lane = laneEnds.indexOfFirst { end -> end < course.time.startNode }
                .takeIf { it >= 0 } ?: laneEnds.size
            if (lane == laneEnds.size) laneEnds += course.time.endNode else laneEnds[lane] = course.time.endNode
            cluster += CalendarCourseBlock(
                id = course.id,
                title = course.title,
                location = course.location,
                startNode = course.time.startNode,
                endNode = course.time.endNode,
                isExam = course.category == CourseCategory.Exam,
                colorSeed = course.title,
                inactive = day.onHoliday,
                endWarning = courseEndWarning(day.weekIndex, course.weeks, day.courseEndWarningMode),
                lane = lane,
            )
        }
        finishCluster()
    }
}

/** Show only markers present in the displayed week. */
internal data class CalendarWeekLegend(
    val events: Boolean,
    val exam: Boolean,
    val holiday: Boolean,
    val makeUp: Boolean,
    val endFinal: Boolean = false,
    val endNear: Boolean = false,
) {
    val isEmpty: Boolean get() = !events && !exam && !holiday && !makeUp && !endFinal && !endNear
}

internal fun CalendarWeekData.legend(): CalendarWeekLegend {
    var events = false
    var holiday = false
    var makeUp = false
    for (day in days) {
        if (day.eventCount > 0) events = true
        if (day.onHoliday) holiday = true
        if (day.makeUpWorkday) makeUp = true
    }
    var exam = false
    var endFinal = false
    var endNear = false
    for (dayBlocks in blocks) {
        for (block in dayBlocks) {
            if (block.inactive) continue
            if (block.isExam) exam = true
            if (block.endWarning == CourseEndWarning.FinalWeek) endFinal = true
            else if (block.endWarning == CourseEndWarning.NearEnd) endNear = true
        }
    }
    return CalendarWeekLegend(events, exam, holiday, makeUp, endFinal, endNear)
}

internal fun looseClock(raw: String): LocalTime? {
    val colon = raw.indexOf(':')
    if (colon <= 0 || raw.indexOf(':', colon + 1) >= 0) return null
    val hour = raw.substring(0, colon).trim().toIntOrNull() ?: return null
    val minute = raw.substring(colon + 1).trim().toIntOrNull() ?: return null
    return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
}
