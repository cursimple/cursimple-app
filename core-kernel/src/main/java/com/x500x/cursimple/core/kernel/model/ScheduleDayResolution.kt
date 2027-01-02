package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate

/** Resolved [sourceDate] for one day; holidays suppress classes and reminders. */
data class ScheduleDayResolution(
    val date: LocalDate,
    val sourceDate: LocalDate,
    val isHoliday: Boolean,
    val holidayName: String?,
    val holidayNameRes: Int? = null,
    /** Mark make-up workdays that replace otherwise nonworking days. */
    val isMakeUpWorkday: Boolean = false,
    val makeUpNodeRange: IntRange? = null,
) {
    fun sourceDateFor(course: CourseItem): LocalDate? = resolveCourseSource(date, course, sourceDate, makeUpNodeRange)
}

/**
 * Apply manual day declarations, then explicit make-up overrides, then downloaded or bundled
 * holidays. Course cancellations do not redefine the day's holiday status.
 */
fun resolveScheduleDay(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
): ScheduleDayResolution = resolveScheduleDay(date, matchingTemporaryScheduleOverride(date, overrides), holidayCalendar)

fun resolveScheduleDay(
    date: LocalDate,
    makeUp: TemporaryScheduleOverride?,
    holidayCalendar: HolidayCalendarSettings,
): ScheduleDayResolution {
    val userEntry = holidayCalendar.userEntryOn(date)
    val effectiveEntry = when {
        userEntry != null -> userEntry
        makeUp != null -> null
        else -> holidayCalendar.syncedEntryOn(date) ?: holidayCalendar.builtInEntryOn(date)
    }
    val holiday = effectiveEntry?.kind == HolidayEntryKind.Holiday
    // Only mark workday overrides when the original day was nonworking.
    val makeUpWorkday = effectiveEntry?.kind == HolidayEntryKind.Workday &&
        date.dayOfWeek.value >= 6
    return ScheduleDayResolution(
        date = date,
        sourceDate = if (holiday) date else makeUp?.sourceDateFor(date) ?: date,
        isHoliday = holiday,
        holidayName = if (holiday) effectiveEntry?.name?.takeIf { it.isNotBlank() } else null,
        holidayNameRes = when {
            !holiday || userEntry != null -> null
            else -> builtInHolidayNameResOn(date) ?: effectiveEntry?.name?.let(::holidayNameResOfName)
        },
        isMakeUpWorkday = makeUpWorkday,
        makeUpNodeRange = if (holiday) null else makeUp?.makeUpNodeRange(),
    )
}

/**
 * Resolve source-week course coverage, moves and cancellations. [includeCancelled] supports
 * restoration UI; null [termStartDate] disables week filtering.
 */
private val courseNodeOrder = compareBy<CourseItem>({ it.time.startNode }, { it.time.endNode })

fun coursesScheduledOn(
    date: LocalDate,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    termStartDate: LocalDate?,
    includeCancelled: Boolean = false,
): List<CourseItem> =
    scheduledCourses(resolveScheduleDay(date, overrides, holidayCalendar), courses, overrides, termStartDate, includeCancelled, null)

/**
 * Weekday and override indexes for one multi-day pass over the same course list.
 * The first course with an id is the one a move copies, matching a forward scan.
 */
class ScheduledCourseQuery(
    private val courses: List<CourseItem>,
    private val overrides: List<TemporaryScheduleOverride>,
    private val termStartDate: LocalDate?,
) {
    private val scan = ScheduleScan(courses, overrides)

    fun resolve(date: LocalDate, holidayCalendar: HolidayCalendarSettings): ScheduleDayResolution =
        scan.resolve(date, holidayCalendar)

    fun coursesOn(day: ScheduleDayResolution, includeCancelled: Boolean = false): List<CourseItem> =
        scheduledCourses(day, courses, overrides, termStartDate, includeCancelled, scan)

    fun forEachOn(
        day: ScheduleDayResolution,
        includeCancelled: Boolean = false,
        stop: (() -> Boolean)? = null,
        visit: (CourseItem) -> Unit,
    ) {
        forEachScheduledCourse(day, courses, overrides, termStartDate, includeCancelled, scan, stop) { course, _, _ ->
            visit(course)
        }
    }

    fun isMovedAway(date: LocalDate, courseId: String): Boolean = scan.isMovedAway(date, courseId)

    fun isCancelled(date: LocalDate, course: CourseItem): Boolean = scan.cancels(date, course)

    /** Moved-in courses in override order. A holiday still receives them. */
    fun coursesMovedIn(date: LocalDate): List<Pair<CourseItem, LocalDate>> {
        val rules = scan.movesTargeting(date)
        if (rules.isEmpty()) return emptyList()
        return coursesMovedToWithOrigin(
            date,
            rules,
            courseById = scan.courseById::get,
            isOriginallyActive = { course, from ->
                termStartDate == null || course.isActiveInTermWeekNumber(resolveTermWeekNumber(termStartDate, from))
            },
        )
    }
}

/** True when any course scheduled on one of [dayCount] days from [first] matches [predicate]. */
fun anyCourseScheduledDuring(
    first: LocalDate,
    dayCount: Int,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    termStartDate: LocalDate?,
    predicate: (CourseItem) -> Boolean,
): Boolean {
    if (dayCount <= 0 || courses.isEmpty()) return false
    val query = ScheduledCourseQuery(courses, overrides, termStartDate)
    var hit = false
    val stop = { hit }
    for (offset in 0 until dayCount) {
        val day = query.resolve(first.plusDays(offset.toLong()), holidayCalendar)
        query.forEachOn(day, stop = stop) { course ->
            if (predicate(course)) hit = true
        }
        if (hit) return true
    }
    return false
}

private fun scheduledCourses(
    day: ScheduleDayResolution,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    termStartDate: LocalDate?,
    includeCancelled: Boolean,
    scan: ScheduleScan?,
): List<CourseItem> {
    val result = ArrayList<CourseItem>()
    forEachScheduledCourse(day, courses, overrides, termStartDate, includeCancelled, scan) { course, _, _ ->
        result.add(course)
    }
    if (result.size > 1) result.sortWith(courseNodeOrder)
    return result
}

internal inline fun forEachScheduledCourse(
    day: ScheduleDayResolution,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    termStartDate: LocalDate?,
    includeCancelled: Boolean,
    scan: ScheduleScan? = null,
    noinline stop: (() -> Boolean)? = null,
    visit: (CourseItem, LocalDate, Int?) -> Unit,
) {
    if (stop?.invoke() == true) return
    val date = day.date
    val changes = if (scan != null) scan.changesOn(date) else overrides.any { it.changesIndividualCoursesOn(date) }
    if (!day.isHoliday) {
        val sourceWeek = termStartDate?.let { resolveTermWeekNumber(it, day.sourceDate) }
        val ownWeek = if (day.makeUpNodeRange == null) sourceWeek else termStartDate?.let { resolveTermWeekNumber(it, date) }
        val sourceWeekday = day.sourceDate.dayOfWeek.value
        // A partial swap needs both weekdays in original order, including ties and duplicate IDs.
        val indexed = scan != null && day.makeUpNodeRange == null
        val candidates = if (indexed) scan.coursesForWeekday(sourceWeekday) else courses
        val targetWeekday = date.dayOfWeek.value
        val onlySourceWeekday = day.makeUpNodeRange == null || day.sourceDate == date
        for (course in candidates) {
            if (stop?.invoke() == true) return
            if (!indexed) {
                val weekday = course.time.dayOfWeek
                if (onlySourceWeekday) {
                    if (weekday != sourceWeekday) continue
                } else if (weekday != sourceWeekday && weekday != targetWeekday) {
                    continue
                }
            }
            val source = if (indexed) day.sourceDate else day.sourceDateFor(course) ?: continue
            val week = if (source == day.sourceDate) sourceWeek else ownWeek
            if (week != null && !course.isActiveInTermWeekNumber(week)) continue
            if (changes && movedAway(scan, date, course, overrides)) continue
            if (changes && !includeCancelled && cancelled(scan, date, course, overrides)) continue
            visit(course, source, week)
        }
    }
    if (stop?.invoke() == true || !changes) return
    val rules = scan?.movesTargeting(date) ?: overrides
    if (rules.isEmpty()) return
    for (rule in rules) {
        if (stop?.invoke() == true) return
        if (rule.type != TemporaryScheduleOverrideType.MoveCourse || rule.target != date) continue
        val from = rule.source ?: continue
        val courseId = rule.moveCourseId ?: continue
        val original = if (scan != null) scan.courseById[courseId] else courses.firstOrNull { it.id == courseId }
        if (original == null) continue
        val fromWeek = termStartDate?.let { resolveTermWeekNumber(it, from) }
        if (fromWeek != null && !original.isActiveInTermWeekNumber(fromWeek)) continue
        val moved = materializeMovedCourse(original, date, rule) ?: continue
        if (includeCancelled || !cancelled(scan, date, moved, overrides)) {
            visit(moved, from, fromWeek)
        }
    }
}

private fun movedAway(
    scan: ScheduleScan?,
    date: LocalDate,
    course: CourseItem,
    overrides: List<TemporaryScheduleOverride>,
): Boolean = if (scan != null) scan.isMovedAway(date, course.id) else isCourseMovedAwayFrom(date, course, overrides)

private fun cancelled(
    scan: ScheduleScan?,
    date: LocalDate,
    course: CourseItem,
    overrides: List<TemporaryScheduleOverride>,
): Boolean = if (scan != null) scan.cancels(date, course) else isCourseTemporarilyCancelled(date, course, overrides)

/**
 * One pass over temporary overrides. Later make-up rules still win, including a legacy weekday
 * range that follows an explicit date. [rulesTouching] keeps original order.
 */
class ScheduleAdjustmentIndex internal constructor(
    overrides: List<TemporaryScheduleOverride>,
    indexTouches: Boolean,
) {
    constructor(overrides: List<TemporaryScheduleOverride>) : this(overrides, indexTouches = true)

    private val explicitMakeUp = HashMap<LocalDate, RankedRule>()
    private val legacyMakeUps = ArrayList<RankedRule>()
    private val touching = HashMap<LocalDate, MutableList<RankedRule>>()
    private val longCancels = ArrayList<RankedRule>()

    init {
        overrides.forEachIndexed { index, rule ->
            when (rule.type) {
                TemporaryScheduleOverrideType.MakeUp -> indexMakeup(index, rule)
                TemporaryScheduleOverrideType.MoveCourse -> if (indexTouches) indexMove(index, rule)
                TemporaryScheduleOverrideType.CancelCourse -> if (indexTouches) indexCancel(index, rule)
            }
        }
    }

    fun resolve(date: LocalDate, holidayCalendar: HolidayCalendarSettings): ScheduleDayResolution =
        resolveScheduleDay(date, makeupOn(date), holidayCalendar)

    fun changesOn(date: LocalDate): Boolean {
        if (date in touching) return true
        for (ranked in longCancels) if (ranked.rule.targets(date)) return true
        return false
    }

    fun rulesTouching(date: LocalDate): List<TemporaryScheduleOverride> {
        val local = touching[date]
        if (longCancels.isEmpty()) return local.toRules()
        val extra = ArrayList<RankedRule>()
        for (ranked in longCancels) if (ranked.rule.targets(date)) extra.add(ranked)
        if (extra.isEmpty()) return local.toRules()
        if (local.isNullOrEmpty()) return extra.toRules()
        val merged = ArrayList<TemporaryScheduleOverride>(local.size + extra.size)
        var left = 0
        var right = 0
        while (left < local.size && right < extra.size) {
            if (local[left].index <= extra[right].index) merged.add(local[left++].rule) else merged.add(extra[right++].rule)
        }
        while (left < local.size) merged.add(local[left++].rule)
        while (right < extra.size) merged.add(extra[right++].rule)
        return merged
    }

    private fun makeupOn(date: LocalDate): TemporaryScheduleOverride? {
        val exact = explicitMakeUp[date]
        var bestIndex = exact?.index ?: -1
        var best = exact?.rule
        for (ranked in legacyMakeUps) {
            if (ranked.index <= bestIndex) continue
            val first = ranked.rule.firstTarget ?: continue
            val last = ranked.rule.lastTarget ?: continue
            if (date < first || date > last) continue
            bestIndex = ranked.index
            best = ranked.rule
        }
        return best
    }

    private fun indexMakeup(index: Int, rule: TemporaryScheduleOverride) {
        val target = rule.target
        if (target != null || rule.source != null) {
            if (target != null && rule.source != null) explicitMakeUp[target] = RankedRule(index, rule)
            return
        }
        if (rule.sourceDayOfWeek !in 1..7 || rule.firstTarget == null || rule.lastTarget == null) return
        legacyMakeUps.add(RankedRule(index, rule))
    }

    private fun indexMove(index: Int, rule: TemporaryScheduleOverride) {
        val source = rule.source
        val target = rule.target
        if (source != null) addTouch(source, index, rule)
        if (target != null && target != source) addTouch(target, index, rule)
    }

    private fun indexCancel(index: Int, rule: TemporaryScheduleOverride) {
        val first = rule.firstTarget ?: return
        val last = rule.lastTarget ?: return
        if (rule.target != null || first == last) {
            addTouch(first, index, rule)
            return
        }
        val span = last.toEpochDay() - first.toEpochDay()
        if (span < 0 || span > 800) {
            longCancels.add(RankedRule(index, rule))
            return
        }
        var cursor = first
        while (!cursor.isAfter(last)) {
            addTouch(cursor, index, rule)
            cursor = cursor.plusDays(1)
        }
    }

    private fun addTouch(date: LocalDate, index: Int, rule: TemporaryScheduleOverride) {
        touching.getOrPut(date) { ArrayList(1) }.add(RankedRule(index, rule))
    }

    private fun List<RankedRule>?.toRules(): List<TemporaryScheduleOverride> =
        if (isNullOrEmpty()) emptyList() else map { it.rule }
}

private class RankedRule(val index: Int, val rule: TemporaryScheduleOverride)

/**
 * Make-ups are the only overrides that retarget a day. Moves and cancellations are grouped by
 * the date they touch so a term scan does not reread the whole list for every course.
 */
internal class ScheduleScan(
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
) {
    private val adjustments = ScheduleAdjustmentIndex(overrides, indexTouches = false)
    private val byWeekday = arrayOfNulls<ArrayList<CourseItem>>(8)
    val courseById = HashMap<String, CourseItem>(courses.size)
    private val movedAway = HashMap<LocalDate, HashSet<String>>()
    private val movesOn = HashMap<LocalDate, MutableList<TemporaryScheduleOverride>>()
    private val cancelsOn = HashMap<LocalDate, MutableList<TemporaryScheduleOverride>>()
    private val rangeCancels = ArrayList<TemporaryScheduleOverride>()

    init {
        for (course in courses) {
            if (course.id !in courseById) courseById[course.id] = course
            val day = course.time.dayOfWeek
            if (day in 1..7) {
                (byWeekday[day] ?: ArrayList<CourseItem>().also { byWeekday[day] = it }).add(course)
            }
        }
        for (rule in overrides) {
            when (rule.type) {
                TemporaryScheduleOverrideType.MoveCourse -> indexMove(rule)
                TemporaryScheduleOverrideType.CancelCourse -> indexCancel(rule)
                TemporaryScheduleOverrideType.MakeUp -> Unit
            }
        }
    }

    fun coursesForWeekday(weekday: Int): List<CourseItem> =
        if (weekday in 1..7) byWeekday[weekday].orEmpty() else emptyList()

    fun resolve(date: LocalDate, holidayCalendar: HolidayCalendarSettings): ScheduleDayResolution =
        adjustments.resolve(date, holidayCalendar)

    fun changesOn(date: LocalDate): Boolean {
        if (date in movedAway || date in movesOn || date in cancelsOn) return true
        for (rule in rangeCancels) if (rule.targets(date)) return true
        return false
    }

    fun isMovedAway(date: LocalDate, courseId: String): Boolean = movedAway[date]?.contains(courseId) == true

    fun movesTargeting(date: LocalDate): List<TemporaryScheduleOverride> = movesOn[date].orEmpty()

    fun cancels(date: LocalDate, course: CourseItem): Boolean {
        val listed = cancelsOn[date]
        if (listed != null) {
            for (rule in listed) if (rule.cancelsCourseOn(date, course)) return true
        }
        for (rule in rangeCancels) if (rule.cancelsCourseOn(date, course)) return true
        return false
    }

    private fun indexMove(rule: TemporaryScheduleOverride) {
        val source = rule.source
        val target = rule.target
        if (target != null) {
            movesOn.getOrPut(target) { ArrayList(1) }.add(rule)
        }
        val courseId = rule.moveCourseId
        if (source != null && courseId != null) {
            movedAway.getOrPut(source) { HashSet() }.add(courseId)
        }
    }

    private fun indexCancel(rule: TemporaryScheduleOverride) {
        val first = rule.firstTarget ?: return
        val last = rule.lastTarget ?: return
        if (rule.target != null || first == last) {
            cancelsOn.getOrPut(first) { ArrayList(1) }.add(rule)
            return
        }
        val span = last.toEpochDay() - first.toEpochDay()
        if (span < 0 || span > 800) {
            rangeCancels.add(rule)
            return
        }
        var cursor = first
        while (!cursor.isAfter(last)) {
            cancelsOn.getOrPut(cursor) { ArrayList(1) }.add(rule)
            cursor = cursor.plusDays(1)
        }
    }
}
