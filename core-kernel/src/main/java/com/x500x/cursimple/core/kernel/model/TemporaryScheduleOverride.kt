package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@Serializable
data class TemporaryScheduleOverride(
    @SerialName("id") val id: String,
    @SerialName("type") val type: TemporaryScheduleOverrideType = TemporaryScheduleOverrideType.MakeUp,
    @SerialName("targetDate") val targetDate: String = "",
    @SerialName("sourceDate") val sourceDate: String = "",
    @SerialName("startDate") val startDate: String = "",
    @SerialName("endDate") val endDate: String = "",
    @SerialName("sourceDayOfWeek") val sourceDayOfWeek: Int? = null,
    @SerialName("cancelStartNode") val cancelStartNode: Int? = null,
    @SerialName("cancelEndNode") val cancelEndNode: Int? = null,
    @SerialName("cancelCourseId") val cancelCourseId: String? = null,
    /** Null interval bounds indicate a whole-day swap. */
    @SerialName("makeUpStartNode") val makeUpStartNode: Int? = null,
    @SerialName("makeUpEndNode") val makeUpEndNode: Int? = null,
    /** MoveCourse source and destination dates with target period bounds. */
    @SerialName("moveCourseId") val moveCourseId: String? = null,
    @SerialName("moveToStartNode") val moveToStartNode: Int? = null,
    @SerialName("moveToEndNode") val moveToEndNode: Int? = null,
) {
    @Transient internal val target: LocalDate? = parseOverrideDate(targetDate)
    @Transient internal val source: LocalDate? = parseOverrideDate(sourceDate)
    @Transient private val start: LocalDate? = parseOverrideDate(startDate)
    @Transient private val end: LocalDate? = parseOverrideDate(endDate)
    val firstTarget: LocalDate? get() = target ?: if (start != null && end != null) minOf(start, end) else null
    val lastTarget: LocalDate? get() = target ?: if (start != null && end != null) maxOf(start, end) else null
}

@Serializable
enum class TemporaryScheduleOverrideType {
    @SerialName("make_up")
    MakeUp,

    @SerialName("cancel_course")
    CancelCourse,

    /** Move one course without replacing other courses on either day. */
    @SerialName("move_course")
    MoveCourse,
}

fun TemporaryScheduleOverride.containsDate(date: LocalDate): Boolean {
    return sourceDateFor(date) != null
}

internal fun TemporaryScheduleOverride.targets(date: LocalDate): Boolean {
    return date >= (firstTarget ?: return false) && date <= (lastTarget ?: return false)
}

fun TemporaryScheduleOverride.changesIndividualCoursesOn(date: LocalDate): Boolean = when (type) {
    TemporaryScheduleOverrideType.MoveCourse -> source == date || target == date
    TemporaryScheduleOverrideType.CancelCourse -> targets(date)
    TemporaryScheduleOverrideType.MakeUp -> false
}

fun TemporaryScheduleOverride.sourceDateFor(date: LocalDate): LocalDate? {
    if (type != TemporaryScheduleOverrideType.MakeUp) return null

    if (target != null || source != null) return if (target == date) source else null

    val legacySourceDayOfWeek = sourceDayOfWeek?.takeIf { it in 1..7 } ?: return null
    if (date < (firstTarget ?: return null) || date > (lastTarget ?: return null)) return null
    // Legacy weekday records use a persisted Monday anchor, independent of display week start.
    return date
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .plusDays((legacySourceDayOfWeek - 1).toLong())
}

fun TemporaryScheduleOverride.targetDates(from: LocalDate = LocalDate.MIN, through: LocalDate = LocalDate.MAX): List<LocalDate> {
    val dates = ArrayList<LocalDate>()
    forEachTargetDate(from, through) { dates.add(it) }
    return dates.ifEmpty { emptyList() }
}

/** Visit the same inclusive dates as [targetDates], without building that list. */
fun TemporaryScheduleOverride.forEachTargetDate(
    from: LocalDate = LocalDate.MIN,
    through: LocalDate = LocalDate.MAX,
    action: (LocalDate) -> Unit,
) {
    val first = maxOf(firstTarget ?: return, from)
    val last = minOf(lastTarget ?: return, through)
    if (last < first) return
    if (last == first) {
        action(first)
        return
    }
    val days = ChronoUnit.DAYS.between(first, last).toInt()
    for (offset in 0..days) action(first.plusDays(offset.toLong()))
}

fun TemporaryScheduleOverride.cancelsCourseOn(date: LocalDate, course: CourseItem): Boolean {
    if (type != TemporaryScheduleOverrideType.CancelCourse) return false
    val requiredCourseId = cancelCourseId?.takeIf { it.isNotBlank() }
    if (requiredCourseId != null && requiredCourseId != course.id) return false
    val start = cancelStartNode ?: return false
    val end = cancelEndNode ?: start
    val normalizedStart = minOf(start, end)
    val normalizedEnd = maxOf(start, end)
    if (course.time.startNode > normalizedEnd || course.time.endNode < normalizedStart) return false
    return targets(date)
}

/** Null for whole-day swaps, otherwise the affected period interval. */
fun TemporaryScheduleOverride.makeUpNodeRange(): IntRange? {
    if (type != TemporaryScheduleOverrideType.MakeUp) return null
    val start = makeUpStartNode ?: makeUpEndNode ?: return null
    val end = makeUpEndNode ?: makeUpStartNode ?: return null
    return minOf(start, end)..maxOf(start, end)
}

/**
 * Resolve the course's source day under whole-day or partial swaps; null means no occurrence.
 */
fun temporaryScheduleCourseSourceDate(
    date: LocalDate,
    course: CourseItem,
    sourceDate: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
): LocalDate? {
    val range = if (sourceDate == date) null else matchingTemporaryScheduleOverride(date, overrides)?.makeUpNodeRange()
    return resolveCourseSource(date, course, sourceDate, range)
}

internal fun resolveCourseSource(date: LocalDate, course: CourseItem, sourceDate: LocalDate, range: IntRange?): LocalDate? {
    if (range == null || sourceDate == date) return sourceDate.takeIf { course.time.dayOfWeek == it.dayOfWeek.value }
    val inRange = course.time.startNode <= range.last && course.time.endNode >= range.first
    return when {
        inRange && course.time.dayOfWeek == sourceDate.dayOfWeek.value -> sourceDate
        !inRange && course.time.dayOfWeek == date.dayOfWeek.value -> date
        else -> null
    }
}

fun TemporaryScheduleOverride.moveToNodeRange(): IntRange? {
    if (type != TemporaryScheduleOverrideType.MoveCourse) return null
    val start = moveToStartNode ?: return null
    val end = moveToEndNode ?: start
    return minOf(start, end)..maxOf(start, end)
}

/** Course id moved away from [date], or null when this rule does not move a course off that date. */
fun TemporaryScheduleOverride.courseIdMovedAwayOn(date: LocalDate): String? =
    moveCourseId?.takeIf { type == TemporaryScheduleOverrideType.MoveCourse && source == date }

/** Suppress courses moved away from their original date to avoid duplicate appearances. */
fun isCourseMovedAwayFrom(
    date: LocalDate,
    course: CourseItem,
    overrides: List<TemporaryScheduleOverride>,
): Boolean = overrides.any { rule ->
    rule.type == TemporaryScheduleOverrideType.MoveCourse &&
        rule.moveCourseId == course.id &&
        rule.source == date
}

/** Whether [course] was individually moved into [date]. */
fun isCourseMovedTo(
    date: LocalDate,
    course: CourseItem,
    overrides: List<TemporaryScheduleOverride>,
): Boolean = overrides.any { rule ->
    rule.type == TemporaryScheduleOverrideType.MoveCourse &&
        rule.moveCourseId == course.id &&
        rule.target == date
}

internal fun materializeMovedCourse(
    course: CourseItem,
    date: LocalDate,
    rule: TemporaryScheduleOverride,
): CourseItem? {
    val start = rule.moveToStartNode ?: return null
    val end = rule.moveToEndNode ?: start
    val firstNode = minOf(start, end)
    val lastNode = maxOf(start, end)
    val changedPeriods = firstNode != course.time.startNode || lastNode != course.time.endNode
    return course.copy(
        time = course.time.copy(dayOfWeek = date.dayOfWeek.value, startNode = firstNode, endNode = lastNode),
        reminderStartTime = course.reminderStartTime.takeUnless { changedPeriods && !course.reminderOnly },
        reminderEndTime = course.reminderEndTime.takeUnless { changedPeriods && !course.reminderOnly },
    )
}

internal inline fun forEachCourseMovedTo(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    courseById: (String) -> CourseItem?,
    isOriginallyActive: (CourseItem, LocalDate) -> Boolean,
    visit: (CourseItem, LocalDate) -> Unit,
) {
    for (rule in overrides) {
        if (rule.type != TemporaryScheduleOverrideType.MoveCourse || rule.target != date) continue
        val from = rule.source ?: continue
        val courseId = rule.moveCourseId ?: continue
        val course = courseById(courseId) ?: continue
        if (!isOriginallyActive(course, from)) continue
        val moved = materializeMovedCourse(course, date, rule) ?: continue
        visit(moved, from)
    }
}

/**
 * Use [courseById] and original-day activity to materialize moved courses; skip missing or
 * inactive originals.
 */
fun coursesMovedTo(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    courseById: (String) -> CourseItem?,
    isOriginallyActive: (CourseItem, LocalDate) -> Boolean = { _, _ -> true },
): List<CourseItem> {
    if (overrides.isEmpty()) return emptyList()
    val result = ArrayList<CourseItem>()
    forEachCourseMovedTo(date, overrides, courseById, isOriginallyActive) { moved, _ -> result.add(moved) }
    return result
}

/** [coursesMovedTo] with source-date metadata for moved-course presentation. */
fun coursesMovedToWithOrigin(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
    courseById: (String) -> CourseItem?,
    isOriginallyActive: (CourseItem, LocalDate) -> Boolean = { _, _ -> true },
): List<Pair<CourseItem, LocalDate>> {
    if (overrides.isEmpty()) return emptyList()
    val result = ArrayList<Pair<CourseItem, LocalDate>>()
    forEachCourseMovedTo(date, overrides, courseById, isOriginallyActive) { moved, from -> result.add(moved to from) }
    return result
}

data class CourseMovePlan(
    val removeIds: List<String> = emptyList(),
    val upsert: TemporaryScheduleOverride? = null,
)

/**
 * Rewrite an existing move rather than chaining copies. Returning to natural date and periods
 * removes the override; naturalStartNode and naturalEndNode identify that original position.
 */
fun planCourseMove(
    overrides: List<TemporaryScheduleOverride>,
    courseId: String,
    from: LocalDate,
    to: LocalDate,
    toStartNode: Int,
    toEndNode: Int,
    naturalStartNode: Int,
    naturalEndNode: Int,
    newId: () -> String,
): CourseMovePlan {
    val backToNaturalNodes = toStartNode == naturalStartNode && toEndNode == naturalEndNode
    val movedIn = overrides.lastOrNull { rule ->
        rule.type == TemporaryScheduleOverrideType.MoveCourse &&
            rule.moveCourseId == courseId &&
            rule.target == from
    }
    if (movedIn != null) {
        val origin = movedIn.source ?: from
        if (to == origin && backToNaturalNodes) {
            return CourseMovePlan(removeIds = listOf(movedIn.id))
        }
        return CourseMovePlan(
            upsert = movedIn.copy(
                targetDate = to.toString(),
                moveToStartNode = toStartNode,
                moveToEndNode = toEndNode,
            ),
        )
    }
    if (to == from && backToNaturalNodes) return CourseMovePlan()
    return CourseMovePlan(
        upsert = TemporaryScheduleOverride(
            id = newId(),
            type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = from.toString(),
            targetDate = to.toString(),
            moveCourseId = courseId,
            moveToStartNode = toStartNode,
            moveToEndNode = toEndNode,
        ),
    )
}

/** Apply [removeIds] before [upserts]. */
data class CancelCoursePlan(
    val removeIds: List<String> = emptyList(),
    val upserts: List<TemporaryScheduleOverride> = emptyList(),
)

/** Cancel only [course] on [date]; simultaneous courses are unaffected. */
fun planCancelCourse(date: LocalDate, course: CourseItem, newId: () -> String): CancelCoursePlan =
    CancelCoursePlan(upserts = listOf(courseCancelRule(date, course, newId())))

/**
 * Restore one course while preserving others cancelled by legacy period rules. Multi-day legacy
 * rules cannot be split and return null.
 */
fun planRestoreCourse(
    date: LocalDate,
    course: CourseItem,
    dayCourses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
    newId: () -> String,
): CancelCoursePlan? {
    val matching = overrides.filter { it.cancelsCourseOn(date, course) }
    if (matching.isEmpty()) return CancelCoursePlan()
    if (matching.any { it.firstTarget != it.lastTarget }) return null
    val remaining = overrides - matching.toSet()
    val keepCancelled = matching
        .filter { it.cancelCourseId.isNullOrBlank() }
        .flatMap { rule -> dayCourses.filter { rule.cancelsCourseOn(date, it) } }
        .filter { it.id != course.id && !isCourseTemporarilyCancelled(date, it, remaining) }
        .distinctBy { it.id }
    return CancelCoursePlan(
        removeIds = matching.map { it.id },
        upserts = keepCancelled.map { courseCancelRule(date, it, newId()) },
    )
}

private fun courseCancelRule(date: LocalDate, course: CourseItem, id: String) = TemporaryScheduleOverride(
    id = id,
    type = TemporaryScheduleOverrideType.CancelCourse,
    targetDate = date.toString(),
    cancelCourseId = course.id,
    cancelStartNode = course.time.startNode,
    cancelEndNode = course.time.endNode,
)

fun matchingTemporaryScheduleOverride(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
): TemporaryScheduleOverride? {
    return overrides.lastOrNull { it.containsDate(date) }
}

fun resolveTemporaryScheduleSourceDate(
    date: LocalDate,
    overrides: List<TemporaryScheduleOverride>,
): LocalDate {
    return matchingTemporaryScheduleOverride(date, overrides)?.sourceDateFor(date) ?: date
}

fun isCourseTemporarilyCancelled(
    date: LocalDate,
    course: CourseItem,
    overrides: List<TemporaryScheduleOverride>,
): Boolean {
    return overrides.any { it.cancelsCourseOn(date, course) }
}

fun filterTemporaryCancelledCourses(
    date: LocalDate,
    courses: List<CourseItem>,
    overrides: List<TemporaryScheduleOverride>,
): List<CourseItem> {
    if (overrides.none { it.type == TemporaryScheduleOverrideType.CancelCourse }) return courses
    return courses.filterNot { course -> isCourseTemporarilyCancelled(date, course, overrides) }
}

fun weekdayLabel(dayOfWeek: Int): String = when (dayOfWeek) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    7 -> "周日"
    else -> "周$dayOfWeek"
}

private fun parseOverrideDate(value: String): LocalDate? =
    if (value.isEmpty()) null else runCatching { LocalDate.parse(value) }.getOrNull()
