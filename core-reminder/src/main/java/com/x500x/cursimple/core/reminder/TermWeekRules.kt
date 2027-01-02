package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.ScheduleDayResolution
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.ScheduleAdjustmentIndex
import com.x500x.cursimple.core.kernel.model.cancelsCourseOn
import com.x500x.cursimple.core.kernel.model.courseIdMovedAwayOn
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.forEachTargetDate
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import java.time.LocalDate

private const val MAX_TERM_WEEK = 60
private val fullTermWeeks = (1..MAX_TERM_WEEK).toList()
private val EMPTY_ADJUSTMENTS = ScheduleAdjustmentIndex(emptyList())

/** Monday of the week that contains [termStart]. Same anchor as [resolveTermWeekNumber]. */
internal fun termWeekMonday(termStart: LocalDate): LocalDate =
    termStart.minusDays(termStart.dayOfWeek.ordinal.toLong())

internal fun termWeekDateFromMonday(termMonday: LocalDate, termWeek: Int, dayOfWeek: Int): LocalDate =
    termMonday.plusDays((termWeek - 1L) * 7L + (dayOfWeek - 1L))

/** Resolve a weekday within the teaching week anchored to the term's first Monday. */
internal fun termWeekDate(termStart: LocalDate, termWeek: Int, dayOfWeek: Int): LocalDate =
    termWeekDateFromMonday(termWeekMonday(termStart), termWeek, dayOfWeek)

internal fun CourseItem.isActiveOnSourceDate(termStart: LocalDate, sourceDate: LocalDate): Boolean =
    isActiveInTermWeekNumber(resolveTermWeekNumber(termStart, sourceDate))

internal fun CourseItem.termWeekNumbers(): List<Int> = weeks.ifEmpty { fullTermWeeks }

/** Move and cancel rules for one day, grouped once for every course on that day. */
internal class DayCourseAdjustments private constructor(
    private val date: LocalDate,
    private val movedAwayIds: Set<String>,
    private val cancels: List<TemporaryScheduleOverride>,
    private val movesIn: List<TemporaryScheduleOverride>,
    private val movesInById: Map<String, List<TemporaryScheduleOverride>>,
) {
    val hasMovesIn: Boolean get() = movesIn.isNotEmpty()

    fun cancelled(course: CourseItem): Boolean {
        for (rule in cancels) if (rule.cancelsCourseOn(date, course)) return true
        return false
    }

    fun movedAway(courseId: String): Boolean = courseId in movedAwayIds

    fun movesInFor(courseId: String): List<TemporaryScheduleOverride>? = movesInById[courseId]

    fun movedIn(
        courseById: (String) -> CourseItem?,
        isOriginallyActive: (CourseItem, LocalDate) -> Boolean,
    ): List<Pair<CourseItem, LocalDate>> =
        if (movesIn.isEmpty()) emptyList() else coursesMovedToWithOrigin(date, movesIn, courseById, isOriginallyActive)

    companion object {
        private val EMPTY = DayCourseAdjustments(LocalDate.MIN, emptySet(), emptyList(), emptyList(), emptyMap())

        fun of(date: LocalDate, overrides: List<TemporaryScheduleOverride>): DayCourseAdjustments {
            if (overrides.isEmpty()) return EMPTY
            var away: HashSet<String>? = null
            var cancelRules: ArrayList<TemporaryScheduleOverride>? = null
            var incoming: ArrayList<TemporaryScheduleOverride>? = null
            var byId: HashMap<String, MutableList<TemporaryScheduleOverride>>? = null
            for (rule in overrides) {
                when (rule.type) {
                    TemporaryScheduleOverrideType.MoveCourse -> {
                        rule.courseIdMovedAwayOn(date)?.let { (away ?: HashSet<String>().also { away = it }).add(it) }
                        val courseId = rule.moveCourseId
                        if (courseId != null && rule.targetDate.isNotEmpty() && rule.firstTarget == date) {
                            (incoming ?: ArrayList<TemporaryScheduleOverride>().also { incoming = it }).add(rule)
                            (byId ?: HashMap<String, MutableList<TemporaryScheduleOverride>>().also { byId = it })
                                .getOrPut(courseId) { ArrayList(1) }
                                .add(rule)
                        }
                    }
                    TemporaryScheduleOverrideType.CancelCourse ->
                        (cancelRules ?: ArrayList<TemporaryScheduleOverride>().also { cancelRules = it }).add(rule)
                    TemporaryScheduleOverrideType.MakeUp -> Unit
                }
            }
            if (away == null && cancelRules == null && incoming == null) return EMPTY
            return DayCourseAdjustments(
                date = date,
                movedAwayIds = away ?: emptySet(),
                cancels = cancelRules ?: emptyList(),
                movesIn = incoming ?: emptyList(),
                movesInById = byId ?: emptyMap(),
            )
        }
    }
}

internal fun CourseItem.atWeekLocation(week: Int): CourseItem {
    val resolved = locationForWeek(week)
    return if (location == resolved) this else copy(location = resolved)
}

internal class ReminderDay(
    private val resolution: ScheduleDayResolution,
    val courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    val termStart: LocalDate,
    private val overrideTarget: Boolean,
) {
    val date: LocalDate = resolution.date
    val week: Int = resolveTermWeekNumber(termStart, date)
    private val sourceWeek: Int = if (date == resolution.sourceDate) week else resolveTermWeekNumber(termStart, resolution.sourceDate)
    val adjustments: DayCourseAdjustments = DayCourseAdjustments.of(date, overrides)
    private var cachedDateText: String? = null
    val dateText: String get() = cachedDateText ?: date.toString().also { cachedDateText = it }

    fun regularWeek(course: CourseItem): Int? {
        val source = resolution.sourceDateFor(course) ?: return null
        val activeWeek = if (source == resolution.sourceDate) sourceWeek else week
        return activeWeek.takeIf { course.isActiveInTermWeekNumber(it) }
    }

    fun withinCourseDates(course: CourseItem): Boolean = overrideTarget || course.weeks.isNotEmpty() || week <= MAX_TERM_WEEK
}

internal fun reminderDays(
    schedule: TermSchedule,
    termStart: LocalDate,
    fromDate: LocalDate,
    throughDate: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    holidays: HolidayCalendarSettings,
    policy: ReminderDayPolicy,
): List<ReminderDay> {
    if (throughDate < fromDate) return emptyList()
    val courses = schedule.dailySchedules.flatMap { it.courses }
    if (courses.isEmpty()) return emptyList()
    val adjustments = if (overrides.isEmpty()) EMPTY_ADJUSTMENTS else ScheduleAdjustmentIndex(overrides)
    val byDay = courses.groupBy { it.time.dayOfWeek }
    val targets: Set<LocalDate> = if (overrides.isEmpty()) {
        emptySet()
    } else {
        HashSet<LocalDate>().also { set ->
            for (rule in overrides) rule.forEachTargetDate(fromDate, throughDate, set::add)
        }
    }
    // Course dates join [dates] later. [targets] must stay the override dates only.
    val dates = HashSet(targets)
    val termMonday = termWeekMonday(termStart)
    val firstWeek = resolveTermWeekNumber(termStart, fromDate)
    val lastWeek = if (throughDate == LocalDate.MAX) Int.MAX_VALUE else resolveTermWeekNumber(termStart, throughDate)
    for ((weekday, items) in byDay) {
        var seenMask = 0L
        var extraWeeks: HashSet<Int>? = null
        for (course in items) {
            for (week in course.termWeekNumbers()) {
                if (week !in firstWeek..lastWeek) continue
                val newlySeen = if (week in 1..64) {
                    val bit = 1L shl (week - 1)
                    (seenMask and bit == 0L).also { seenMask = seenMask or bit }
                } else {
                    (extraWeeks ?: HashSet<Int>().also { extraWeeks = it }).add(week)
                }
                if (!newlySeen) continue
                val date = termWeekDateFromMonday(termMonday, week, weekday)
                if (date >= fromDate && date <= throughDate) dates.add(date)
            }
        }
    }
    return dates.sorted().mapNotNull { date ->
        val day = adjustments.resolve(date, holidays)
        if (policy.suppresses(date, day)) return@mapNotNull null
        val changes = adjustments.rulesTouching(date)
        val candidates = if (day.makeUpNodeRange != null || changes.any { it.type == TemporaryScheduleOverrideType.MoveCourse }) {
            courses
        } else byDay[day.sourceDate.dayOfWeek.value].orEmpty()
        if (candidates.isEmpty()) null else ReminderDay(day, candidates, changes, termStart, date in targets)
    }
}

internal fun courseOccurrenceDates(
    course: CourseItem,
    termStart: LocalDate,
    fromDate: LocalDate,
    temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    dayPolicy: ReminderDayPolicy = ReminderDayPolicy(),
): List<LocalDate> {
    val termMonday = termWeekMonday(termStart)
    val adjustments = if (temporaryScheduleOverrides.isEmpty()) {
        EMPTY_ADJUSTMENTS
    } else {
        ScheduleAdjustmentIndex(temporaryScheduleOverrides)
    }
    val seen = HashSet<LocalDate>()
    val result = ArrayList<LocalDate>()
    fun accept(date: LocalDate) {
        if (date.isBefore(fromDate) || !seen.add(date)) return
        val day = adjustments.resolve(date, holidayCalendar)
        if (dayPolicy.suppresses(date, day)) return
        val touching = adjustments.rulesTouching(date)
        if (touching.isNotEmpty()) {
            if (isCourseTemporarilyCancelled(date, course, touching) ||
                isCourseMovedAwayFrom(date, course, touching)
            ) return
            // Moved courses retain original-day coverage; explicit workdays override holidays, manual muting does not.
            val movedHere = coursesMovedToWithOrigin(
                date = date,
                overrides = touching,
                courseById = { id -> course.takeIf { it.id == id } },
            ).firstOrNull()
            if (movedHere != null) {
                if (course.isActiveOnSourceDate(termStart, movedHere.second)) result.add(date)
                return
            }
        }
        // Partial swaps resolve source dates by each course's periods.
        val courseSource = day.sourceDateFor(course) ?: return
        if (course.isActiveOnSourceDate(termStart, courseSource)) result.add(date)
    }
    for (week in course.termWeekNumbers()) {
        accept(termWeekDateFromMonday(termMonday, week, course.time.dayOfWeek))
    }
    for (rule in temporaryScheduleOverrides) {
        rule.forEachTargetDate(fromDate, action = ::accept)
    }
    return result
}
