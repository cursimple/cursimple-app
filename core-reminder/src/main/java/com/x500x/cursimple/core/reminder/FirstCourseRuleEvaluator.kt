package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.endLocalTime
import com.x500x.cursimple.core.kernel.model.isActiveInTermWeekNumber
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberActive
import com.x500x.cursimple.core.kernel.model.isTermWeekNumberStarted
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.slotFor
import com.x500x.cursimple.core.kernel.model.startLocalTime
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope
import com.x500x.cursimple.core.reminder.model.ReminderAction
import com.x500x.cursimple.core.reminder.model.ReminderActionType
import com.x500x.cursimple.core.reminder.model.ReminderCondition
import com.x500x.cursimple.core.reminder.model.ReminderConditionMode
import com.x500x.cursimple.core.reminder.model.ReminderConditionType
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderDayPeriod
import com.x500x.cursimple.core.reminder.model.ReminderNodeRange
import com.x500x.cursimple.core.reminder.model.ReminderPlan
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderTimeRange
import java.time.LocalTime
import java.time.ZoneId
import java.util.IdentityHashMap

internal class FirstCourseRuleEvaluator {
    fun expandAll(
        rules: List<ReminderRule>,
        days: List<ReminderDay>,
        timingProfile: TermTimingProfile,
        customOccupancies: List<ReminderCustomOccupancy>,
        zone: ZoneId,
    ): List<ReminderPlan> {
        if (rules.isEmpty() || days.isEmpty()) return emptyList()
        val slots = IdentityHashMap<CourseItem, ClassSlotTime>()
        val parsedTimes = HashMap<String, LocalTime?>()
        val boundIds = rules.mapNotNullTo(hashSetOf()) { it.courseId?.takeIf(String::isNotBlank) }
        val boundOnly = boundIds.size == rules.size && rules.all { !it.courseId.isNullOrBlank() }
        val prepared = rules.map { rule ->
            val legacy = rule.firstCourseCandidate == null && rule.conditions.isEmpty() && rule.actions.isEmpty()
            PreparedRule(
                rule = rule,
                legacy = legacy,
                courseBound = !rule.courseId.isNullOrBlank(),
                baseScope = if (legacy) null else (rule.firstCourseCandidate ?: rule.legacyCandidateScope()),
                usesOccupancy = customOccupancies.isNotEmpty() && rule.conditions.any { it.usesOccupancy() },
            )
        }
        val plansByRule = List(rules.size) { mutableListOf<ReminderPlan>() }
        for (day in days) {
            val dayRules = day.adjustments
            val occurrences = day.courses.mapNotNull { course ->
                if (boundOnly && course.id !in boundIds) return@mapNotNull null
                if (!day.withinCourseDates(course)) return@mapNotNull null
                if (dayRules.cancelled(course) || dayRules.movedAway(course.id)) return@mapNotNull null
                val moved = dayRules.movesInFor(course.id)?.let { rules ->
                    coursesMovedToWithOrigin(
                        day.date, rules, courseById = { id -> course.takeIf { it.id == id } },
                    ).firstOrNull()
                }
                val week = if (moved == null) day.regularWeek(course) ?: return@mapNotNull null else {
                    resolveTermWeekNumber(day.termStart, moved.second).takeIf { course.isActiveInTermWeekNumber(it) } ?: return@mapNotNull null
                }
                val originalSlot = slots.getOrPut(course) { timingProfile.slotFor(course) ?: return@mapNotNull null }
                val slot = moved?.first?.let { timingProfile.slotFor(it) } ?: originalSlot
                if (slot.startLocalTimeOrNull() == null) return@mapNotNull null
                CourseOccurrence((moved?.first ?: course).atWeekLocation(week), week, slot, course)
            }
            if (occurrences.isEmpty()) continue
            val byId = if (boundIds.isEmpty()) {
                emptyMap()
            } else {
                HashMap<String, MutableList<CourseOccurrence>>().also { map ->
                    for (item in occurrences) {
                        if (item.course.id in boundIds) map.getOrPut(item.course.id) { ArrayList(1) }.add(item)
                    }
                }
            }
            prepared.forEachIndexed { index, entry ->
                val rule = entry.rule
                val scoped = if (entry.courseBound) byId[rule.courseId].orEmpty() else occurrences
                if (scoped.isEmpty()) return@forEachIndexed
                val selected = if (entry.legacy) {
                    selectLegacy(rule, scoped)
                } else {
                    selectFlexible(entry, scoped, customOccupancies, day, parsedTimes)
                } ?: return@forEachIndexed
                buildReminderPlan(rule, selected.course, day.date, selected.slot, zone)?.let(plansByRule[index]::add)
            }
        }
        return if (plansByRule.size == 1) plansByRule[0] else plansByRule.flatten()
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
        entry: PreparedRule,
        occurrences: List<CourseOccurrence>,
        customOccupancies: List<ReminderCustomOccupancy>,
        day: ReminderDay,
        parsedTimes: HashMap<String, LocalTime?>,
    ): CourseOccurrence? {
        val rule = entry.rule
        val baseScope = entry.baseScope ?: return null
        val context = FirstCourseEvaluationContext(
            rule = rule,
            day = day,
            courseBound = entry.courseBound,
            dayOccurrences = occurrences,
            candidateOccurrences = occurrences.filter { it.matchesScope(baseScope, day, entry.courseBound, parsedTimes) },
            activeOccupancies = if (!entry.usesOccupancy) {
                emptyList()
            } else {
                customOccupancies.filter { it.pluginId == rule.pluginId && it.isActiveOn(day) }
            },
            parsedTimes = parsedTimes,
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
        for (action in rule.actions.ifEmpty { DEFAULT_ACTIONS }) {
            when (action.type) {
                ReminderActionType.Skip -> return null
                ReminderActionType.RemindFirstCandidate -> candidateOccurrences.earliest()?.let { return it }
                ReminderActionType.ContinueAfterNode -> {
                    val afterNode = action.afterNode ?: continue
                    candidateOccurrences.earliest { it.course.time.startNode > afterNode }?.let { return it }
                }
                ReminderActionType.ContinueAfterTime -> {
                    val afterTime = action.afterTime?.let { parseTime(it, parsedTimes) } ?: continue
                    candidateOccurrences.earliest { it.slot.startLocalTime().isAfter(afterTime) }?.let { return it }
                }
                ReminderActionType.UseCandidateScope -> {
                    val nextScope = action.candidateScope ?: baseScope
                    dayOccurrences.earliest { it.matchesScope(nextScope, day, courseBound, parsedTimes) }?.let { return it }
                }
            }
        }
        return null
    }

    private fun ReminderCondition.matches(context: FirstCourseEvaluationContext): Boolean = when (type) {
        ReminderConditionType.CourseExistsInNodes -> nodeRange?.let { range ->
            context.dayOccurrences.any { range.overlaps(it.course.time.startNode, it.course.time.endNode) }
        } ?: false
        ReminderConditionType.CourseAbsentInNodes -> nodeRange?.let { range ->
            context.dayOccurrences.none { range.overlaps(it.course.time.startNode, it.course.time.endNode) }
        } ?: false
        ReminderConditionType.CourseExistsInTime -> timeRange?.let { range ->
            context.dayOccurrences.any { it.slot.overlaps(range, context.parsedTimes) }
        } ?: false
        ReminderConditionType.CourseAbsentInTime -> timeRange?.let { range ->
            context.dayOccurrences.none { it.slot.overlaps(range, context.parsedTimes) }
        } ?: false
        ReminderConditionType.OccupancyExists -> context.activeOccupancies.any { it.matchesOccupancyId(occupancyId) }
        ReminderConditionType.OccupancyAbsent -> context.activeOccupancies.none { it.matchesOccupancyId(occupancyId) }
        ReminderConditionType.OccupancyOverlapsCourse -> context.activeOccupancies.any { occupancy ->
            occupancy.matchesOccupancyId(occupancyId) &&
                context.dayOccurrences.any { it.slot.overlaps(occupancy.timeRange, context.parsedTimes) }
        }
        ReminderConditionType.OccupancyBeforeCourse -> context.activeOccupancies.any { occupancy ->
            if (!occupancy.matchesOccupancyId(occupancyId)) return@any false
            val end = parseTime(occupancy.timeRange.endTime, context.parsedTimes) ?: return@any false
            context.candidateOccurrences.any { !end.isAfter(it.slot.startLocalTime()) }
        }
        ReminderConditionType.WeekdayMatches -> daysOfWeek.isEmpty() || context.day.date.dayOfWeek.value in daysOfWeek
        ReminderConditionType.WeekMatches -> isTermWeekNumberActive(context.day.week, weeks)
        ReminderConditionType.DateMatches -> dates.isEmpty() || context.day.dateText in dates
        ReminderConditionType.CourseTextMatches -> {
            val needle = text?.takeIf { it.isNotBlank() } ?: return false
            context.dayOccurrences.any { occurrence ->
                occurrence.course.title.contains(needle, ignoreCase = true) ||
                    occurrence.course.teacher.contains(needle, ignoreCase = true) ||
                    occurrence.course.location.contains(needle, ignoreCase = true)
            }
        }
    }

    private fun CourseOccurrence.matchesScope(
        scope: FirstCourseCandidateScope,
        day: ReminderDay,
        courseBound: Boolean,
        parsedTimes: HashMap<String, LocalTime?>,
    ): Boolean {
        if (!isTermWeekNumberStarted(termWeek)) return false
        val selectedCourse = if (courseBound) sourceCourse else course
        val scopeDay = if (courseBound) selectedCourse.time.dayOfWeek else day.date.dayOfWeek.value
        if (scope.daysOfWeek.isNotEmpty() && scopeDay !in scope.daysOfWeek) return false
        if (scope.weeks.isNotEmpty() && termWeek !in scope.weeks) return false
        if (scope.includeDates.isNotEmpty() && day.dateText !in scope.includeDates) return false
        if (scope.excludeDates.isNotEmpty() && day.dateText in scope.excludeDates) return false
        scope.nodeRange?.let { if (!it.overlaps(selectedCourse.time.startNode, selectedCourse.time.endNode)) return false }
        scope.timeRange?.let { if (!slot.overlaps(it, parsedTimes)) return false }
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

    private fun ReminderCondition.usesOccupancy(): Boolean = when (type) {
        ReminderConditionType.OccupancyExists,
        ReminderConditionType.OccupancyAbsent,
        ReminderConditionType.OccupancyOverlapsCourse,
        ReminderConditionType.OccupancyBeforeCourse,
        -> true
        else -> false
    }

    private fun ReminderRule.includesCourseInLegacyPeriod(course: CourseItem, startTime: LocalTime): Boolean {
        val periodStart = periodStartNode
        val periodEnd = periodEndNode
        if (periodStart != null && periodEnd != null) {
            return course.time.startNode <= maxOf(periodStart, periodEnd) &&
                course.time.endNode >= minOf(periodStart, periodEnd)
        }
        return period?.includes(startTime) == true
    }

    private fun ReminderDayPeriod.includes(time: LocalTime): Boolean = when (this) {
        ReminderDayPeriod.Morning -> time.isBefore(NOON)
        ReminderDayPeriod.Afternoon -> !time.isBefore(NOON) && time.isBefore(EVENING)
        ReminderDayPeriod.Evening -> !time.isBefore(EVENING)
    }

    private fun ClassSlotTime.overlaps(range: ReminderTimeRange, parsedTimes: HashMap<String, LocalTime?>): Boolean {
        val start = parseTime(range.startTime, parsedTimes) ?: return false
        val end = parseTime(range.endTime, parsedTimes) ?: return false
        return startLocalTime().isBefore(end) && endLocalTime().isAfter(start)
    }

    private fun ReminderCustomOccupancy.isActiveOn(day: ReminderDay): Boolean =
        isTermWeekNumberStarted(day.week) &&
            (daysOfWeek.isEmpty() || day.date.dayOfWeek.value in daysOfWeek) &&
            (weeks.isEmpty() || day.week in weeks) &&
            (includeDates.isEmpty() || day.dateText in includeDates) &&
            (excludeDates.isEmpty() || day.dateText !in excludeDates)

    private fun ReminderCustomOccupancy.matchesOccupancyId(id: String?): Boolean =
        id.isNullOrBlank() || occupancyId == id

    private inline fun List<CourseOccurrence>.earliest(
        predicate: (CourseOccurrence) -> Boolean = { true },
    ): CourseOccurrence? {
        var best: CourseOccurrence? = null
        for (item in this) {
            if (predicate(item) && (best == null || occurrenceOrder.compare(item, best) < 0)) {
                best = item
            }
        }
        return best
    }

    private fun parseTime(raw: String, cache: HashMap<String, LocalTime?>): LocalTime? =
        cache.getOrPut(raw) { if (raw.isEmpty()) null else runCatching { LocalTime.parse(raw) }.getOrNull() }

    private class PreparedRule(
        val rule: ReminderRule,
        val legacy: Boolean,
        val courseBound: Boolean,
        val baseScope: FirstCourseCandidateScope?,
        val usesOccupancy: Boolean,
    )

    private class FirstCourseEvaluationContext(
        val rule: ReminderRule,
        val day: ReminderDay,
        val courseBound: Boolean,
        val dayOccurrences: List<CourseOccurrence>,
        val candidateOccurrences: List<CourseOccurrence>,
        val activeOccupancies: List<ReminderCustomOccupancy>,
        val parsedTimes: HashMap<String, LocalTime?>,
    )

    private class CourseOccurrence(
        val course: CourseItem,
        val termWeek: Int,
        val slot: ClassSlotTime,
        val sourceCourse: CourseItem = course,
    )

    private companion object {
        val DEFAULT_ACTIONS = listOf(ReminderAction(ReminderActionType.RemindFirstCandidate))
        val occurrenceOrder = compareBy<CourseOccurrence>(
            { it.slot.startLocalTime() }, { it.course.time.startNode }, { it.course.time.endNode },
            { it.course.title }, { it.course.id },
        )
        val NOON: LocalTime = LocalTime.NOON
        val EVENING: LocalTime = LocalTime.of(18, 0)
    }
}
