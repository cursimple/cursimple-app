package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.findSlot
import com.x500x.cursimple.core.kernel.model.reminderSlotLabel
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.slotFor
import com.x500x.cursimple.core.reminder.model.ReminderLabelActionType
import com.x500x.cursimple.core.reminder.model.ReminderLabelPresence
import com.x500x.cursimple.core.reminder.model.ReminderPlan
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.systemAlarmKey
import java.time.ZoneId
import java.util.IdentityHashMap

internal class LabelReminderRuleEvaluator {
    fun expandAll(
        rules: List<ReminderRule>,
        days: List<ReminderDay>,
        timingProfile: TermTimingProfile,
        zone: ZoneId,
    ): List<ReminderPlan> {
        if (rules.isEmpty() || days.isEmpty()) return emptyList()
        val prepared = rules.map { rule ->
            var skip: HashSet<String>? = null
            var remind: HashSet<String>? = null
            for (action in rule.labelActions) {
                val label = action.slotLabel.trim()
                if (action.action == ReminderLabelActionType.Skip) {
                    (skip ?: HashSet<String>().also { skip = it }).add(label)
                } else {
                    (remind ?: HashSet<String>().also { remind = it }).add(label)
                }
            }
            PreparedLabelRule(rule, remind ?: emptySet(), skip ?: emptySet())
        }
        val slots = IdentityHashMap<CourseItem, Pair<String, ClassSlotTime>>()
        val plans = mutableListOf<ReminderPlan>()
        val matched = ArrayList<PreparedLabelRule>(prepared.size)
        for (day in days) {
            val daily = dailyReminderObjects(day, timingProfile, slots)
            if (daily.isEmpty()) continue
            val labels = daily.mapTo(hashSetOf()) { it.slotLabel }
            matched.clear()
            var skipped: HashSet<String>? = null
            for (entry in prepared) {
                val matches = entry.rule.labelConditions.all { condition ->
                    (condition.slotLabel in labels) == (condition.presence == ReminderLabelPresence.Exists)
                }
                if (!matches) continue
                matched.add(entry)
                if (entry.skipLabels.isNotEmpty()) {
                    (skipped ?: HashSet<String>().also { skipped = it }).addAll(entry.skipLabels)
                }
            }
            if (matched.isEmpty()) continue
            for (entry in matched) {
                if (entry.remindLabels.isEmpty()) continue
                for (item in daily) {
                    if (item.slotLabel in entry.remindLabels && (skipped == null || item.slotLabel !in skipped)) {
                        // Use a single timing-slot label when available; multi-slot courses use period numbers.
                        val slotLabel = item.slotLabel.takeIf {
                            item.slot.startNode <= item.course.time.startNode && item.slot.endNode >= item.course.time.endNode
                        }.orEmpty()
                        buildReminderPlan(
                            rule = entry.rule,
                            course = item.course,
                            courseDate = day.date,
                            slot = item.slot,
                            zone = zone,
                            exam = false,
                            firstCoursePeriod = null,
                            slotLabel = slotLabel,
                        )?.let(plans::add)
                    }
                }
            }
        }
        return if (plans.size <= 1) plans else plans.distinctBy { it.systemAlarmKey() }
    }

    private fun dailyReminderObjects(
        day: ReminderDay,
        timingProfile: TermTimingProfile,
        slots: IdentityHashMap<CourseItem, Pair<String, ClassSlotTime>>,
    ): List<DailyReminderObject> {
        val result = mutableListOf<DailyReminderObject>()
        val dayRules = day.adjustments
        fun addCourse(course: CourseItem, week: Int) {
            if (dayRules.cancelled(course)) return
            val (label, slot) = slots.getOrPut(course) {
                val label = course.reminderSlotLabel(timingProfile)?.trim()?.takeIf { it.isNotBlank() } ?: return
                label to (reminderSlot(course, timingProfile, label) ?: return)
            }
            result.add(DailyReminderObject(label, course.atWeekLocation(week), slot))
        }
        for (course in day.courses) {
            val week = day.regularWeek(course) ?: continue
            if (!dayRules.movedAway(course.id)) addCourse(course, week)
        }
        if (dayRules.hasMovesIn) {
            val courseById = HashMap<String, CourseItem>(day.courses.size)
            for (course in day.courses) courseById.putIfAbsent(course.id, course)
            val movedIn = dayRules.movedIn(
                courseById = courseById::get,
                isOriginallyActive = { course, from -> course.isActiveOnSourceDate(day.termStart, from) },
            )
            for ((course, origin) in movedIn) {
                addCourse(course, resolveTermWeekNumber(day.termStart, origin))
            }
        }
        if (result.size > 1) result.sortWith(dailyOrder)
        return result
    }

    private fun reminderSlot(
        course: CourseItem,
        timingProfile: TermTimingProfile,
        label: String,
    ): ClassSlotTime? {
        val placeholder = placeholderSlot(course, label)
        return if (course.reminderOnly) {
            placeholder ?: timingProfile.findSlot(course.time.startNode, course.time.endNode)
        } else {
            timingProfile.slotFor(course) ?: placeholder
        }
    }

    private fun placeholderSlot(course: CourseItem, label: String): ClassSlotTime? {
        val start = course.reminderStartTime?.takeIf { it.isNotBlank() } ?: return null
        val end = course.reminderEndTime?.takeIf { it.isNotBlank() } ?: return null
        return ClassSlotTime(
            startNode = course.time.startNode,
            endNode = course.time.endNode,
            startTime = start,
            endTime = end,
            label = label,
        )
    }

    private class DailyReminderObject(
        val slotLabel: String,
        val course: CourseItem,
        val slot: ClassSlotTime,
    )

    private class PreparedLabelRule(
        val rule: ReminderRule,
        val remindLabels: Set<String>,
        val skipLabels: Set<String>,
    )

    private companion object {
        val dailyOrder = compareBy<DailyReminderObject>({ it.slot.startTime }, { it.course.title })
    }
}
