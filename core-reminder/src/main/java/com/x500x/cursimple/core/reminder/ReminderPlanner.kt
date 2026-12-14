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
        val zone = BeijingTime.zone
        val labelPlans = labelEvaluator.expandAll(labelRules, days, timingProfile)
        val firstCoursePlans = firstCourseEvaluator.expandAll(firstRules, days, timingProfile, customOccupancies)
            .mapNotNull { buildPlan(it.rule, it.course, it.courseDate, it.slot, zone) }
        return (labelPlans + firstCoursePlans)
            .distinctBy { it.planId }
            .sortedBy { it.triggerAtMillis }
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
        return schedule.dailySchedules
            .flatMap { it.courses }
            .filter { rule.matches(it) }
            .flatMap { course ->
                expandCourseOccurrences(
                    rule = rule,
                    course = course,
                    timingProfile = timingProfile,
                    fromDate = fromDate,
                    temporaryScheduleOverrides = temporaryScheduleOverrides,
                    holidayCalendar = holidayCalendar,
                    dayPolicy = dayPolicy,
                )
            }
            .distinctBy { it.planId }
            .sortedBy { it.triggerAtMillis }
    }

    private fun expandCourseOccurrences(
        rule: ReminderRule,
        course: CourseItem,
        timingProfile: TermTimingProfile,
        fromDate: LocalDate,
        temporaryScheduleOverrides: List<TemporaryScheduleOverride>,
        holidayCalendar: HolidayCalendarSettings,
        dayPolicy: ReminderDayPolicy,
    ): List<ReminderPlan> {
        val slot = timingProfile.slotFor(course) ?: return emptyList()
        val termStart = timingProfile.termStartLocalDate() ?: return emptyList()
        val zone = BeijingTime.zone
        return courseOccurrenceDates(
            course = course,
            termStart = termStart,
            fromDate = fromDate,
            temporaryScheduleOverrides = temporaryScheduleOverrides,
            holidayCalendar = holidayCalendar,
            dayPolicy = dayPolicy,
        ).mapNotNull { courseDate ->
            buildPlan(rule, course, courseDate, slot, zone)
        }
    }

    private fun buildPlan(
        rule: ReminderRule,
        course: CourseItem,
        courseDate: LocalDate,
        slot: ClassSlotTime,
        zone: ZoneId,
        titlePeriod: ReminderDayPeriod? = rule.period,
    ): ReminderPlan? {
        val startTime = slot.startLocalTimeOrNull() ?: return null
        val classStart = LocalDateTime.of(courseDate, startTime)
        val trigger = classStart
            .minusMinutes(rule.advanceMinutes.toLong())
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        val titleContent = buildTitleContent(course, slot, rule.advanceMinutes, titlePeriod)
            .copy(dayOfWeek = courseDate.dayOfWeek.value)
        val messageContent = buildMessageContent(course, courseDate, slot)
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

    private fun buildTitleContent(
        course: CourseItem,
        slot: ClassSlotTime,
        advanceMinutes: Int,
        period: ReminderDayPeriod? = null,
    ): ReminderNotificationTitle = ReminderNotificationTitle(
        dayOfWeek = course.time.dayOfWeek,
        startTime = slot.startTime,
        courseTitle = course.title,
        exam = course.category == CourseCategory.Exam,
        firstCoursePeriod = period,
        advanceMinutes = advanceMinutes,
    )

    private fun buildMessageContent(
        course: CourseItem,
        courseDate: LocalDate,
        slot: ClassSlotTime,
    ): ReminderNotificationMessage = ReminderNotificationMessage(
        month = courseDate.monthValue,
        dayOfMonth = courseDate.dayOfMonth,
        dayOfWeek = courseDate.dayOfWeek.value,
        startTime = slot.startTime,
        endTime = slot.endTime,
        startNode = course.time.startNode,
        endNode = course.time.endNode,
        location = course.location,
        slotLabel = slot.notificationLabelFor(course.time.startNode, course.time.endNode),
    )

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
