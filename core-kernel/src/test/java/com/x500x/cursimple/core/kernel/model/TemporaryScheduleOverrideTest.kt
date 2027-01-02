package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TemporaryScheduleOverrideTest {
    @Test fun indexedDaysKeepFirstDuplicateAndMoveIntoHolidaysFromAnotherWeekday() {
        val monday = LocalDate.of(2026, 12, 28)
        val target = monday.plusWeeks(1)
        val one = CourseItem("a", "First", time = CourseTimeSlot(1, 1, 2), weeks = listOf(1))
        val tuesday = one.copy(id = "b", time = CourseTimeSlot(2, 3, 4), weekTitles = mapOf(1 to "Lab"))
        val courses = listOf(one.copy(hidden = true), one, one.copy(title = "Duplicate"),
            one.copy(time = CourseTimeSlot(1, 5, 6)), tuesday, one.copy(id = "placeholder", reminderOnly = true))
        val swap = TemporaryScheduleOverride("swap", targetDate = monday.plusDays(4).toString(), sourceDate = monday.toString())
        val move = TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse, target.toString(),
            monday.plusDays(1).toString(), moveCourseId = "b", moveToStartNode = 3, moveToEndNode = 4)
        val rules = listOf(swap, move, move.copy(id = "duplicate-move"))
        val calendar = HolidayCalendarSettings(false, listOf(HolidayCalendarEntry(target.toString())))
        val index = CourseOccurrenceIndex(courses, null, monday.plusDays(2), rules, calendar)
        assertEquals(listOf("First", "First"), index.on(monday).map { it.title })
        assertEquals(listOf(1, 5), index.on(monday.plusDays(4)).map { it.course.time.startNode })
        assertEquals(emptyList<ScheduledCourseOccurrence>(), index.on(monday.plusDays(1)))
        assertEquals("Lab", index.on(target).single().title)
        assertEquals(1, index.on(target).single().sourceWeek)
        for (offset in -7L..14L) {
            val date = monday.plusDays(offset)
            assertEquals(scheduledCourseOccurrencesOn(date, courses, null, monday.plusDays(2), rules, calendar), index.on(date))
        }
    }

    @Test fun reversedCancellationRangeIncludesBothEndpointsAndHonorsExplicitTarget() {
        val course = CourseItem("1", "课程", time = CourseTimeSlot(1, 3, 4))
        val rule = TemporaryScheduleOverride("cancel", TemporaryScheduleOverrideType.CancelCourse,
            startDate = "2026-10-01", endDate = "2026-09-01", cancelStartNode = 4)
        assertTrue(rule.cancelsCourseOn(LocalDate.parse("2026-09-01"), course))
        assertTrue(rule.cancelsCourseOn(LocalDate.parse("2026-10-01"), course))
        assertFalse(rule.cancelsCourseOn(LocalDate.parse("2026-10-02"), course))
        assertFalse(rule.copy(targetDate = "2026-09-14").cancelsCourseOn(LocalDate.parse("2026-09-01"), course))
    }

    @Test fun partialSwapAndIndividualMoveKeepSeparateSourceWeeks() {
        val first = LocalDate.parse("2026-09-07")
        val second = first.plusWeeks(1)
        val courses = listOf(
            CourseItem("swap", "课程", time = CourseTimeSlot(7, 1, 2), weeks = listOf(1)),
            CourseItem("stay", "课程", time = CourseTimeSlot(1, 3, 4), weeks = listOf(2)),
            CourseItem("move", "课程", time = CourseTimeSlot(2, 1, 2), weeks = listOf(1)),
        )
        val overrides = listOf(
            TemporaryScheduleOverride("partial", targetDate = second.toString(), sourceDate = "2026-09-13",
                makeUpStartNode = 1, makeUpEndNode = 2),
            TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse, second.toString(), "2026-09-08",
                moveCourseId = "move", moveToStartNode = 5, moveToEndNode = 6),
        )
        val actual = scheduledCourseOccurrencesOn(second, courses, null, first, overrides, HolidayCalendarSettings.NONE)
        assertEquals(listOf("swap" to 1, "stay" to 2, "move" to 1), actual.map { it.course.id to it.sourceWeek })
        assertEquals(actual.map { it.course }, coursesScheduledOn(second, courses, overrides, HolidayCalendarSettings.NONE, first))
        assertEquals(actual, CourseOccurrenceIndex(courses, null, first, overrides, HolidayCalendarSettings.NONE).on(second))
    }

    @Test
    fun `explicit date override resolves source date`() {
        val target = LocalDate.of(2026, 5, 6)
        val source = LocalDate.of(2026, 5, 11)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "makeup",
                targetDate = target.toString(),
                sourceDate = source.toString(),
            ),
        )

        assertEquals(source, resolveTemporaryScheduleSourceDate(target, overrides))
        assertEquals(1, resolveTemporaryScheduleSourceDate(target, overrides).dayOfWeek.value)
        assertTrue(resolveTemporaryScheduleSourceDate(target, overrides) != target)
    }

    @Test
    fun `single day override resolves source weekday`() {
        val date = LocalDate.of(2026, 5, 6)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "makeup",
                startDate = "2026-05-06",
                endDate = "2026-05-06",
                sourceDayOfWeek = 1,
            ),
        )

        assertEquals(1, resolveTemporaryScheduleSourceDate(date, overrides).dayOfWeek.value)
        assertTrue(resolveTemporaryScheduleSourceDate(date, overrides) != date)
    }

    @Test
    fun `date range override covers every date in range`() {
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "holiday",
                startDate = "2026-05-04",
                endDate = "2026-05-06",
                sourceDayOfWeek = 5,
            ),
        )

        assertTrue(overrides.first().containsDate(LocalDate.of(2026, 5, 4)))
        assertTrue(overrides.first().containsDate(LocalDate.of(2026, 5, 5)))
        assertTrue(overrides.first().containsDate(LocalDate.of(2026, 5, 6)))
        assertFalse(overrides.first().containsDate(LocalDate.of(2026, 5, 7)))
    }

    @Test
    fun `overlapping overrides prefer the last rule`() {
        val date = LocalDate.of(2026, 5, 5)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "first",
                startDate = "2026-05-04",
                endDate = "2026-05-06",
                sourceDayOfWeek = 1,
            ),
            TemporaryScheduleOverride(
                id = "second",
                startDate = "2026-05-05",
                endDate = "2026-05-05",
                sourceDayOfWeek = 3,
            ),
        )

        assertEquals("second", matchingTemporaryScheduleOverride(date, overrides)?.id)
        assertEquals(3, resolveTemporaryScheduleSourceDate(date, overrides).dayOfWeek.value)
    }

    @Test
    fun `invalid override dates and weekdays are ignored`() {
        val date = LocalDate.of(2026, 5, 6)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "bad-date",
                startDate = "not-a-date",
                endDate = "2026-05-06",
                sourceDayOfWeek = 1,
            ),
            TemporaryScheduleOverride(
                id = "bad-weekday",
                startDate = "2026-05-06",
                endDate = "2026-05-06",
                sourceDayOfWeek = 9,
            ),
        )

        assertNull(matchingTemporaryScheduleOverride(date, overrides))
        assertEquals(date.dayOfWeek.value, resolveTemporaryScheduleSourceDate(date, overrides).dayOfWeek.value)
    }

    @Test
    fun `cancel override cancels matching node range on target date`() {
        val date = LocalDate.of(2026, 5, 6)
        val course = CourseItem(
            id = "math",
            title = "高等数学",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )
        val override = TemporaryScheduleOverride(
            id = "cancel",
            type = TemporaryScheduleOverrideType.CancelCourse,
            targetDate = "2026-05-06",
            cancelStartNode = 2,
            cancelEndNode = 2,
        )

        assertTrue(isCourseTemporarilyCancelled(date, course, listOf(override)))
        assertFalse(isCourseTemporarilyCancelled(date.plusDays(1), course, listOf(override)))
    }

    @Test
    fun `cancel override can target a single course id`() {
        val date = LocalDate.of(2026, 5, 6)
        val target = CourseItem(
            id = "math",
            title = "高等数学",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )
        val other = target.copy(id = "english", title = "大学英语")
        val override = TemporaryScheduleOverride(
            id = "cancel",
            type = TemporaryScheduleOverrideType.CancelCourse,
            targetDate = "2026-05-06",
            cancelStartNode = 1,
            cancelEndNode = 2,
            cancelCourseId = "math",
        )

        assertEquals(listOf(other), filterTemporaryCancelledCourses(date, listOf(target, other), listOf(override)))
    }

    @Test
    fun `整天调课时全天的课都来自来源日`() {
        val date = LocalDate.of(2026, 5, 6)
        val source = LocalDate.of(2026, 5, 11)
        val overrides = listOf(
            TemporaryScheduleOverride(id = "makeup", targetDate = date.toString(), sourceDate = source.toString()),
        )
        val mondayCourse = CourseItem(
            id = "mon",
            title = "高等数学",
            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
        )
        val wednesdayCourse = mondayCourse.copy(
            id = "wed",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )

        assertEquals(source, temporaryScheduleCourseSourceDate(date, mondayCourse, source, overrides))
        assertNull(temporaryScheduleCourseSourceDate(date, wednesdayCourse, source, overrides))
    }

    @Test
    fun `只调指定节次时区间外的课仍按本日`() {
        val date = LocalDate.of(2026, 5, 6)
        val source = LocalDate.of(2026, 5, 11)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "makeup",
                targetDate = date.toString(),
                sourceDate = source.toString(),
                makeUpStartNode = 3,
                makeUpEndNode = 4,
            ),
        )
        fun course(id: String, dayOfWeek: Int, startNode: Int, endNode: Int) = CourseItem(
            id = id,
            title = id,
            time = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = endNode),
        )

        assertEquals(source, temporaryScheduleCourseSourceDate(date, course("mon34", 1, 3, 4), source, overrides))
        assertEquals(date, temporaryScheduleCourseSourceDate(date, course("wed12", 3, 1, 2), source, overrides))
        assertNull(temporaryScheduleCourseSourceDate(date, course("mon12", 1, 1, 2), source, overrides))
        assertNull(temporaryScheduleCourseSourceDate(date, course("wed34", 3, 3, 4), source, overrides))
    }

    @Test
    fun `只调指定节次按区间相交判断而不是完全落入`() {
        val date = LocalDate.of(2026, 5, 6)
        val source = LocalDate.of(2026, 5, 11)
        val overrides = listOf(
            TemporaryScheduleOverride(
                id = "makeup",
                targetDate = date.toString(),
                sourceDate = source.toString(),
                makeUpStartNode = 3,
                makeUpEndNode = 4,
            ),
        )
        val spanning = CourseItem(
            id = "mon",
            title = "连堂",
            time = CourseTimeSlot(dayOfWeek = 1, startNode = 2, endNode = 3),
        )

        assertEquals(source, temporaryScheduleCourseSourceDate(date, spanning, source, overrides))
    }

    @Test
    fun `没有调课时课程按本日的星期几取`() {
        val date = LocalDate.of(2026, 5, 6)
        val wednesdayCourse = CourseItem(
            id = "wed",
            title = "大学英语",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )
        val mondayCourse = wednesdayCourse.copy(
            id = "mon",
            time = CourseTimeSlot(dayOfWeek = 1, startNode = 1, endNode = 2),
        )

        assertEquals(date, temporaryScheduleCourseSourceDate(date, wednesdayCourse, date, emptyList()))
        assertNull(temporaryScheduleCourseSourceDate(date, mondayCourse, date, emptyList()))
    }

    @Test
    fun `节次区间写反也能归位整天调课没有区间`() {
        val whole = TemporaryScheduleOverride(id = "a", targetDate = "2026-05-06", sourceDate = "2026-05-11")
        val reversed = whole.copy(id = "b", makeUpStartNode = 6, makeUpEndNode = 3)
        val single = whole.copy(id = "c", makeUpStartNode = 5)

        assertNull(whole.makeUpNodeRange())
        assertEquals(3..6, reversed.makeUpNodeRange())
        assertEquals(5..5, single.makeUpNodeRange())
    }

    @Test
    fun `旧版落盘的调课记录照旧按整天生效`() {
        // Legacy JSON omits partial-swap bounds.
        val legacyExplicit = """[{"id":"a","type":"make_up","targetDate":"2026-05-06","sourceDate":"2026-05-11"}]"""
        val legacyWeekday = """[{"id":"b","type":"make_up","startDate":"2026-05-06","endDate":"2026-05-06","sourceDayOfWeek":1}]"""
        val legacyCancel =
            """[{"id":"c","type":"cancel_course","targetDate":"2026-05-06","cancelStartNode":1,"cancelEndNode":2}]"""
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val date = LocalDate.of(2026, 5, 6)

        val explicit = json.decodeFromString<List<TemporaryScheduleOverride>>(legacyExplicit)
        assertNull(explicit.single().makeUpNodeRange())
        assertEquals(LocalDate.of(2026, 5, 11), resolveTemporaryScheduleSourceDate(date, explicit))

        val weekday = json.decodeFromString<List<TemporaryScheduleOverride>>(legacyWeekday)
        assertNull(weekday.single().makeUpNodeRange())
        assertEquals(1, resolveTemporaryScheduleSourceDate(date, weekday).dayOfWeek.value)

        val cancel = json.decodeFromString<List<TemporaryScheduleOverride>>(legacyCancel)
        val course = CourseItem(
            id = "math",
            title = "高等数学",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )
        assertTrue(isCourseTemporarilyCancelled(date, course, cancel))

        val reEncoded = json.decodeFromString<List<TemporaryScheduleOverride>>(
            json.encodeToString(explicit),
        )
        assertEquals(explicit, reEncoded)
    }

    @Test
    fun `挪课后原来那天不再出现这门课`() {
        val from = LocalDate.of(2026, 5, 6)
        val to = LocalDate.of(2026, 5, 8)
        val course = CourseItem(
            id = "phy",
            title = "物理实验",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
        )
        val move = TemporaryScheduleOverride(
            id = "mv",
            type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = from.toString(),
            targetDate = to.toString(),
            moveCourseId = "phy",
            moveToStartNode = 5,
            moveToEndNode = 6,
        )

        assertTrue(isCourseMovedAwayFrom(from, course, listOf(move)))
        assertFalse(isCourseMovedAwayFrom(to, course, listOf(move)))
        assertFalse(isCourseMovedAwayFrom(from, course.copy(id = "other"), listOf(move)))
    }

    @Test
    fun `挪到的那天按目标节次与星期给出课程`() {
        val from = LocalDate.of(2026, 5, 6)
        val to = LocalDate.of(2026, 5, 8)
        val course = CourseItem(
            id = "phy",
            title = "物理实验",
            time = CourseTimeSlot(dayOfWeek = 3, startNode = 1, endNode = 2),
            reminderStartTime = "08:00",
            reminderEndTime = "09:35",
        )
        val move = TemporaryScheduleOverride(
            id = "mv",
            type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = from.toString(),
            targetDate = to.toString(),
            moveCourseId = "phy",
            moveToStartNode = 5,
            moveToEndNode = 6,
        )

        val moved = coursesMovedTo(to, listOf(move), courseById = { if (it == "phy") course else null })
        assertEquals(1, moved.size)
        val item = moved.single()
        assertEquals("物理实验", item.title)
        assertEquals(5, item.time.startNode)
        assertEquals(6, item.time.endNode)
        assertEquals(5, item.time.dayOfWeek)
        assertEquals(null, item.reminderStartTime)
        assertEquals(null, item.reminderEndTime)
        val samePeriods = move.copy(moveToStartNode = 1, moveToEndNode = 2)
        assertEquals("08:00", coursesMovedTo(to, listOf(samePeriods), { course }).single().reminderStartTime)

        val none = coursesMovedTo(
            to,
            listOf(move),
            courseById = { course },
            isOriginallyActive = { _, _ -> false },
        )
        assertTrue(none.isEmpty())

        assertTrue(coursesMovedTo(to, listOf(move), courseById = { null }).isEmpty())
    }

    @Test
    fun `挪课不参与整天调课的来源日判定`() {
        val move = TemporaryScheduleOverride(
            id = "mv",
            type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = "2026-05-06",
            targetDate = "2026-05-08",
            moveCourseId = "phy",
            moveToStartNode = 5,
        )
        val date = LocalDate.of(2026, 5, 8)

        assertEquals(date, resolveTemporaryScheduleSourceDate(date, listOf(move)))
        assertNull(move.makeUpNodeRange())
        assertEquals(5..5, move.moveToNodeRange())
    }

    @Test
    fun indexedTermScanMatchesPerDayResolutionForSwapsMovesCancelsAndDuplicateIds() {
        val first = LocalDate.parse("2026-09-07")
        val second = first.plusWeeks(1)
        val duplicate = CourseItem("dup", "重复", time = CourseTimeSlot(1, 1, 2), weeks = listOf(1, 2))
        val courses = listOf(
            duplicate,
            duplicate.copy(title = "后者"),
            CourseItem("stay", "留下", time = CourseTimeSlot(1, 3, 4), weeks = listOf(2)),
            CourseItem("move", "挪走", time = CourseTimeSlot(2, 1, 2), weeks = listOf(1)),
            CourseItem("span", "连堂", time = CourseTimeSlot(7, 1, 2), weeks = listOf(1, 2)),
            CourseItem("range", "停课", time = CourseTimeSlot(3, 3, 4), weeks = (1..3).toList()),
        )
        val overrides = listOf(
            TemporaryScheduleOverride(
                "partial", targetDate = second.toString(), sourceDate = "2026-09-13",
                makeUpStartNode = 1, makeUpEndNode = 2,
            ),
            TemporaryScheduleOverride(
                "legacy", startDate = "2026-09-18", endDate = "2026-09-18", sourceDayOfWeek = 5,
            ),
            TemporaryScheduleOverride(
                "move", TemporaryScheduleOverrideType.MoveCourse, second.toString(), "2026-09-08",
                moveCourseId = "move", moveToStartNode = 5, moveToEndNode = 6,
            ),
            TemporaryScheduleOverride(
                "move-dup", TemporaryScheduleOverrideType.MoveCourse, second.plusDays(1).toString(), first.toString(),
                moveCourseId = "dup", moveToStartNode = 4, moveToEndNode = 4,
            ),
            TemporaryScheduleOverride(
                "cancel", TemporaryScheduleOverrideType.CancelCourse,
                startDate = "2026-09-16", endDate = "2026-09-23",
                cancelCourseId = "range", cancelStartNode = 3, cancelEndNode = 4,
            ),
        )
        val calendar = HolidayCalendarSettings(
            entries = listOf(HolidayCalendarEntry(second.plusDays(2).toString(), HolidayEntryKind.Holiday, "校历")),
        )
        val query = ScheduledCourseQuery(courses, overrides, first)
        val occurrenceIndex = CourseOccurrenceIndex(courses, null, first, overrides, calendar)
        for (offset in 0L..20L) {
            val date = first.plusDays(offset)
            val directDay = resolveScheduleDay(date, overrides, calendar)
            val indexedDay = query.resolve(date, calendar)
            assertEquals(directDay, indexedDay)
            assertEquals(directDay, occurrenceIndex.resolve(date))
            val direct = coursesScheduledOn(date, courses, overrides, calendar, first)
            assertEquals(direct, query.coursesOn(indexedDay))
            assertEquals(direct, query.coursesOn(directDay))
            assertEquals(
                scheduledCourseOccurrencesOn(date, courses, null, first, overrides, calendar),
                occurrenceIndex.on(date),
            )
            val overlap = direct.any { it.time.startNode <= 4 && it.time.endNode >= 3 }
            assertEquals(
                overlap,
                anyCourseScheduledDuring(date, 1, courses, overrides, calendar, first) {
                    it.time.startNode <= 4 && it.time.endNode >= 3
                },
            )
        }
    }

    @Test
    fun adjustmentIndexKeepsLastMakeupAndDoesNotDropLongCancels() {
        val nationalDay = LocalDate.of(2026, 10, 1)
        val calendar = HolidayCalendarSettings()
        val sourceless = TemporaryScheduleOverride(id = "sourceless", targetDate = nationalDay.toString())
        val sourcelessDay = ScheduleAdjustmentIndex(listOf(sourceless)).resolve(nationalDay, calendar)
        assertEquals(resolveScheduleDay(nationalDay, listOf(sourceless), calendar), sourcelessDay)
        assertTrue(sourcelessDay.isHoliday)

        val date = LocalDate.of(2026, 5, 6)
        val explicitSource = date.minusDays(1)
        val explicit = TemporaryScheduleOverride(
            id = "explicit",
            targetDate = date.toString(),
            sourceDate = explicitSource.toString(),
        )
        val legacy = TemporaryScheduleOverride(
            id = "legacy",
            startDate = date.minusDays(1).toString(),
            endDate = date.plusDays(1).toString(),
            sourceDayOfWeek = if (explicitSource.dayOfWeek.value == 1) 3 else 1,
        )
        val none = HolidayCalendarSettings.NONE
        val explicitThenLegacy = listOf(explicit, legacy)
        val legacyThenExplicit = listOf(legacy, explicit)
        val laterLegacy = ScheduleAdjustmentIndex(explicitThenLegacy).resolve(date, none)
        val laterExplicit = ScheduleAdjustmentIndex(legacyThenExplicit).resolve(date, none)
        assertEquals(resolveScheduleDay(date, explicitThenLegacy, none), laterLegacy)
        assertEquals(resolveScheduleDay(date, legacyThenExplicit, none), laterExplicit)
        assertTrue(laterLegacy.sourceDate != laterExplicit.sourceDate)

        val start = LocalDate.of(2020, 1, 1)
        val end = start.plusDays(900)
        val mid = start.plusDays(10)
        val longCancel = TemporaryScheduleOverride(
            id = "long",
            type = TemporaryScheduleOverrideType.CancelCourse,
            startDate = start.toString(),
            endDate = end.toString(),
            cancelCourseId = "a",
            cancelStartNode = 1,
            cancelEndNode = 2,
        )
        val point = TemporaryScheduleOverride(
            id = "point",
            type = TemporaryScheduleOverrideType.CancelCourse,
            targetDate = mid.toString(),
            cancelCourseId = "b",
            cancelStartNode = 1,
            cancelEndNode = 1,
        )
        val move = TemporaryScheduleOverride(
            id = "move",
            type = TemporaryScheduleOverrideType.MoveCourse,
            sourceDate = mid.toString(),
            targetDate = mid.plusDays(1).toString(),
            moveCourseId = "c",
            moveToStartNode = 1,
            moveToEndNode = 1,
        )
        val sameDayMove = move.copy(id = "same", targetDate = mid.toString())
        val samples = listOf(mid, mid.plusDays(1), start, end, end.plusDays(1))
        for (rules in listOf(listOf(longCancel, point, move), listOf(point, longCancel, move), listOf(move, longCancel), listOf(sameDayMove))) {
            val index = ScheduleAdjustmentIndex(rules)
            for (sample in samples) {
                assertEquals(rules.filter { it.changesIndividualCoursesOn(sample) }, index.rulesTouching(sample))
                assertEquals(rules.any { it.changesIndividualCoursesOn(sample) }, index.changesOn(sample))
                assertEquals(resolveScheduleDay(sample, rules, none), index.resolve(sample, none))
            }
        }
        val course = CourseItem("a", "甲", time = CourseTimeSlot(mid.dayOfWeek.value, 1, 2))
        assertEquals(1, scheduledCourseOccurrencesOn(mid, listOf(course), null, mid, emptyList(), none).size)
        assertEquals(
            scheduledCourseOccurrencesOn(mid, listOf(course), null, mid, listOf(longCancel), none),
            CourseOccurrenceIndex(listOf(course), null, mid, listOf(longCancel), none).on(mid),
        )
        assertTrue(scheduledCourseOccurrencesOn(mid, listOf(course), null, mid, listOf(longCancel), none).isEmpty())
    }

    @Test fun forEachTargetDateMatchesTargetDatesIncludingClippedAndEmptyRanges() {
        val span = TemporaryScheduleOverride(
            id = "span",
            type = TemporaryScheduleOverrideType.CancelCourse,
            startDate = "2026-03-10",
            endDate = "2026-03-01",
        )
        val from = LocalDate.of(2026, 3, 4)
        val through = LocalDate.of(2026, 3, 8)
        val visited = ArrayList<LocalDate>()
        span.forEachTargetDate(from, through) { visited.add(it) }
        assertEquals(span.targetDates(from, through), visited)
        assertEquals((0..4).map { from.plusDays(it.toLong()) }, visited)
        val point = TemporaryScheduleOverride(id = "point", targetDate = from.toString())
        assertEquals(listOf(from), point.targetDates(from, through))
        val noneVisited = ArrayList<LocalDate>()
        TemporaryScheduleOverride(id = "open").forEachTargetDate { noneVisited.add(it) }
        assertEquals(emptyList<LocalDate>(), noneVisited)
        assertEquals(
            listOf(LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 10)),
            span.targetDates(through.plusDays(1), through.plusDays(2)),
        )
        assertEquals(emptyList<LocalDate>(), span.targetDates(LocalDate.of(2026, 3, 11), LocalDate.of(2026, 3, 12)))
    }
}
