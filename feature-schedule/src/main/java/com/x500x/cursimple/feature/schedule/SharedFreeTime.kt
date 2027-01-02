package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.data.widget.MAX_SLOT_NODE
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseOccurrenceIndex
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduledCourseOccurrence
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import com.x500x.cursimple.core.kernel.model.slotsCovering
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.typedClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** A comparison never writes the other person's data into the local timetable. */
data class SharedTimetable(
    val courses: List<CourseItem>,
    val termStart: LocalDate?,
    val termName: String? = null,
    val timingSlots: List<ClassSlotTime> = emptyList(),
)

internal data class ComparisonBlock(
    val startNode: Int,
    val endNode: Int,
    val mine: List<ScheduledCourseOccurrence>,
    val theirs: List<ScheduledCourseOccurrence>,
) {
    val free get() = mine.isEmpty() && theirs.isEmpty()
    val length get() = endNode - startNode + 1
}

internal data class OutsideLesson(val lesson: ScheduledCourseOccurrence, val mine: Boolean)

internal data class ComparisonDay(
    val date: LocalDate,
    val blocks: List<ComparisonBlock>,
    val outside: List<OutsideLesson>,
    val free: List<ComparisonBlock>,
    val freeCount: Int,
)

internal data class ComparisonWeek(
    val days: List<ComparisonDay>,
    val periods: Int,
    val slots: List<ClassSlotTime>,
) {
    val freeCount = days.sumOf { it.freeCount }
}

/** Compare on the viewer's period axis. Shared clocks take precedence over the sender's period numbers. */
internal fun compareWeek(
    date: LocalDate,
    mine: SharedTimetable,
    theirs: SharedTimetable?,
    overrides: List<TemporaryScheduleOverride> = emptyList(),
    calendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    periodCount: Int? = null,
): ComparisonWeek {
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val slots = mine.timingSlots.ifEmpty { theirs?.timingSlots.orEmpty() }
    val myProfile = TermTimingProfile(mine.termStart?.toString().orEmpty(), slots)
    val otherStart = theirs?.termStart ?: mine.termStart
    val theirProfile = theirs?.let { TermTimingProfile(otherStart?.toString().orEmpty(), it.timingSlots.ifEmpty { slots }) }
    val own = mine.courses.filterNot { it.purged || it.hidden || it.reminderOnly }
    val other = theirs?.courses.orEmpty().filterNot { it.purged || it.hidden || it.reminderOnly }
    val visibleSlots = slots.filter { it.startNode in 1..MAX_SLOT_NODE && it.endNode in it.startNode..MAX_SLOT_NODE }
    val sameHours = theirs == null || theirs.timingSlots.isEmpty() || theirs.timingSlots == slots
    val clocks = visibleSlots.mapNotNull { slot ->
        val from = slot.startLocalTimeOrNull() ?: return@mapNotNull null
        val to = slot.endLocalTimeOrNull() ?: return@mapNotNull null
        if (from < to) Bell(slot.startNode, slot.endNode, from, to) else null
    }.sortedBy { it.first }
    val profileEnd = visibleSlots.maxOfOrNull { it.endNode }
    val complete = profileEnd != null && (1..profileEnd).all { node -> clocks.any { node in it.first..it.last } }
    // Keep an unclocked timetable's row count stable across weeks. A sender's period 12
    // with a known clock may be our period 9 and must not add three fictitious rows.
    var lastNode = periodCountOf(profileEnd)
    for (course in own) {
        if (!complete || course.typedClock() == null) lastNode = maxOf(lastNode, course.time.endNode)
    }
    for (course in other) {
        if (course.time.endNode <= lastNode) continue
        if (complete && course.typedClock() != null) continue
        if (!complete || sameHours || theirProfile == null || !theirProfile.hasClockFor(course)) {
            lastNode = course.time.endNode
        }
    }
    val ownIndex = CourseOccurrenceIndex(own, myProfile, mine.termStart, overrides, calendar)
    val otherIndex = theirs?.let {
        CourseOccurrenceIndex(other, theirProfile, otherStart, emptyList(), HolidayCalendarSettings.NONE)
    }
    val resolved = List(7) { offset ->
        val day = monday.plusDays(offset.toLong())
        val a = ownIndex.on(day)
        val b = otherIndex?.on(day).orEmpty()
        for (lesson in a) {
            if (lesson.sourceDate != day) lastNode = maxOf(lastNode, lesson.course.time.endNode)
        }
        a to b
    }
    val periods = periodCount?.coerceAtLeast(0) ?: lastNode.coerceAtMost(MAX_SLOT_NODE)
    val days = resolved.mapIndexed { offset, (a, b) ->
        mergeDay(monday.plusDays(offset.toLong()), a, b, clocks, periods, sameHours, complete)
    }
    return ComparisonWeek(days, periods, visibleSlots)
}

private fun TermTimingProfile.hasClockFor(course: CourseItem): Boolean {
    val slots = slotsCovering(course.time.startNode, course.time.endNode)
    val from = slots.firstOrNull { course.time.startNode in it.value.startNode..it.value.endNode }
        ?.value?.startLocalTimeOrNull() ?: return false
    val to = slots.firstOrNull { course.time.endNode in it.value.startNode..it.value.endNode }
        ?.value?.endLocalTimeOrNull() ?: return false
    return from < to
}

private data class Bell(val first: Int, val last: Int, val start: LocalTime, val end: LocalTime)

private fun mergeDay(
    date: LocalDate,
    mine: List<ScheduledCourseOccurrence>,
    theirs: List<ScheduledCourseOccurrence>,
    clocks: List<Bell>,
    periods: Int,
    sameHours: Boolean,
    complete: Boolean,
): ComparisonDay {
    val outside = mutableListOf<OutsideLesson>()
    val splitAfter = BooleanArray(periods + 1)
    fun index(courses: List<ScheduledCourseOccurrence>, isMine: Boolean): Array<MutableList<ScheduledCourseOccurrence>?> {
        val rows = arrayOfNulls<MutableList<ScheduledCourseOccurrence>>(periods + 1)
        for (lesson in courses) {
            var first = Int.MAX_VALUE
            var last = 0
            val start = lesson.start
            val end = lesson.end
            // A single bell entry can cover several nodes. Never expand a local one-period
            // class to the whole bell entry unless it actually carries an explicit clock.
            if (start != null && end != null && ((!isMine && !sameHours) || lesson.course.typedClock() != null)) {
                var previous: Bell? = null
                for (bell in clocks) {
                    if (bell.end <= start) {
                        previous = bell
                        continue
                    }
                    if (bell.start >= end) break
                    first = minOf(first, bell.first)
                    last = maxOf(last, bell.last)
                }
                if (last == 0 && complete) {
                    // An actual class during lunch must neither block a morning period nor
                    // let us offer one continuous free interval spanning that class.
                    outside.add(OutsideLesson(lesson, isMine))
                    previous?.let { bell ->
                        if (bell.last <= periods) splitAfter[bell.last] = true
                    }
                    continue
                }
            }
            if (last == 0) {
                first = lesson.course.time.startNode
                last = lesson.course.time.endNode
            }
            for (node in maxOf(1, first)..minOf(last, periods)) {
                val cell = rows[node] ?: mutableListOf<ScheduledCourseOccurrence>().also { rows[node] = it }
                cell.add(lesson)
            }
        }
        return rows
    }
    val a = index(mine, isMine = true)
    val b = index(theirs, isMine = false)
    val blocks = buildList {
        var start = 1
        while (start <= periods) {
            var end = start
            while (end < periods && !splitAfter[end] && a[end + 1] == a[start] && b[end + 1] == b[start]) end++
            add(ComparisonBlock(start, end, a[start].orEmpty(), b[start].orEmpty()))
            start = end + 1
        }
    }
    if (outside.size > 1) outside.sortBy { it.lesson.start }
    val free = blocks.filterTo(ArrayList()) { it.free }
    return ComparisonDay(date, blocks, outside, free, free.sumOf { it.length })
}

/** A run of periods on one day that neither person has a class in. */
data class FreeRun(val date: LocalDate, val startNode: Int, val endNode: Int)

fun sharedFreeRuns(
    mine: List<CourseItem>,
    myTermStart: LocalDate?,
    theirs: List<CourseItem>,
    theirTermStart: LocalDate?,
    weekMonday: LocalDate,
    periodCount: Int,
): List<FreeRun> = compareWeek(
    weekMonday, SharedTimetable(mine, myTermStart), SharedTimetable(theirs, theirTermStart), periodCount = periodCount,
).days.flatMap { day -> day.free.map { FreeRun(day.date, it.startNode, it.endNode) } }

fun busyTitlesOn(date: LocalDate, courses: List<CourseItem>, termStart: LocalDate?, periodCount: Int): List<String?> {
    val titles = arrayOfNulls<String>(periodCount)
    val lessons = scheduledCourseOccurrencesOn(date, courses.filterNot { it.purged }, null, termStart, emptyList(), HolidayCalendarSettings.NONE)
    for (lesson in lessons) {
        val time = lesson.course.time
        for (node in maxOf(1, time.startNode)..minOf(periodCount, time.endNode)) {
            if (titles[node - 1] == null) titles[node - 1] = lesson.title
        }
    }
    return titles.asList()
}

fun periodCountOf(maxNodeFromProfile: Int?): Int = (maxNodeFromProfile ?: 0).takeIf { it > 0 } ?: DEFAULT_PERIOD_COUNT

const val DEFAULT_PERIOD_COUNT = 12
