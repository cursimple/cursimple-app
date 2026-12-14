package com.x500x.cursimple.core.reminder

import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.reminder.model.FirstCourseCandidateScope
import com.x500x.cursimple.core.reminder.model.ReminderAction
import com.x500x.cursimple.core.reminder.model.ReminderActionType
import com.x500x.cursimple.core.reminder.model.ReminderCondition
import com.x500x.cursimple.core.reminder.model.ReminderConditionMode
import com.x500x.cursimple.core.reminder.model.ReminderConditionType
import com.x500x.cursimple.core.reminder.model.ReminderCustomOccupancy
import com.x500x.cursimple.core.reminder.model.ReminderDayPeriod
import com.x500x.cursimple.core.reminder.model.ReminderLabelAction
import com.x500x.cursimple.core.reminder.model.ReminderLabelActionType
import com.x500x.cursimple.core.reminder.model.ReminderLabelCondition
import com.x500x.cursimple.core.reminder.model.ReminderLabelPresence
import com.x500x.cursimple.core.reminder.model.ReminderNodeRange
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.core.reminder.model.ReminderScopeType
import com.x500x.cursimple.core.reminder.model.ReminderSyncWindow
import com.x500x.cursimple.core.reminder.model.ReminderTimeRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderPlannerTest {
    private val planner = ReminderPlanner()

    @Test fun windowIncludesNextDayCoursesWithAdvanceAcrossMidnight() {
        val today = LocalDate.of(2026, 2, 23)
        val profile = labelProfile().copy(slotTimes = listOf(ClassSlotTime(1, 2, "00:10", "01:00", "第一节课")))
        val clock = today.atTime(23, 55).atZone(BeijingTime.zone).toInstant().toEpochMilli()
        val window = ReminderSyncWindow(clock, clock)
        val tomorrow = CourseItem("tomorrow", "Lab", weeks = listOf(1, 2), time = CourseTimeSlot(2, 1, 2))
        val schedule = morningSchedule(tomorrow, tomorrow.copy(id = "later", time = CourseTimeSlot(3, 1, 2)))
        val rules = listOf(labelRule(), flexibleMorningRule("first", emptyList(), emptyList()))
        val expected = planner.expandRules(rules, schedule, profile, today).filter { it.triggerAtMillis == clock }
        assertEquals(listOf("label-rule", "first"), expected.map { it.ruleId })
        fun windowPlans(policy: ReminderDayPolicy) = planner.expandWindow(
            rules, schedule, profile, window, emptyList(), emptyList(), HolidayCalendarSettings.NONE, policy,
        )
        assertEquals(expected, windowPlans(ReminderDayPolicy()))
        assertEquals(emptyList<Any>(), windowPlans(ReminderDayPolicy(mutedDates = setOf(today.plusDays(1)))))
    }

    @Test fun boundedPlanningMatchesFullTermForMovesPartialSwapsAndDuplicateCourseIds() {
        val start = LocalDate.of(2026, 2, 23)
        val course = CourseItem("lab", "A", weeks = listOf(2, 1, 1), time = CourseTimeSlot(1, 1, 2),
            location = "Room 1", weekLocations = mapOf(2 to "Room 2"))
        val schedule = morningSchedule(course, course.copy(title = "B", time = CourseTimeSlot(1, 3, 4)))
        val rules = listOf(labelRule(), flexibleMorningRule("first", emptyList(), emptyList()),
            flexibleMorningRule("bound", emptyList(), emptyList()).copy(courseId = "lab"))
        val changes = listOf(
            TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
                targetDate = "2026-02-25", sourceDate = "2026-03-02", moveCourseId = "lab", moveToStartNode = 1, moveToEndNode = 2),
            TemporaryScheduleOverride("swap", targetDate = "2026-02-26", sourceDate = "2026-03-02", makeUpStartNode = 3, makeUpEndNode = 4),
        )
        val full = planner.expandRules(rules, schedule, labelProfile(), start, changes)
        val windows = (0L..13L).flatMap { offset ->
            val day = start.plusDays(offset)
            val window = ReminderSyncWindow(day.atStartOfDay(BeijingTime.zone).toInstant().toEpochMilli(),
                day.plusDays(1).atStartOfDay(BeijingTime.zone).toInstant().toEpochMilli() - 1)
            planner.expandWindow(rules, schedule, labelProfile(), window, changes, emptyList(),
                HolidayCalendarSettings.NONE, ReminderDayPolicy())
        }
        assertEquals(full, windows)
        assertEquals(5, windows.count { it.messageContent?.location == "Room 2" })
        assertEquals(listOf("A", "A", "A", "A", "A", "A", "B", "B"), windows.map { it.titleContent?.courseTitle })
    }

    @Test fun windowClipsLongReversedCancellationsAndKeepsOtherClasses() {
        val date = LocalDate.of(2026, 2, 23)
        val window = ReminderSyncWindow(date.atStartOfDay(BeijingTime.zone).toInstant().toEpochMilli(),
            date.atTime(23, 59).atZone(BeijingTime.zone).toInstant().toEpochMilli())
        val cancellation = TemporaryScheduleOverride("cancel", TemporaryScheduleOverrideType.CancelCourse,
            startDate = "9999-12-31", endDate = "0001-01-01", cancelStartNode = 1, cancelEndNode = 2)
        val plans = planner.expandWindow(listOf(labelRule(), flexibleMorningRule("first", emptyList(), emptyList())),
            labelSchedule(), labelProfile(), window, listOf(cancellation), emptyList(), HolidayCalendarSettings.NONE, ReminderDayPolicy())
        assertEquals("physics", plans.single().courseId)
    }

    @Test fun invalidFirstSlotCannotPreventOtherFirstCoursePlans() {
        val profile = labelProfile().let { it.copy(slotTimes = listOf(it.slotTimes.first().copy(startTime = "bad"), it.slotTimes.last())) }
        val plans = planner.expandRules(listOf(flexibleMorningRule("first", emptyList(), emptyList())),
            labelSchedule(), profile, LocalDate.of(2026, 2, 23))
        assertEquals("physics", plans.single().courseId)
    }

    @Test fun remindersUseEditedDaysAndSkipDeletedCourses() {
        val original = CourseItem("edited", "Old", time = CourseTimeSlot(1, 2, 3))
        val removed = original.copy(id = "removed")
        val other = original.copy(id = "other", time = CourseTimeSlot(5, 1, 2))
        val schedule = TermSchedule("term", "stamp", listOf(
            DailySchedule(5, listOf(other)), DailySchedule(1, listOf(original, removed)),
        ))
        val edited = original.copy(title = "B", time = CourseTimeSlot(3, 1, 3), weekLocations = mapOf(2 to "Lab"))
        val earlier = edited.copy(id = "earlier", time = CourseTimeSlot(3, 1, 2))
        val sameTime = edited.copy(id = "same", title = "A")
        val merged = requireNotNull(mergeManualCoursesForReminders(
            schedule, listOf(removed.copy(hidden = true), edited, sameTime, earlier),
        ))
        assertEquals("term", merged.termId)
        assertEquals("stamp", merged.updatedAt)
        assertEquals(listOf(DailySchedule(3, listOf(earlier, sameTime, edited)), DailySchedule(5, listOf(other))), merged.dailySchedules)
    }

    @Test fun reminderOnlyCoursesWorkWithoutAnImportedTerm() {
        assertEquals(null, mergeManualCoursesForReminders(null, emptyList()))
        val manual = CourseItem("manual", "Lab", time = CourseTimeSlot(4, 3, 4), reminderOnly = true)
        val merged = requireNotNull(mergeManualCoursesForReminders(null, listOf(manual)))
        assertEquals("manual", merged.termId)
        assertEquals(listOf(DailySchedule(4, listOf(manual))), merged.dailySchedules)
    }

    @Test fun weeklyLocationIsUsedByBothReminderRuleTypes() {
        val original = labelSchedule()
        val schedule = original.copy(dailySchedules = original.dailySchedules.map { day ->
            day.copy(courses = day.courses.map { it.copy(location = "Default", weekLocations = mapOf(1 to "Lab 204")) })
        })
        val first = ReminderRule(ruleId = "first", pluginId = "qa", scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning, periodStartNode = 1, periodEndNode = 4, advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00Z", updatedAt = "2026-02-23T00:00:00Z")
        for (rule in listOf(labelRule(), first)) {
            val plans = planner.expandRule(rule, schedule, labelProfile(), java.time.LocalDate.of(2026, 2, 23))
            org.junit.Assert.assertTrue(plans.isNotEmpty())
            plans.forEach { assertEquals("Lab 204", it.messageContent?.location) }
        }
    }

    @Test
    fun labelRuleRunsActionsWhenAllConditionsMatch() {
        val plans = planner.expandRule(
            rule = labelRule(
                conditions = listOf(ReminderLabelCondition("第一节课", ReminderLabelPresence.Exists)),
                actions = listOf(ReminderLabelAction("第二节课", ReminderLabelActionType.Remind)),
            ),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(listOf("physics"), plans.map { it.courseId })
    }

    @Test
    fun labelRuleDoesNotRunWhenAnyConditionFails() {
        val plans = planner.expandRule(
            rule = labelRule(
                conditions = listOf(
                    ReminderLabelCondition("第一节课", ReminderLabelPresence.Exists),
                    ReminderLabelCondition("第二节课", ReminderLabelPresence.Absent),
                ),
                actions = listOf(ReminderLabelAction("第一节课", ReminderLabelActionType.Remind)),
            ),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(emptyList<String>(), plans.map { it.courseId })
    }

    @Test
    fun labelRulesAreOrRelatedAndSkipWins() {
        val remindFirst = labelRule(
            ruleId = "remind-first",
            conditions = listOf(ReminderLabelCondition("第一节课", ReminderLabelPresence.Exists)),
            actions = listOf(ReminderLabelAction("第一节课", ReminderLabelActionType.Remind)),
        )
        val skipFirst = labelRule(
            ruleId = "skip-first",
            conditions = listOf(ReminderLabelCondition("第二节课", ReminderLabelPresence.Exists)),
            actions = listOf(ReminderLabelAction("第一节课", ReminderLabelActionType.Skip)),
        )

        val plans = planner.expandRules(
            rules = listOf(remindFirst, skipFirst),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(emptyList<String>(), plans.map { it.courseId })
    }

    @Test
    fun placeholderCourseCanSatisfyConditionAndBeReminderTarget() {
        val schedule = labelSchedule(
            CourseItem(
                id = "placeholder",
                title = "早自习",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 9, endNode = 9),
                reminderOnly = true,
                slotLabelOverride = "早自习",
                reminderStartTime = "07:10",
                reminderEndTime = "07:50",
            ),
        )
        val plans = planner.expandRule(
            rule = labelRule(
                conditions = listOf(ReminderLabelCondition("早自习", ReminderLabelPresence.Exists)),
                actions = listOf(ReminderLabelAction("早自习", ReminderLabelActionType.Remind)),
            ),
            schedule = schedule,
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(listOf("placeholder"), plans.map { it.courseId })
        assertEquals(true, plans.single().message.contains("07:10-07:50"))
    }

    @Test
    fun placeholderCourseReminderUsesCustomTimeBeforeMatchingSlotTime() {
        val schedule = labelSchedule(
            CourseItem(
                id = "early-study",
                title = "早自习",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                reminderOnly = true,
                slotLabelOverride = "早自习",
                reminderStartTime = "07:00",
                reminderEndTime = "07:40",
            ),
        )
        val plans = planner.expandRule(
            rule = labelRule(
                conditions = listOf(ReminderLabelCondition("早自习", ReminderLabelPresence.Exists)),
                actions = listOf(ReminderLabelAction("早自习", ReminderLabelActionType.Remind)),
            ).copy(advanceMinutes = 20),
            schedule = schedule,
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(listOf("early-study"), plans.map { it.courseId })
        assertEquals(true, plans.single().title.contains("07:00"))
        assertEquals(true, plans.single().message.contains("07:00-07:40"))
        assertEquals(20, plans.single().titleContent?.advanceMinutes)
        assertEquals("07:00", plans.single().messageContent?.startTime)
        assertEquals("07:40", plans.single().messageContent?.endTime)
        assertEquals(
            java.time.LocalDateTime.of(2026, 2, 23, 6, 40)
                .atZone(java.time.ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli(),
            plans.single().triggerAtMillis,
        )
    }

    @Test
    fun typedCourseTimeDrivesCourseAndFirstCourseReminders() {
        val original = labelSchedule()
        val schedule = original.copy(dailySchedules = original.dailySchedules.map { day ->
            day.copy(courses = day.courses.map {
                if (it.id == "math") it.copy(reminderStartTime = "08:20", reminderEndTime = "09:10") else it
            })
        })
        val single = ReminderRule(ruleId = "single", pluginId = "demo", scopeType = ReminderScopeType.SingleCourse,
            courseId = "math", advanceMinutes = 15, createdAt = "2026-02-23T00:00:00+08:00", updatedAt = "2026-02-23T00:00:00+08:00")
        val first = ReminderRule(ruleId = "first", pluginId = "qa", scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning, periodStartNode = 1, periodEndNode = 4, advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00Z", updatedAt = "2026-02-23T00:00:00Z")
        val expected = java.time.LocalDateTime.of(2026, 2, 23, 8, 5).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        for (rule in listOf(single, first)) {
            val plan = planner.expandRule(rule, schedule, labelProfile(), java.time.LocalDate.of(2026, 2, 23)).single()
            assertEquals(rule.ruleId, expected, plan.triggerAtMillis)
            assertEquals(rule.ruleId, "08:20", plan.messageContent?.startTime)
        }
    }

    @Test
    fun duplicateLabelRemindersAreDeduplicated() {
        val plans = planner.expandRules(
            rules = listOf(
                labelRule(ruleId = "a"),
                labelRule(ruleId = "b"),
            ),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(1, plans.count { it.courseId == "math" })
    }

    @Test
    fun expandRulesIncludesFirstCourseRules() {
        val plans = planner.expandRules(
            rules = listOf(
                ReminderRule(
                    ruleId = "morning",
                    pluginId = "demo",
                    scopeType = ReminderScopeType.FirstCourseOfPeriod,
                    period = ReminderDayPeriod.Morning,
                    advanceMinutes = 15,
                    createdAt = "2026-02-23T00:00:00+08:00",
                    updatedAt = "2026-02-23T00:00:00+08:00",
                ),
            ),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(listOf("math"), plans.map { it.courseId })
    }

    @Test
    fun examRuleExpandsOnlyExamCourses() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1),
                            category = CourseCategory.Course,
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                        CourseItem(
                            id = "exam-math",
                            title = "高等数学期末",
                            weeks = listOf(1),
                            category = CourseCategory.Exam,
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 3, endNode = 4),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:35"),
                ClassSlotTime(3, 4, "10:00", "11:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "exam",
            pluginId = "demo",
            scopeType = ReminderScopeType.Exam,
            advanceMinutes = 40,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(listOf("exam-math"), plans.map { it.courseId })
        assertEquals(true, plans.single().title.contains("考试：高等数学期末"))
        val titleContent = plans.single().titleContent
        assertEquals(true, titleContent?.exam)
        assertEquals("高等数学期末", titleContent?.courseTitle)
        assertEquals(40, titleContent?.advanceMinutes)
        assertEquals(null, titleContent?.firstCoursePeriod)
    }

    @Test
    fun examRuleSkipsMutedExamCourses() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "exam-a",
                            title = "高等数学期末",
                            weeks = listOf(1),
                            category = CourseCategory.Exam,
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                        CourseItem(
                            id = "exam-b",
                            title = "线性代数期末",
                            weeks = listOf(1),
                            category = CourseCategory.Exam,
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 3, endNode = 4),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:35"),
                ClassSlotTime(3, 4, "10:00", "11:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "exam",
            pluginId = "demo",
            scopeType = ReminderScopeType.Exam,
            mutedCourseIds = listOf("exam-a"),
            advanceMinutes = 40,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(listOf("exam-b"), plans.map { it.courseId })
    }

    @Test
    fun expandsTimeSlotRuleAcrossWeek() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1, 2),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "r1",
            pluginId = "demo",
            scopeType = ReminderScopeType.TimeSlot,
            dayOfWeek = 1,
            startNode = 1,
            endNode = 2,
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(2, plans.size)
    }

    @Test
    fun temporaryOverrideMovesReminderToActualMakeupDate() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "r1",
            pluginId = "demo",
            scopeType = ReminderScopeType.SingleCourse,
            courseId = "math",
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = profile,
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            temporaryScheduleOverrides = listOf(
                TemporaryScheduleOverride(
                    id = "holiday",
                    startDate = "2026-02-23",
                    endDate = "2026-02-23",
                    sourceDayOfWeek = 7,
                ),
                TemporaryScheduleOverride(
                    id = "makeup",
                    startDate = "2026-02-28",
                    endDate = "2026-02-28",
                    sourceDayOfWeek = 1,
                ),
            ),
        )

        assertEquals(1, plans.size)
        assertEquals(true, plans.single().message.startsWith("2月28日"))
    }

    @Test
    fun temporaryCancelSuppressesMatchingCourseReminder() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(ClassSlotTime(1, 2, "08:00", "09:35")),
        )
        val rule = ReminderRule(
            ruleId = "r1",
            pluginId = "demo",
            scopeType = ReminderScopeType.SingleCourse,
            courseId = "math",
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = profile,
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            temporaryScheduleOverrides = listOf(
                TemporaryScheduleOverride(
                    id = "cancel",
                    type = TemporaryScheduleOverrideType.CancelCourse,
                    targetDate = "2026-02-23",
                    cancelStartNode = 1,
                    cancelEndNode = 2,
                    cancelCourseId = "math",
                ),
            ),
        )

        assertEquals(0, plans.size)
    }

    @Test
    fun firstCourseOfPeriodRuleKeepsOnlyEarliestCourseInPeriod() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "late",
                            title = "线性代数",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 3, endNode = 4),
                        ),
                        CourseItem(
                            id = "early",
                            title = "高等数学",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "08:00", "09:35"),
                ClassSlotTime(3, 4, "10:00", "11:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "morning",
            pluginId = "demo",
            scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning,
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(1, plans.size)
        assertEquals("early", plans.single().courseId)
    }

    @Test
    fun firstCourseMutedPreludeSuppressesPeriodWhenPreludeCourseExists() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "study",
                            title = "早自习",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
                        ),
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 1, "07:20", "07:50"),
                ClassSlotTime(2, 2, "08:00", "08:45"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "morning",
            pluginId = "demo",
            scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning,
            periodStartNode = 1,
            periodEndNode = 4,
            mutedNodeRanges = listOf(ReminderNodeRange(1, 1)),
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(0, plans.size)
    }

    @Test
    fun firstCourseMutedPreludeAllowsLaterCourseWhenPreludeIsEmpty() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "math",
                            title = "高等数学",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 2),
                        ),
                    ),
                ),
            ),
        )
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 1, "07:20", "07:50"),
                ClassSlotTime(2, 2, "08:00", "08:45"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "morning",
            pluginId = "demo",
            scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning,
            periodStartNode = 1,
            periodEndNode = 4,
            mutedNodeRanges = listOf(ReminderNodeRange(1, 1)),
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(rule, schedule, profile, fromDate = java.time.LocalDate.of(2026, 2, 23))

        assertEquals(1, plans.size)
        assertEquals("math", plans.single().courseId)
    }

    @Test
    fun flexibleFirstCourseWithOccupancyAndFirstNodeCourseSkipsMorning() {
        val schedule = morningSchedule(
            CourseItem(
                id = "first",
                title = "大学英语",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
            ),
            CourseItem(
                id = "second",
                title = "高等数学",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 2),
            ),
        )
        val rule = flexibleMorningRule(
            ruleId = "early-study-first-node-skip",
            conditions = listOf(
                ReminderCondition(ReminderConditionType.OccupancyExists, occupancyId = "early-study"),
                ReminderCondition(ReminderConditionType.CourseExistsInNodes, nodeRange = ReminderNodeRange(1, 1)),
            ),
            actions = listOf(ReminderAction(ReminderActionType.Skip)),
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = morningProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            customOccupancies = listOf(earlyStudyOccupancy()),
        )

        assertEquals(0, plans.size)
    }

    @Test
    fun flexibleFirstCourseWithoutOccupancyRemindsFirstNodeCourse() {
        val schedule = morningSchedule(
            CourseItem(
                id = "first",
                title = "大学英语",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
            ),
            CourseItem(
                id = "second",
                title = "高等数学",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 2),
            ),
        )
        val rule = flexibleMorningRule(
            ruleId = "no-early-study",
            conditions = listOf(
                ReminderCondition(ReminderConditionType.OccupancyAbsent, occupancyId = "early-study"),
            ),
            actions = listOf(ReminderAction(ReminderActionType.RemindFirstCandidate)),
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = morningProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            customOccupancies = emptyList(),
        )

        assertEquals(1, plans.size)
        assertEquals("first", plans.single().courseId)
    }

    @Test
    fun flexibleFirstCourseWithOccupancyAndEmptyFirstNodeContinuesToSecondNode() {
        val schedule = morningSchedule(
            CourseItem(
                id = "second",
                title = "高等数学",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 2),
            ),
        )
        val rule = flexibleMorningRule(
            ruleId = "early-study-empty-first-node",
            conditions = listOf(
                ReminderCondition(ReminderConditionType.OccupancyExists, occupancyId = "early-study"),
                ReminderCondition(ReminderConditionType.CourseAbsentInNodes, nodeRange = ReminderNodeRange(1, 1)),
            ),
            actions = listOf(ReminderAction(ReminderActionType.ContinueAfterNode, afterNode = 1)),
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = morningProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            customOccupancies = listOf(earlyStudyOccupancy()),
        )

        assertEquals(1, plans.size)
        assertEquals("second", plans.single().courseId)
    }

    @Test
    fun flexibleFirstCourseOccupancyTimeOverlapUsesCustomTimeRange() {
        val schedule = morningSchedule(
            CourseItem(
                id = "first",
                title = "大学英语",
                weeks = listOf(1),
                time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 1),
            ),
        )
        val rule = flexibleMorningRule(
            ruleId = "time-overlap",
            conditions = listOf(
                ReminderCondition(ReminderConditionType.OccupancyOverlapsCourse, occupancyId = "early-study"),
            ),
            actions = listOf(ReminderAction(ReminderActionType.Skip)),
        )
        val overlappingOccupancy = earlyStudyOccupancy().copy(
            timeRange = ReminderTimeRange("08:10", "08:20"),
            linkedNodeRange = null,
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = schedule,
            timingProfile = morningProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
            customOccupancies = listOf(overlappingOccupancy),
        )

        assertEquals(0, plans.size)
    }

    @Test
    fun singleCourseRuleSkipsOccurrencesBeforeTermStart() {
        val plans = planner.expandRule(
            rule = preTermSingleCourseRule(),
            schedule = preTermSchedule(weeks = listOf(1)),
            timingProfile = preTermProfile(),
            fromDate = java.time.LocalDate.of(2026, 9, 1),
            temporaryScheduleOverrides = listOf(preTermMakeUpOverride()),
        )

        assertEquals(false, plans.any { it.message.startsWith("9月3日") })
        assertEquals(true, plans.any { it.message.startsWith("9月7日") })
    }

    @Test
    fun fullTermCourseRuleSkipsOccurrencesBeforeTermStart() {
        val plans = planner.expandRule(
            rule = preTermSingleCourseRule(),
            schedule = preTermSchedule(weeks = emptyList()),
            timingProfile = preTermProfile(),
            fromDate = java.time.LocalDate.of(2026, 9, 1),
            temporaryScheduleOverrides = listOf(preTermMakeUpOverride()),
        )

        assertEquals(false, plans.any { it.message.startsWith("9月3日") })
        assertEquals(true, plans.any { it.message.startsWith("9月7日") })
    }

    @Test
    fun firstCourseRuleSkipsFullTermCourseBeforeTermStart() {
        val rule = ReminderRule(
            ruleId = "morning",
            pluginId = "demo",
            scopeType = ReminderScopeType.FirstCourseOfPeriod,
            period = ReminderDayPeriod.Morning,
            advanceMinutes = 15,
            createdAt = "2026-09-07T00:00:00+08:00",
            updatedAt = "2026-09-07T00:00:00+08:00",
        )

        val plans = planner.expandRule(
            rule = rule,
            schedule = preTermSchedule(weeks = emptyList()),
            timingProfile = preTermProfile(),
            fromDate = java.time.LocalDate.of(2026, 9, 1),
            temporaryScheduleOverrides = listOf(preTermMakeUpOverride()),
        )

        assertEquals(false, plans.any { it.message.startsWith("9月3日") })
        assertEquals(true, plans.any { it.message.startsWith("9月7日") })
    }

    @Test
    fun labelRuleSkipsFullTermCourseBeforeTermStart() {
        val plans = planner.expandRule(
            rule = labelRule(),
            schedule = preTermSchedule(weeks = emptyList()),
            timingProfile = preTermProfile(),
            fromDate = java.time.LocalDate.of(2026, 9, 1),
            temporaryScheduleOverrides = listOf(preTermMakeUpOverride()),
        )

        assertEquals(false, plans.any { it.message.startsWith("9月3日") })
        assertEquals(true, plans.any { it.message.startsWith("9月7日") })
    }

    @Test
    fun expandRulesSkipsLegacyScopeTypes() {
        val legacyRules = listOf(
            ReminderScopeType.SingleCourse,
            ReminderScopeType.TimeSlot,
            ReminderScopeType.Exam,
        ).map { scope ->
            ReminderRule(
                ruleId = "legacy-${scope.name}",
                pluginId = "demo",
                scopeType = scope,
                courseId = "math",
                dayOfWeek = 1,
                startNode = 1,
                endNode = 2,
                advanceMinutes = 15,
                createdAt = "2026-02-23T00:00:00+08:00",
                updatedAt = "2026-02-23T00:00:00+08:00",
            )
        }

        val plans = planner.expandRules(
            rules = legacyRules,
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(emptyList<String>(), plans.map { it.planId })
    }

    @Test
    fun expandRulesStillHandlesSyncableRulesAlongsideLegacyRules() {
        val legacy = ReminderRule(
            ruleId = "legacy-single",
            pluginId = "demo",
            scopeType = ReminderScopeType.SingleCourse,
            courseId = "math",
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRules(
            rules = listOf(legacy, labelRule()),
            schedule = labelSchedule(),
            timingProfile = labelProfile(),
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )

        assertEquals(listOf("label-rule"), plans.map { it.ruleId }.distinct())
    }

    @Test
    fun malformedSlotTimeIsSkippedInsteadOfCrashing() {
        val schedule = TermSchedule(
            termId = "2026-spring",
            updatedAt = "2026-04-27T08:00:00+08:00",
            dailySchedules = listOf(
                DailySchedule(
                    dayOfWeek = 1,
                    courses = listOf(
                        CourseItem(
                            id = "bad",
                            title = "坏时间",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                        ),
                        CourseItem(
                            id = "good",
                            title = "好时间",
                            weeks = listOf(1),
                            time = CourseTimeSlot(dayOfWeek = 1, startNode = 3, endNode = 4),
                        ),
                    ),
                ),
            ),
        )
        // Invalid imported times must not abort the whole reminder sync.
        val profile = TermTimingProfile(
            termStartDate = "2026-02-23",
            slotTimes = listOf(
                ClassSlotTime(1, 2, "8:00", "9:35"),
                ClassSlotTime(3, 4, "10:00", "11:35"),
            ),
        )
        val rule = ReminderRule(
            ruleId = "r",
            pluginId = "demo",
            scopeType = ReminderScopeType.SingleCourse,
            advanceMinutes = 15,
            createdAt = "2026-02-23T00:00:00+08:00",
            updatedAt = "2026-02-23T00:00:00+08:00",
        )

        val plans = planner.expandRule(
            rule = rule.copy(courseId = "bad"),
            schedule = schedule,
            timingProfile = profile,
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )
        assertEquals(emptyList<String>(), plans.map { it.courseId })

        val goodPlans = planner.expandRule(
            rule = rule.copy(ruleId = "r2", courseId = "good"),
            schedule = schedule,
            timingProfile = profile,
            fromDate = java.time.LocalDate.of(2026, 2, 23),
        )
        assertEquals(listOf("good"), goodPlans.map { it.courseId })
    }

    private fun preTermSchedule(weeks: List<Int>): TermSchedule = TermSchedule(
        termId = "2026-autumn",
        updatedAt = "2026-09-01T00:00:00+08:00",
        dailySchedules = listOf(
            DailySchedule(
                dayOfWeek = 1,
                courses = listOf(
                    CourseItem(
                        id = "math",
                        title = "高等数学",
                        weeks = weeks,
                        time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                    ),
                ),
            ),
        ),
    )

    private fun preTermProfile(): TermTimingProfile = TermTimingProfile(
        termStartDate = "2026-09-07",
        slotTimes = listOf(
            ClassSlotTime(1, 2, "08:00", "09:35", "第一节课"),
        ),
    )

    private fun preTermMakeUpOverride(): TemporaryScheduleOverride = TemporaryScheduleOverride(
        id = "pre-term-makeup",
        startDate = "2026-09-03",
        endDate = "2026-09-03",
        sourceDayOfWeek = 1,
    )

    private fun preTermSingleCourseRule(): ReminderRule = ReminderRule(
        ruleId = "pre-term",
        pluginId = "demo",
        scopeType = ReminderScopeType.SingleCourse,
        courseId = "math",
        advanceMinutes = 15,
        createdAt = "2026-09-07T00:00:00+08:00",
        updatedAt = "2026-09-07T00:00:00+08:00",
    )

    private fun morningSchedule(vararg courses: CourseItem): TermSchedule = TermSchedule(
        termId = "2026-spring",
        updatedAt = "2026-04-27T08:00:00+08:00",
        dailySchedules = listOf(DailySchedule(dayOfWeek = 1, courses = courses.toList())),
    )

    private fun morningProfile(): TermTimingProfile = TermTimingProfile(
        termStartDate = "2026-02-23",
        slotTimes = listOf(
            ClassSlotTime(1, 1, "08:00", "08:45"),
            ClassSlotTime(2, 2, "09:00", "09:45"),
            ClassSlotTime(3, 4, "10:00", "11:35"),
        ),
    )

    private fun earlyStudyOccupancy(): ReminderCustomOccupancy = ReminderCustomOccupancy(
        occupancyId = "early-study",
        pluginId = "demo",
        name = "早自习",
        timeRange = ReminderTimeRange("07:10", "07:50"),
        daysOfWeek = listOf(1, 2, 3, 4, 5),
        linkedNodeRange = ReminderNodeRange(1, 1),
        createdAt = "2026-02-23T00:00:00+08:00",
        updatedAt = "2026-02-23T00:00:00+08:00",
    )

    private fun flexibleMorningRule(
        ruleId: String,
        conditions: List<ReminderCondition>,
        actions: List<ReminderAction>,
    ): ReminderRule = ReminderRule(
        ruleId = ruleId,
        pluginId = "demo",
        scopeType = ReminderScopeType.FirstCourseOfPeriod,
        displayName = "上午首课提醒",
        firstCourseCandidate = FirstCourseCandidateScope(nodeRange = ReminderNodeRange(1, 4)),
        conditionMode = ReminderConditionMode.All,
        conditions = conditions,
        actions = actions,
        advanceMinutes = 15,
        createdAt = "2026-02-23T00:00:00+08:00",
        updatedAt = "2026-02-23T00:00:00+08:00",
    )

    private fun labelRule(
        ruleId: String = "label-rule",
        conditions: List<ReminderLabelCondition> = listOf(ReminderLabelCondition("第一节课", ReminderLabelPresence.Exists)),
        actions: List<ReminderLabelAction> = listOf(ReminderLabelAction("第一节课", ReminderLabelActionType.Remind)),
    ): ReminderRule = ReminderRule(
        ruleId = ruleId,
        pluginId = "demo",
        scopeType = ReminderScopeType.LabelRule,
        displayName = "Label rule",
        labelConditions = conditions,
        labelActions = actions,
        advanceMinutes = 15,
        createdAt = "2026-02-23T00:00:00+08:00",
        updatedAt = "2026-02-23T00:00:00+08:00",
    )

    private fun labelSchedule(vararg extraCourses: CourseItem): TermSchedule = TermSchedule(
        termId = "2026-spring",
        updatedAt = "2026-02-23T00:00:00+08:00",
        dailySchedules = listOf(
            DailySchedule(
                dayOfWeek = 1,
                courses = listOf(
                    CourseItem(
                        id = "math",
                        title = "高等数学",
                        weeks = listOf(1),
                        time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
                    ),
                    CourseItem(
                        id = "physics",
                        title = "大学物理",
                        weeks = listOf(1),
                        time = CourseTimeSlot(dayOfWeek = 1, startNode = 3, endNode = 4),
                    ),
                ) + extraCourses,
            ),
        ),
    )

    private fun labelProfile(): TermTimingProfile = TermTimingProfile(
        termStartDate = "2026-02-23",
        slotTimes = listOf(
            ClassSlotTime(1, 2, "08:00", "09:35", "第一节课"),
            ClassSlotTime(3, 4, "10:00", "11:35", "第二节课"),
        ),
    )
}
