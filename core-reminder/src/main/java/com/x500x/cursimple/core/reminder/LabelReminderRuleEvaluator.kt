package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.findSlot
import com.x500x.cursimple.core.kernel.model.slotFor
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.reminderSlotLabel
import com.x500x.cursimple.core.kernel.model.coursesMovedToWithOrigin
import com.x500x.cursimple.core.kernel.model.isCourseMovedAwayFrom
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.reminder.model.ReminderLabelActionType
import com.x500x.cursimple.core.reminder.model.ReminderLabelPresence
import com.x500x.cursimple.core.reminder.model.ReminderNotificationMessage
import com.x500x.cursimple.core.reminder.model.ReminderNotificationTitle
import com.x500x.cursimple.core.reminder.model.ReminderPlan
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.stableText
import com.x500x.cursimple.core.reminder.model.systemAlarmKey
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.IdentityHashMap

internal data class DailyReminderObject(
    val slotLabel: String,
    val course: CourseItem,
    val date: LocalDate,
    val slot: ClassSlotTime,
)

internal class LabelReminderRuleEvaluator {
    fun expandAll(
        rules: List<ReminderRule>,
        days: List<ReminderDay>,
        timingProfile: TermTimingProfile,
    ): List<ReminderPlan> {
        if (rules.isEmpty()) return emptyList()
        val zone = BeijingTime.zone
        val slots = IdentityHashMap<CourseItem, Pair<String, ClassSlotTime>>()
        val plans = mutableListOf<ReminderPlan>()
        for (day in days) {
            val daily = dailyReminderObjects(day, timingProfile, slots)
            if (daily.isEmpty()) continue
            val labels = daily.mapTo(hashSetOf()) { it.slotLabel }
            val matched = rules.filter { rule ->
                rule.labelConditions.all { condition ->
                    (condition.slotLabel in labels) == (condition.presence == ReminderLabelPresence.Exists)
                }
            }
            val skip = hashSetOf<String>()
            for (rule in matched) {
                for (action in rule.labelActions) {
                    if (action.action == ReminderLabelActionType.Skip) skip.add(action.slotLabel.trim())
                }
            }
            for (rule in matched) {
                val targets = hashSetOf<String>()
                for (action in rule.labelActions) {
                    if (action.action == ReminderLabelActionType.Remind) targets.add(action.slotLabel.trim())
                }
                for (item in daily) {
                    if (item.slotLabel in targets && item.slotLabel !in skip) {
                        buildPlan(item, rule, zone)?.let(plans::add)
                    }
                }
            }
        }
        return plans.distinctBy { it.systemAlarmKey() }
    }

    private fun dailyReminderObjects(
        day: ReminderDay,
        timingProfile: TermTimingProfile,
        slots: IdentityHashMap<CourseItem, Pair<String, ClassSlotTime>>,
    ): List<DailyReminderObject> {
        val result = mutableListOf<DailyReminderObject>()
        fun addCourse(course: CourseItem, week: Int) {
            if (isCourseTemporarilyCancelled(day.date, course, day.overrides)) return
            val (label, slot) = slots.getOrPut(course) {
                val label = course.reminderSlotLabel(timingProfile)?.trim()?.takeIf { it.isNotBlank() } ?: return
                label to (reminderSlot(course, timingProfile, label) ?: return)
            }
            result.add(DailyReminderObject(label, course.atWeekLocation(week), day.date, slot))
        }
        for (course in day.courses) {
            val week = day.regularWeek(course) ?: continue
            if (!isCourseMovedAwayFrom(day.date, course, day.overrides)) addCourse(course, week)
        }
        if (day.hasMoves) {
            val movedIn = coursesMovedToWithOrigin(
                date = day.date,
                overrides = day.overrides,
                courseById = { id -> day.courses.firstOrNull { it.id == id } },
                isOriginallyActive = { course, from -> course.isActiveOnSourceDate(day.termStart, from) },
            )
            for ((course, origin) in movedIn) {
                addCourse(course, resolveTermWeek(day.termStart, origin))
            }
        }
        result.sortWith(compareBy<DailyReminderObject> { it.slot.startTime }.thenBy { it.course.title })
        return result
    }

    private fun buildPlan(
        daily: DailyReminderObject,
        rule: ReminderRule,
        zone: ZoneId,
    ): ReminderPlan? {
        val startTime = daily.slot.startLocalTimeOrNull() ?: return null
        val classStart = LocalDateTime.of(daily.date, startTime)
        val trigger = classStart
            .minusMinutes(rule.advanceMinutes.toLong())
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        val titleContent = buildTitleContent(daily, rule.advanceMinutes)
        val messageContent = buildMessageContent(daily)
        return ReminderPlan(
            planId = "${rule.ruleId}_${daily.course.id}_$trigger",
            ruleId = rule.ruleId,
            pluginId = rule.pluginId,
            title = titleContent.stableText(),
            message = messageContent.stableText(),
            titleContent = titleContent,
            messageContent = messageContent,
            triggerAtMillis = trigger,
            ringtoneUri = rule.ringtoneUri,
            courseId = daily.course.id,
        )
    }

    private fun buildTitleContent(
        daily: DailyReminderObject,
        advanceMinutes: Int,
    ): ReminderNotificationTitle = ReminderNotificationTitle(
        dayOfWeek = daily.date.dayOfWeek.value,
        startTime = daily.slot.startTime,
        courseTitle = daily.course.title,
        advanceMinutes = advanceMinutes,
    )

    private fun buildMessageContent(daily: DailyReminderObject): ReminderNotificationMessage =
        ReminderNotificationMessage(
            month = daily.date.monthValue,
            dayOfMonth = daily.date.dayOfMonth,
            dayOfWeek = daily.date.dayOfWeek.value,
            startTime = daily.slot.startTime,
            endTime = daily.slot.endTime,
            startNode = daily.course.time.startNode,
            endNode = daily.course.time.endNode,
            location = daily.course.location,
            // Use a single timing-slot label when available; multi-slot courses use period numbers.
            slotLabel = daily.slotLabel.trim().takeIf {
                daily.slot.startNode <= daily.course.time.startNode && daily.slot.endNode >= daily.course.time.endNode
            }.orEmpty(),
        )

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
}
