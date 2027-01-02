package com.x500x.cursimple.app.reminder

import com.x500x.cursimple.core.data.AutoSilenceMode
import com.x500x.cursimple.core.data.AutoSilenceSession
import com.x500x.cursimple.core.data.InterruptionFilterValues
import com.x500x.cursimple.core.data.RingerModeValues
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.ScheduleAdjustmentIndex
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.coursesMovedTo
import com.x500x.cursimple.core.kernel.model.endLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.courseIdMovedAwayOn
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberStarted
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.typedClock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ClassBlock(
    val start: LocalDateTime,
    val end: LocalDateTime,
)

sealed interface AutoSilenceDecision {
    data class Enter(val block: ClassBlock) : AutoSilenceDecision

    object Keep : AutoSilenceDecision

    object Restore : AutoSilenceDecision

    object Idle : AutoSilenceDecision
}

/** Merge short gaps to avoid repeatedly switching between adjacent classes. */
const val DEFAULT_CLASS_BLOCK_MERGE_GAP_MINUTES = 20L

const val AUTO_SILENCE_EXPIRY_GRACE_MILLIS = 2 * 60 * 1000L

/** Absolute silence duration cap; restore regardless of schedule state. */
const val AUTO_SILENCE_MAX_SESSION_MILLIS = 6 * 60 * 60 * 1000L

const val AUTO_SILENCE_CLOCK_REWIND_TOLERANCE_MILLIS = 60 * 1000L

/** Resolve real class intervals after holiday, cancellation and swap rules. */
fun resolveClassBlocks(
    date: LocalDate,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile,
    termStart: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    mergeGapMinutes: Long = DEFAULT_CLASS_BLOCK_MERGE_GAP_MINUTES,
    adjustments: ScheduleAdjustmentIndex? = null,
): List<ClassBlock> {
    val index = adjustments ?: ScheduleAdjustmentIndex(overrides)
    val day = index.resolve(date, holidayCalendar)
    val termWeek = resolveTermWeekNumber(termStart, day.sourceDate)
    if (!isTermWeekNumberStarted(termWeek)) return emptyList()
    val dayRules = index.rulesTouching(date)
    val movedIn = if (dayRules.isEmpty()) emptyList() else {
        var courseById: HashMap<String, CourseItem>? = null
        coursesMovedTo(
            date = date,
            overrides = dayRules,
            courseById = { id ->
                val map = courseById ?: HashMap<String, CourseItem>(courses.size).also { built ->
                    for (course in courses) if (course.id !in built) built[course.id] = course
                    courseById = built
                }
                map[id]
            },
            isOriginallyActive = { course, from ->
                course.isActiveInTermWeekNumber(resolveTermWeekNumber(termStart, from))
            },
        )
    }
    if (day.isHoliday) {
        if (movedIn.isEmpty()) return emptyList()
        val holidayBlocks = ArrayList<ClassBlock>(movedIn.size)
        for (course in movedIn) {
            if (!isCourseTemporarilyCancelled(date, course, dayRules)) {
                course.classInterval(timingProfile)?.toBlockOn(date)?.let(holidayBlocks::add)
            }
        }
        return mergeClassBlocks(holidayBlocks, mergeGapMinutes)
    }
    val movedAwayIds: Set<String> = if (dayRules.isEmpty()) emptySet() else buildSet {
        for (rule in dayRules) rule.courseIdMovedAwayOn(date)?.let { add(it) }
    }
    val ownWeek = if (day.makeUpNodeRange == null) termWeek else resolveTermWeekNumber(termStart, date)
    val intervals = ArrayList<ClassBlock>()
    for (course in courses) {
        // Per-course source-day resolution handles mixed schedules after partial swaps.
        val source = day.sourceDateFor(course) ?: continue
        if (course.id in movedAwayIds) continue
        if (!course.isActiveInTermWeekNumber(if (source == day.sourceDate) termWeek else ownWeek)) continue
        if (dayRules.isNotEmpty() && isCourseTemporarilyCancelled(date, course, dayRules)) continue
        course.classInterval(timingProfile)?.toBlockOn(date)?.let(intervals::add)
    }
    for (course in movedIn) {
        if (!isCourseTemporarilyCancelled(date, course, dayRules)) {
            course.classInterval(timingProfile)?.toBlockOn(date)?.let(intervals::add)
        }
    }
    return mergeClassBlocks(intervals, mergeGapMinutes)
}

fun mergeClassBlocks(
    blocks: List<ClassBlock>,
    mergeGapMinutes: Long = DEFAULT_CLASS_BLOCK_MERGE_GAP_MINUTES,
): List<ClassBlock> {
    if (blocks.isEmpty()) return emptyList()
    val sorted = blocks.sortedWith(compareBy({ it.start }, { it.end }))
    val merged = mutableListOf<ClassBlock>()
    var current = sorted.first()
    for (index in 1 until sorted.size) {
        val next = sorted[index]
        if (!next.start.isAfter(current.end.plusMinutes(mergeGapMinutes))) {
            if (next.end.isAfter(current.end)) {
                current = current.copy(end = next.end)
            }
        } else {
            merged += current
            current = next
        }
    }
    merged += current
    return merged
}

fun activeClassBlockAt(now: LocalDateTime, blocks: List<ClassBlock>): ClassBlock? =
    blocks.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }

fun nextClassBoundaryAfter(now: LocalDateTime, blocks: List<ClassBlock>): LocalDateTime? {
    var best: LocalDateTime? = null
    for (block in blocks) {
        if (block.start.isAfter(now) && (best == null || block.start.isBefore(best))) best = block.start
        if (block.end.isAfter(now) && (best == null || block.end.isBefore(best))) best = block.end
    }
    return best
}

/** Restore whenever disabled or outside class while a saved state exists. */
fun decideAutoSilence(
    now: LocalDateTime,
    nowMillis: Long,
    blocks: List<ClassBlock>,
    session: AutoSilenceSession,
    featureEnabled: Boolean,
): AutoSilenceDecision {
    if (session.active) {
        if (!featureEnabled) return AutoSilenceDecision.Restore
        return if (activeClassBlockAt(now, blocks) == null) {
            AutoSilenceDecision.Restore
        } else {
            AutoSilenceDecision.Keep
        }
    }
    if (!featureEnabled) return AutoSilenceDecision.Idle
    if (nowMillis < session.suppressedUntilMillis) return AutoSilenceDecision.Idle
    val block = activeClassBlockAt(now, blocks) ?: return AutoSilenceDecision.Idle
    return AutoSilenceDecision.Enter(block)
}

/** Expire saved state by timestamps alone, even if schedule data is unavailable. */
fun isAutoSilenceSessionExpired(session: AutoSilenceSession, nowMillis: Long): Boolean {
    if (!session.active) return false
    if (session.plannedEndAtMillis > 0L &&
        nowMillis > session.plannedEndAtMillis + AUTO_SILENCE_EXPIRY_GRACE_MILLIS
    ) {
        return true
    }
    if (session.startedAtMillis > 0L) {
        if (nowMillis - session.startedAtMillis > AUTO_SILENCE_MAX_SESSION_MILLIS) return true
        if (session.startedAtMillis - nowMillis > AUTO_SILENCE_CLOCK_REWIND_TOLERANCE_MILLIS) return true
    }
    return false
}

fun resolveRingerModeToApply(mode: AutoSilenceMode, currentRingerMode: Int): Int? = when (mode) {
    AutoSilenceMode.Silent -> RingerModeValues.SILENT.takeIf {
        currentRingerMode == RingerModeValues.NORMAL || currentRingerMode == RingerModeValues.VIBRATE
    }

    AutoSilenceMode.Vibrate ->
        RingerModeValues.VIBRATE.takeIf { currentRingerMode == RingerModeValues.NORMAL }

    AutoSilenceMode.DoNotDisturb -> null
}

/** Use priority-only DND, never total silence. */
fun resolveInterruptionFilterToApply(mode: AutoSilenceMode, currentFilter: Int): Int? = when (mode) {
    AutoSilenceMode.DoNotDisturb ->
        InterruptionFilterValues.PRIORITY.takeIf { currentFilter == InterruptionFilterValues.ALL }

    AutoSilenceMode.Silent, AutoSilenceMode.Vibrate -> null
}

/**
 * Restore only if the current mode still matches the app's applied mode; preserve user changes.
 */
fun resolveRingerModeToRestore(session: AutoSilenceSession, currentRingerMode: Int): Int? {
    if (session.appliedRingerMode == RingerModeValues.UNKNOWN) return null
    if (session.previousRingerMode == RingerModeValues.UNKNOWN) return null
    if (currentRingerMode != session.appliedRingerMode) return null
    if (currentRingerMode == session.previousRingerMode) return null
    return session.previousRingerMode
}

fun resolveInterruptionFilterToRestore(session: AutoSilenceSession, currentFilter: Int): Int? {
    if (session.appliedInterruptionFilter == InterruptionFilterValues.UNKNOWN) return null
    if (session.previousInterruptionFilter == InterruptionFilterValues.UNKNOWN) return null
    if (currentFilter != session.appliedInterruptionFilter) return null
    if (currentFilter == session.previousInterruptionFilter) return null
    return session.previousInterruptionFilter
}

private data class ClassInterval(val start: LocalTime, val end: LocalTime)

private fun ClassInterval.toBlockOn(date: LocalDate): ClassBlock =
    ClassBlock(start = LocalDateTime.of(date, start), end = LocalDateTime.of(date, end))

/** Typed course times first, then timing-profile slots, then any lone reminder times. */
private fun CourseItem.classInterval(timingProfile: TermTimingProfile): ClassInterval? {
    typedClock()?.let { (start, end) -> return ClassInterval(start = start, end = end) }
    val first = timingProfile.slotContaining(time.startNode)
    val last = if (time.endNode == time.startNode) first else timingProfile.slotContaining(time.endNode)
    val start = first?.startLocalTimeOrNull() ?: first?.startTime?.let(::parseLocalTime)
        ?: reminderStartTime?.let(::parseLocalTime)
        ?: return null
    val end = last?.endLocalTimeOrNull() ?: last?.endTime?.let(::parseLocalTime)
        ?: reminderEndTime?.let(::parseLocalTime)
        ?: return null
    if (!end.isAfter(start)) return null
    return ClassInterval(start = start, end = end)
}

private fun TermTimingProfile.slotContaining(node: Int): ClassSlotTime? =
    slotTimes.firstOrNull { node in it.startNode..it.endNode }

private fun parseLocalTime(raw: String): LocalTime? =
    runCatching { LocalTime.parse(raw.trim()) }.getOrNull()
