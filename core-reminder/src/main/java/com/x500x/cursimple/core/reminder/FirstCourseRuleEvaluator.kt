package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.slotFor
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberActive
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.startLocalTime
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.endLocalTime
import com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope
import com.x500x.cursimple.core.reminder.model.ReminderAction
import com.x500x.cursimple.core.reminder.model.ReminderActionType
import com.x500x.cursimple.core.reminder.model.ReminderCondition
import com.x500x.cursimple.core.reminder.model.ReminderConditionMode
import com.x500x.cursimple.core.reminder.model.ReminderConditionType
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderDayPeriod
import com.x500x.cursimple.core.reminder.model.ReminderNodeRange
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderTimeRange
import java.time.LocalDate
import java.time.LocalTime
import java.util.IdentityHashMap

internal class FirstCourseRuleEvaluator {
    fun expandAll(
        rules: List<ReminderRule>,
        days: List<ReminderDay>,
        timingProfile: TermTimingProfile,
        customOccupancies: List<ReminderCustomOccupancy>,
    ): List<ReminderPlanTarget> {
        if (rules.isEmpty()) return emptyList()
        val slots = IdentityHashMap<CourseItem, ClassSlotTime>()
        val boundIds = rules.mapNotNullTo(hashSetOf()) { it.courseId?.takeIf(String::isNotBlank) }
        val boundOnly = rules.all { !it.courseId.isNullOrBlank() }
        val targets = List(rules.size) { mutableListOf<ReminderPlanTarget>() }
        for (day in days) {
            val occurrences = day.courses.mapNotNull { course ->
                if (boundOnly && course.id !in boundIds) return@mapNotNull null
                if (!day.withinCourseDates(course)) return@mapNotNull null
                if (isCourseTemporarilyCancelled(day.date, course, day.overrides) ||
                    isCourseMovedAwayFrom(day.date, course, day.overrides)
                ) return@mapNotNull null
                val moved = if (!day.hasMoves) null else coursesMovedToWithOrigin(
                    day.date, day.overrides, courseById = { id -> course.takeIf { it.id == id } },
                ).firstOrNull()
                val week = if (moved == null) day.regularWeek(course) ?: return@mapNotNull null else {
                    resolveTermWeek(day.termStart, moved.second).takeIf { course.isActiveInTermWeek(it) } ?: return@mapNotNull null
                }
                val originalSlot = slots.getOrPut(course) { timingProfile.slotFor(course) ?: return@mapNotNull null }
                val slot = moved?.first?.let { timingProfile.slotFor(it) } ?: originalSlot
                if (slot.startLocalTimeOrNull() == null) return@mapNotNull null
                CourseOccurrence((moved?.first ?: course).atWeekLocation(week), week, slot, course)
            }
            if (occurrences.isEmpty()) continue
            val byId = if (boundIds.isEmpty()) emptyMap() else occurrences.groupBy { it.course.id }
            rules.forEachIndexed { index, rule ->
                val scoped = if (rule.courseId.isNullOrBlank()) occurrences else byId[rule.courseId].orEmpty()
                if (scoped.isEmpty()) return@forEachIndexed
                val selected = if (rule.usesLegacyFirstCourseShape()) {
                    selectLegacy(rule, scoped)
                } else {
                    selectFlexible(rule, scoped, customOccupancies, day)
                } ?: return@forEachIndexed
                targets[index].add(ReminderPlanTarget(rule, selected.course, day.date, selected.slot))
            }
        }
        return targets.flatten()
    }

    private fun selectLegacy(
        rule: ReminderRule,
        occurrences: List<CourseOccurrence>,
    ): CourseOccurrence? {
        if (rule.period == null) return null
        var first: CourseOccurrence? = null
        for (occurrence in occurrences) {
            val time = occurrence.course.time
            if (rule.mutedNodeRanges.any { it.overlaps(time.startNode, time.endNode) }) return null
            if (rule.includesCourseInLegacyPeriod(occurrence.course, occurrence.slot.startLocalTime()) &&
                (first == null || occurrenceOrder.compare(occurrence, first) < 0)
            ) {
                first = occurrence
            }
        }
        return first
    }

    private fun selectFlexible(
        rule: ReminderRule,
        occurrences: List<CourseOccurrence>,
        customOccupancies: List<ReminderCustomOccupancy>,
        day: ReminderDay,
    ): CourseOccurrence? {
        val baseScope = rule.firstCourseCandidate ?: rule.legacyCandidateScope()
        val context = FirstCourseEvaluationContext(
            rule = rule,
            date = day.date,
            termWeek = day.week,
            dayOccurrences = occurrences,
            candidateOccurrences = occurrences.filter { it.matchesScope(baseScope, day.date, !rule.courseId.isNullOrBlank()) },
            activeOccupancies = customOccupancies.filter { it.pluginId == rule.pluginId && it.isActiveOn(day.date, day.termStart) },
        )
        if (!context.conditionsMatch()) return null
        return context.applyActions(baseScope)
    }

    private fun FirstCourseEvaluationContext.conditionsMatch(): Boolean {
        if (rule.conditions.isEmpty()) return true
        return when (rule.conditionMode) {
            ReminderConditionMode.All -> rule.conditions.all { it.matches(this) }
            ReminderConditionMode.Any -> rule.conditions.any { it.matches(this) }
        }
    }

    private fun FirstCourseEvaluationContext.applyActions(
        baseScope: FirstCourseCandidateScope,
    ): CourseOccurrence? {
        val actions = rule.actions.ifEmpty {
            listOf(ReminderAction(ReminderActionType.RemindFirstCandidate))
        }
        for (action in actions) {
            when (action.type) {
                ReminderActionType.Skip -> return null
                ReminderActionType.RemindFirstCandidate -> candidateOccurrences.earliest()?.let { return it }
                ReminderActionType.ContinueAfterNode -> {
                    val afterNode = action.afterNode ?: continue
                    candidateOccurrences
                        .filter { it.course.time.startNode > afterNode }
                        .earliest()
                        ?.let { return it }
                }
                ReminderActionType.ContinueAfterTime -> {
                    val afterTime = action.afterTime?.parseLocalTimeOrNull() ?: continue
                    candidateOccurrences
                        .filter { it.slot.startLocalTime().isAfter(afterTime) }
                        .earliest()
                        ?.let { return it }
                }
                ReminderActionType.UseCandidateScope -> {
                    val nextScope = action.candidateScope ?: baseScope
                    dayOccurrences
                        .filter { it.matchesScope(nextScope, date, !rule.courseId.isNullOrBlank()) }
                        .earliest()
                        ?.let { return it }
                }
            }
        }
        return null
    }

    private fun ReminderCondition.matches(context: FirstCourseEvaluationContext): Boolean {
        return when (type) {
            ReminderConditionType.CourseExistsInNodes -> nodeRange?.let { range ->
                context.dayOccurrences.any { it.course.overlaps(range) }
            } ?: false
            ReminderConditionType.CourseAbsentInNodes -> nodeRange?.let { range ->
                context.dayOccurrences.none { it.course.overlaps(range) }
            } ?: false
            ReminderConditionType.CourseExistsInTime -> timeRange?.let { range ->
                context.dayOccurrences.any { it.slot.overlaps(range) }
            } ?: false
            ReminderConditionType.CourseAbsentInTime -> timeRange?.let { range ->
                context.dayOccurrences.none { it.slot.overlaps(range) }
            } ?: false
            ReminderConditionType.OccupancyExists -> context.activeOccupancies.any { it.matchesOccupancyId(occupancyId) }
            ReminderConditionType.OccupancyAbsent -> context.activeOccupancies.none { it.matchesOccupancyId(occupancyId) }
            ReminderConditionType.OccupancyOverlapsCourse -> context.activeOccupancies
                .filter { it.matchesOccupancyId(occupancyId) }
                .any { occupancy -> context.dayOccurrences.any { occupancy.timeRange.overlaps(it.slot) } }
            ReminderConditionType.OccupancyBeforeCourse -> context.activeOccupancies
                .filter { it.matchesOccupancyId(occupancyId) }
                .any { occupancy ->
                    val end = occupancy.timeRange.endLocalTimeOrNull() ?: return@any false
                    context.candidateOccurrences.any { !end.isAfter(it.slot.startLocalTime()) }
                }
            ReminderConditionType.WeekdayMatches -> daysOfWeek.isEmpty() || context.date.dayOfWeek.value in daysOfWeek
            ReminderConditionType.WeekMatches -> isTermWeekNumberActive(context.termWeek, weeks)
            ReminderConditionType.DateMatches -> dates.isEmpty() || context.date.toString() in dates
            ReminderConditionType.CourseTextMatches -> {
                val needle = text?.takeIf { it.isNotBlank() } ?: return false
                context.dayOccurrences.any { occurrence ->
                    occurrence.course.title.contains(needle, ignoreCase = true) ||
                        occurrence.course.teacher.contains(needle, ignoreCase = true) ||
                        occurrence.course.location.contains(needle, ignoreCase = true)
                }
            }
        }
    }

    private fun CourseOccurrence.matchesScope(
        scope: FirstCourseCandidateScope,
        date: LocalDate,
        courseBound: Boolean = false,
    ): Boolean {
        if (!isTermWeekStarted(termWeek)) return false
        val selectedCourse = if (courseBound) sourceCourse else course
        val scopeDay = if (courseBound) selectedCourse.time.dayOfWeek else date.dayOfWeek.value
        if (scope.daysOfWeek.isNotEmpty() && scopeDay !in scope.daysOfWeek) return false
        if (scope.weeks.isNotEmpty() && termWeek !in scope.weeks) return false
        if (scope.includeDates.isNotEmpty() && date.toString() !in scope.includeDates) return false
        if (scope.excludeDates.isNotEmpty() && date.toString() in scope.excludeDates) return false
        scope.nodeRange?.let { if (!selectedCourse.overlaps(it)) return false }
        scope.timeRange?.let { if (!slot.overlaps(it)) return false }
        if (scope.categories.isNotEmpty() && course.category !in scope.categories) return false
        scope.titleContains?.takeIf { it.isNotBlank() }?.let {
            if (!course.title.contains(it, ignoreCase = true)) return false
        }
        scope.teacherContains?.takeIf { it.isNotBlank() }?.let {
            if (!course.teacher.contains(it, ignoreCase = true)) return false
        }
        scope.locationContains?.takeIf { it.isNotBlank() }?.let {
            if (!course.location.contains(it, ignoreCase = true)) return false
        }
        return true
    }

    private fun ReminderRule.legacyCandidateScope(): FirstCourseCandidateScope = FirstCourseCandidateScope(
        nodeRange = if (periodStartNode != null && periodEndNode != null) {
            ReminderNodeRange(periodStartNode, periodEndNode).normalized()
        } else {
            null
        },
        categories = emptyList(),
    )

    private fun ReminderRule.usesLegacyFirstCourseShape(): Boolean =
        firstCourseCandidate == null && conditions.isEmpty() && actions.isEmpty()

    private fun ReminderRule.includesCourseInLegacyPeriod(course: CourseItem, startTime: LocalTime): Boolean {
        val periodStart = periodStartNode
        val periodEnd = periodEndNode
        if (periodStart != null && periodEnd != null) {
            val normalizedStart = minOf(periodStart, periodEnd)
            val normalizedEnd = maxOf(periodStart, periodEnd)
            return course.time.startNode <= normalizedEnd && course.time.endNode >= normalizedStart
        }
        return period?.includes(startTime) == true
    }

    private fun ReminderDayPeriod.includes(time: LocalTime): Boolean = when (this) {
        ReminderDayPeriod.Morning -> time.isBefore(NOON)
        ReminderDayPeriod.Afternoon -> !time.isBefore(NOON) && time.isBefore(EVENING)
        ReminderDayPeriod.Evening -> !time.isBefore(EVENING)
    }

    private fun CourseItem.overlaps(range: ReminderNodeRange): Boolean =
        range.normalized().overlaps(time.startNode, time.endNode)

    private fun ClassSlotTime.overlaps(range: ReminderTimeRange): Boolean {
        val start = range.startLocalTimeOrNull() ?: return false
        val end = range.endLocalTimeOrNull() ?: return false
        return startLocalTime().isBefore(end) && endLocalTime().isAfter(start)
    }

    private fun ReminderTimeRange.overlaps(slot: ClassSlotTime): Boolean {
        val start = startLocalTimeOrNull() ?: return false
        val end = endLocalTimeOrNull() ?: return false
        return start.isBefore(slot.endLocalTime()) && end.isAfter(slot.startLocalTime())
    }

    private fun ReminderCustomOccupancy.isActiveOn(date: LocalDate, termStart: LocalDate): Boolean {
        val week = resolveTermWeek(termStart, date)
        if (!isTermWeekStarted(week)) return false
        if (daysOfWeek.isNotEmpty() && date.dayOfWeek.value !in daysOfWeek) return false
        if (weeks.isNotEmpty() && week !in weeks) return false
        if (includeDates.isNotEmpty() && date.toString() !in includeDates) return false
        if (excludeDates.isNotEmpty() && date.toString() in excludeDates) return false
        return true
    }

    private fun ReminderCustomOccupancy.matchesOccupancyId(id: String?): Boolean =
        id.isNullOrBlank() || occupancyId == id

    private fun List<CourseOccurrence>.earliest(): CourseOccurrence? = minWithOrNull(occurrenceOrder)

    private fun String.parseLocalTimeOrNull(): LocalTime? =
        runCatching { LocalTime.parse(this) }.getOrNull()

    private fun ReminderTimeRange.startLocalTimeOrNull(): LocalTime? = startTime.parseLocalTimeOrNull()

    private fun ReminderTimeRange.endLocalTimeOrNull(): LocalTime? = endTime.parseLocalTimeOrNull()

    private data class FirstCourseEvaluationContext(
        val rule: ReminderRule,
        val date: LocalDate,
        val termWeek: Int,
        val dayOccurrences: List<CourseOccurrence>,
        val candidateOccurrences: List<CourseOccurrence>,
        val activeOccupancies: List<ReminderCustomOccupancy>,
    )

    private data class CourseOccurrence(
        val course: CourseItem,
        val termWeek: Int,
        val slot: ClassSlotTime,
        val sourceCourse: CourseItem = course,
    )

    private companion object {
        val occurrenceOrder = compareBy<CourseOccurrence>(
            { it.slot.startLocalTime() }, { it.course.time.startNode }, { it.course.time.endNode },
            { it.course.title }, { it.course.id },
        )
        val NOON: LocalTime = LocalTime.NOON
        val EVENING: LocalTime = LocalTime.of(18, 0)
    }
}

internal data class ReminderPlanTarget(
    val rule: ReminderRule,
    val course: CourseItem,
    val courseDate: LocalDate,
    val slot: ClassSlotTime,
)
