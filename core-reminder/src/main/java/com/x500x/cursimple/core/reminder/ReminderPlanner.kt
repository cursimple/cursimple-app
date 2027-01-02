package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.slotFor
import com.x500x.cursimple.core.kernel.model.startLocalTimeOrNull
import com.x500x.cursimple.core.kernel.model.termStartLocalDate
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.core.reminder.model.ReminderDayPeriod
import com.x500x.cursimple.core.reminder.model.ReminderNotificationMessage
import com.x500x.cursimple.core.reminder.model.ReminderNotificationTitle
import com.x500x.cursimple.core.reminder.model.ReminderPlan
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderScopeType
import com.x500x.cursimple.core.reminder.model.ReminderSyncWindow
import com.x500x.cursimple.core.reminder.model.isLegacy
import com.x500x.cursimple.core.reminder.model.notificationLabelFor
import com.x500x.cursimple.core.reminder.model.stableText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderPlanner {
    private val firstCourseEvaluator = FirstCourseRuleEvaluator()
    private val labelEvaluator = LabelReminderRuleEvaluator()

    fun expandRules(
        rules: List<ReminderRule>,
        schedule: TermSchedule,
        timingProfile: TermTimingProfile,
        fromDate: LocalDate = BeijingTime.today(),
        temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
        customOccupancies: List<ReminderCustomOccupancy> = emptyList(),
        holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
        dayPolicy: ReminderDayPolicy = ReminderDayPolicy(),
    ): List<ReminderPlan> {
        val enabledRules = rules.filter { it.enabled }
        val legacyRules = enabledRules.filter { it.scopeType.isLegacy() }
        if (legacyRules.isNotEmpty()) {
            ReminderLogger.warn(
                "reminder.planner.legacy_scope_type.skipped",
                mapOf(
                    "ruleCount" to legacyRules.size,
                    "scopeTypes" to legacyRules.map { it.scopeType.name }.distinct().sorted().joinToString(","),
                ),
            )
        }
        return expandActiveRules(enabledRules, schedule, timingProfile, fromDate, LocalDate.MAX,
            temporaryScheduleOverrides, customOccupancies, holidayCalendar, dayPolicy)
    }

    internal fun expandWindow(
        rules: List<ReminderRule>,
        schedule: TermSchedule,
        timingProfile: TermTimingProfile,
        window: ReminderSyncWindow,
        temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
        customOccupancies: List<ReminderCustomOccupancy>,
        holidayCalendar: HolidayCalendarSettings,
        dayPolicy: ReminderDayPolicy,
    ): List<ReminderPlan> {
        val zone = BeijingTime.zone
        val active = rules.filter { it.enabled && !it.scopeType.isLegacy() }
        val lead = active.maxOfOrNull { it.advanceMinutes.coerceAtLeast(0) } ?: return emptyList()
        val start = Instant.ofEpochMilli(window.startMillis).atZone(zone).toLocalDate()
        val end = Instant.ofEpochMilli(window.endMillis).atZone(zone).toLocalDate().plusDays((lead + 1439L) / 1440L)
        return expandActiveRules(active, schedule, timingProfile, start, end,
            temporaryScheduleOverrides, customOccupancies, holidayCalendar, dayPolicy)
            .filter { it.triggerAtMillis in window.startMillis..window.endMillis }
    }

    private fun expandActiveRules(
        rules: List<ReminderRule>,
        schedule: TermSchedule,
        timingProfile: TermTimingProfile,
        fromDate: LocalDate,
        throughDate: LocalDate,
        temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
        customOccupancies: List<ReminderCustomOccupancy>,
        holidayCalendar: HolidayCalendarSettings,
        dayPolicy: ReminderDayPolicy,
    ): List<ReminderPlan> {
        val labelRules = rules.filter { it.scopeType == ReminderScopeType.LabelRule && it.labelActions.isNotEmpty() }
        val firstRules = rules.filter { it.scopeType == ReminderScopeType.FirstCourseOfPeriod }
        if (labelRules.isEmpty() && firstRules.isEmpty()) return emptyList()
        val termStart = timingProfile.termStartLocalDate() ?: return emptyList()
        val days = reminderDays(schedule, termStart, fromDate, throughDate, temporaryScheduleOverrides, holidayCalendar, dayPolicy)
        if (days.isEmpty()) return emptyList()
        val zone = BeijingTime.zone
        val labelPlans = labelEvaluator.expandAll(labelRules, days, timingProfile, zone)
        val firstCoursePlans = firstCourseEvaluator.expandAll(firstRules, days, timingProfile, customOccupancies, zone)
        val combined = when {
            labelPlans.isEmpty() -> firstCoursePlans
            firstCoursePlans.isEmpty() -> labelPlans
            else -> labelPlans + firstCoursePlans
        }
        return if (combined.size <= 1) combined else combined.distinctBy { it.planId }.sortedBy { it.triggerAtMillis }
    }

    fun expandRule(
        rule: ReminderRule,
        schedule: TermSchedule,
        timingProfile: TermTimingProfile,
        fromDate: LocalDate = BeijingTime.today(),
        temporaryScheduleOverrides: List<TemporaryScheduleOverride> = emptyList(),
        customOccupancies: List<ReminderCustomOccupancy> = emptyList(),
        holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
        dayPolicy: ReminderDayPolicy = ReminderDayPolicy(),
    ): List<ReminderPlan> {
        if (!rule.scopeType.isLegacy()) {
            if (rule.scopeType == ReminderScopeType.LabelRule && !rule.enabled) return emptyList()
            return expandActiveRules(listOf(rule), schedule, timingProfile, fromDate, LocalDate.MAX,
                temporaryScheduleOverrides, customOccupancies, holidayCalendar, dayPolicy)
        }
        val termStart = timingProfile.termStartLocalDate() ?: return emptyList()
        val zone = BeijingTime.zone
        val plans = ArrayList<ReminderPlan>()
        for (daily in schedule.dailySchedules) {
            for (course in daily.courses) {
                if (!rule.matches(course)) continue
                val slot = timingProfile.slotFor(course) ?: continue
                for (courseDate in courseOccurrenceDates(course, termStart, fromDate, temporaryScheduleOverrides, holidayCalendar, dayPolicy)) {
                    buildReminderPlan(rule, course, courseDate, slot, zone)?.let(plans::add)
                }
            }
        }
        return if (plans.size <= 1) plans else plans.distinctBy { it.planId }.sortedBy { it.triggerAtMillis }
    }

    private fun ReminderRule.matches(course: CourseItem): Boolean {
        return when (scopeType) {
            ReminderScopeType.SingleCourse -> course.id == courseId
            ReminderScopeType.TimeSlot -> {
                course.time.dayOfWeek in 1..7 &&
                    course.time.startNode == startNode &&
                    course.time.endNode == endNode
            }
            ReminderScopeType.Exam -> course.category == CourseCategory.Exam && course.id !in mutedCourseIds
            ReminderScopeType.FirstCourseOfPeriod -> false
            ReminderScopeType.LabelRule -> false
        }
    }
}

internal fun buildReminderPlan(
    rule: ReminderRule,
    course: CourseItem,
    courseDate: LocalDate,
    slot: ClassSlotTime,
    zone: ZoneId,
    exam: Boolean = course.category == CourseCategory.Exam,
    firstCoursePeriod: ReminderDayPeriod? = rule.period,
    slotLabel: String = slot.notificationLabelFor(course.time.startNode, course.time.endNode),
): ReminderPlan? {
    val startTime = slot.startLocalTimeOrNull() ?: return null
    val weekday = courseDate.dayOfWeek.value
    val trigger = LocalDateTime.of(courseDate, startTime)
        .minusMinutes(rule.advanceMinutes.toLong())
        .atZone(zone)
        .toInstant()
        .toEpochMilli()
    val titleContent = ReminderNotificationTitle(
        dayOfWeek = weekday,
        startTime = slot.startTime,
        courseTitle = course.title,
        exam = exam,
        firstCoursePeriod = firstCoursePeriod,
        advanceMinutes = rule.advanceMinutes,
    )
    val messageContent = ReminderNotificationMessage(
        month = courseDate.monthValue,
        dayOfMonth = courseDate.dayOfMonth,
        dayOfWeek = weekday,
        startTime = slot.startTime,
        endTime = slot.endTime,
        startNode = course.time.startNode,
        endNode = course.time.endNode,
        location = course.location,
        slotLabel = slotLabel,
    )
    return ReminderPlan(
        planId = "${rule.ruleId}_${course.id}_$trigger",
        ruleId = rule.ruleId,
        pluginId = rule.pluginId,
        title = titleContent.stableText(),
        message = messageContent.stableText(),
        titleContent = titleContent,
        messageContent = messageContent,
        triggerAtMillis = trigger,
        ringtoneUri = rule.ringtoneUri,
        courseId = course.id,
    )
}
