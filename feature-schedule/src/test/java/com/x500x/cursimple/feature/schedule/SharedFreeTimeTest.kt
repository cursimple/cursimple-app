package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.HolidayCalendarEntry
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SharedFreeTimeTest {
    private val monday = LocalDate.of(2026, 9, 14)
    private val termStart = monday
    private fun course(id: String, day: Int, start: Int, end: Int) =
        CourseItem(id, id, weeks = (1..18).toList(), time = CourseTimeSlot(day, start, end))

    private fun runsOn(runs: List<FreeRun>, date: LocalDate) = runs.filter { it.date == date }.map { it.startNode to it.endNode }

    @Test
    fun aPeriodIsFreeOnlyWhenNeitherPersonHasAClass() {
        val mine = listOf(course("m", 1, 1, 2))
        val theirs = listOf(course("t", 1, 3, 4))
        val runs = sharedFreeRuns(mine, termStart, theirs, termStart, monday, periodCount = 6)
        // Monday: periods 1-4 are busy for one of them, so 5-6 are the shared free run.
        assertEquals(listOf(5 to 6), runsOn(runs, monday))
    }

    @Test
    fun overlappingClassesLeaveTheirPeriodsFreeForBoth() {
        val mine = listOf(course("m", 2, 1, 2))
        val theirs = listOf(course("t", 2, 4, 5))
        val runs = sharedFreeRuns(mine, termStart, theirs, termStart, monday, periodCount = 6)
        val tuesday = monday.plusDays(1)
        // Free: 3 on its own, and 6.
        assertEquals(listOf(3 to 3, 6 to 6), runsOn(runs, tuesday))
    }

    @Test
    fun aFreeWeekdayIsOneRunOfAllPeriods() {
        val runs = sharedFreeRuns(emptyList(), termStart, emptyList(), termStart, monday, periodCount = 4)
        assertEquals(listOf(1 to 4), runsOn(runs, monday.plusDays(6)))
        assertEquals(7, runs.size)
    }

    @Test
    fun theWeekIsAlwaysMondayBasedWhateverDayIsGiven() {
        val wednesday = monday.plusDays(2)
        val runs = sharedFreeRuns(emptyList(), termStart, emptyList(), termStart, wednesday, periodCount = 2)
        assertEquals(monday, runs.first().date)
        assertEquals(7, runs.map { it.date }.distinct().size)
    }

    @Test
    fun theirTermStartDecidesWhichWeekTheirClassesFallIn() {
        // Their course only runs in week 2 of their own term, which starts a week later than ours.
        val theirs = listOf(CourseItem("t", "t", weeks = listOf(1), time = CourseTimeSlot(1, 1, 2)))
        val theirStart = monday.plusDays(7)
        val runs = sharedFreeRuns(emptyList(), termStart, theirs, theirStart, monday, periodCount = 2)
        // In our week 1 they have no class yet, so periods 1-2 are free for both.
        assertEquals(listOf(1 to 2), runsOn(runs, monday))
    }

    @Test
    fun periodCountFallsBackWhenTheTimingProfileIsEmpty() {
        assertEquals(DEFAULT_PERIOD_COUNT, periodCountOf(null))
        assertEquals(DEFAULT_PERIOD_COUNT, periodCountOf(0))
        assertEquals(10, periodCountOf(10))
    }

    @Test
    fun titlesLandOnTheirPeriodsAndFreePeriodsStayNull() {
        val mine = listOf(course("linear", 1, 2, 3))
        val titles = busyTitlesOn(monday, mine, termStart, periodCount = 5)
        // Periods 1..5 -> index 0..4: only 2 and 3 carry the course title.
        assertEquals(listOf(null, "linear", "linear", null, null), titles)
    }

    @Test
    fun hiddenCoursesDoNotCountAsBusyInTheGrid() {
        val hidden = course("hidden", 1, 1, 2).copy(hidden = true)
        val titles = busyTitlesOn(monday, listOf(hidden), termStart, periodCount = 3)
        assertEquals(listOf<String?>(null, null, null), titles)
    }

    @Test
    fun theLastPeriodIsReadableAndFreeOnlyWhenBothAreFree() {
        val mine = listOf(course("m", 1, 12, 12))
        val theirs = emptyList<CourseItem>()
        val day = compareWeek(monday, SharedTimetable(mine, termStart), SharedTimetable(theirs, termStart)).days[0]
        assertEquals(11, day.free.single().endNode)
        assertEquals(12, day.blocks.last().startNode)
        assertEquals(mine.single().title, day.blocks.last().mine.single().title)
    }

    @Test fun oneOverlapHasBothOwnersAndNeitherSideIsFree() {
        val me = SharedTimetable(listOf(course("m", 1, 1, 3)), monday)
        val them = SharedTimetable(listOf(course("t", 1, 3, 4)), monday)
        val week = compareWeek(monday, me, them, periodCount = 6)
        val day = week.days.first()
        assertEquals(listOf(1, 3, 4, 5), day.blocks.map { it.startNode })
        assertEquals("m", day.blocks[1].mine.single().title)
        assertEquals("t", day.blocks[1].theirs.single().title)
        assertEquals(38, week.freeCount)
    }

    @Test fun realClocksLineUpEvenWhenPeriodNumbersDiffer() {
        val slots = listOf(ClassSlotTime(1, 1, "08:00", "08:45"), ClassSlotTime(2, 2, "09:00", "09:45"),
            ClassSlotTime(3, 3, "10:00", "10:45"))
        val my = SharedTimetable(emptyList(), monday, timingSlots = slots)
        val other = SharedTimetable(listOf(course("early", 1, 1, 1), course("late", 1, 2, 2).copy(
            reminderStartTime = "10:00", reminderEndTime = "10:30")), monday,
            timingSlots = listOf(ClassSlotTime(1, 1, "08:45", "09:20")))
        val day = compareWeek(monday, my, other).days.first()
        assertEquals(1, day.free.single().length)
        assertEquals("early", day.blocks[1].theirs.single().title)
        assertEquals("late", day.blocks[2].theirs.single().title)
    }

    @Test fun movesUseSourceWeekDetailsAndCanceledOrHiddenLessonsDoNotBlock() {
        val changes = listOf(TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
            targetDate = "2026-09-22", sourceDate = "2026-09-14", moveCourseId = "a", moveToStartNode = 3, moveToEndNode = 4),
            TemporaryScheduleOverride("cancel", TemporaryScheduleOverrideType.CancelCourse,
                targetDate = "2026-09-23", cancelCourseId = "c", cancelStartNode = 1, cancelEndNode = 2))
        val mine = SharedTimetable(listOf(
            course("a", 1, 1, 2).copy(weeks = listOf(1), weekTitles = mapOf(1 to "Lab"),
                weekLocations = mapOf(1 to "Room B"), weekTeachers = mapOf(1 to "Lee")),
            course("b", 1, 1, 2), course("c", 3, 1, 2), course("d", 3, 1, 2).copy(reminderOnly = true),
            course("e", 3, 1, 2).copy(purged = true), course("f", 3, 1, 2).copy(hidden = true),
        ), monday)
        val week = compareWeek(monday.plusWeeks(1), mine, SharedTimetable(emptyList(), monday), changes,
            HolidayCalendarSettings(false, listOf(HolidayCalendarEntry("2026-09-21"))))
        val moved = week.days[1].blocks.single { !it.free }
        assertEquals(3, moved.startNode)
        assertEquals("Lab", moved.mine.single().title)
        assertEquals("Lee", moved.mine.single().teacher)
        assertEquals("Room B", moved.mine.single().location)
        assertEquals(82, week.freeCount)
    }

    @Test fun sameTitleDoesNotMergeDifferentRoomsOrDiscardSimultaneousLessons() {
        val item = course("a", 2, 1, 2).copy(title = "Lab", location = "One")
        val other = course("b", 2, 3, 4).copy(title = "Lab", location = "Two")
        val week = compareWeek(monday, SharedTimetable(listOf(item, other, other.copy(id = "c", location = "Three")), monday), null)
        assertEquals(listOf("One"), week.days[1].blocks[0].mine.map { it.location })
        assertEquals(listOf("Two", "Three"), week.days[1].blocks[1].mine.map { it.location })
    }

    @Test fun lunchClassSplitsFreeTimeWithoutBlockingUnrelatedPeriods() {
        val me = SharedTimetable(emptyList(), monday, timingSlots = listOf(
            ClassSlotTime(1, 1, "10:00", "10:45"), ClassSlotTime(2, 2, "11:00", "11:45"),
            ClassSlotTime(3, 3, "14:00", "14:45"), ClassSlotTime(4, 4, "15:00", "15:45")))
        val other = SharedTimetable(listOf(course("lunch", 1, 1, 1)), monday,
            timingSlots = listOf(ClassSlotTime(1, 1, "11:45", "14:00")))
        val week = compareWeek(monday, me, other)
        val day = week.days.first()
        assertEquals(listOf(1 to 2, 3 to 4), day.free.map { it.startNode to it.endNode })
        assertEquals("lunch", day.outside.single().lesson.title)
        assertEquals(false, day.outside.single().mine)
        assertEquals(28, week.freeCount)
    }

    @Test fun customEveningTimeDoesNotOccupyTheLastPeriod() {
        val late = course("after", 1, 1, 1).copy(reminderStartTime = "19:00", reminderEndTime = "20:00")
        val mine = SharedTimetable(listOf(late), monday, timingSlots = listOf(ClassSlotTime(1, 1, "08:00", "08:45")))
        val day = compareWeek(monday, mine, null).days.first()
        assertEquals(1, day.free.single().length)
        assertEquals(true, day.outside.single().mine)
    }

    @Test fun senderNumberingAndNextWeeksMoveDoNotCreateExtraPeriods() {
        val mine = SharedTimetable(listOf(course("m", 1, 1, 1)), monday, timingSlots = listOf(
            ClassSlotTime(1, 1, "08:00", "08:45"), ClassSlotTime(2, 2, "09:00", "09:45")))
        val other = SharedTimetable(listOf(course("their", 1, 9, 10)), monday, timingSlots = listOf(
            ClassSlotTime(9, 9, "09:00", "09:20"), ClassSlotTime(10, 10, "09:20", "09:45")))
        val move = TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
            targetDate = "2026-09-23", sourceDate = "2026-09-21", moveCourseId = "m", moveToStartNode = 6, moveToEndNode = 7)
        val week = compareWeek(monday, mine, other, listOf(move))
        assertEquals(2, week.periods)
        assertEquals(12, week.freeCount)
        assertEquals("their", week.days.first().blocks.last().theirs.single().title)
        assertEquals(7, compareWeek(monday.plusWeeks(1), mine, other, listOf(move)).periods)
    }

    @Test fun bundledBellDoesNotMakeAnAdjacentPeriodBusy() {
        val me = SharedTimetable(listOf(course("half", 1, 1, 1)), monday,
            timingSlots = listOf(ClassSlotTime(1, 2, "08:00", "09:45")))
        val week = compareWeek(monday, me, SharedTimetable(emptyList(), null))
        val gap = week.days.first().free.single()
        assertEquals(2, gap.startNode)
        assertEquals(2, gap.endNode)
    }

    @Test fun indexedComparisonKeepsTheSameFreeRunsForMovedAndHolidayWeeks() {
        val changes = listOf(TemporaryScheduleOverride("move", TemporaryScheduleOverrideType.MoveCourse,
            targetDate = "2026-09-22", sourceDate = "2026-09-14", moveCourseId = "a", moveToStartNode = 3, moveToEndNode = 4))
        val mine = listOf(course("a", 1, 1, 2), course("b", 3, 5, 6), course("c", 7, 2, 3))
        val calendar = HolidayCalendarSettings(false, listOf(HolidayCalendarEntry("2026-09-23")))
        val direct = compareWeek(monday.plusWeeks(1), SharedTimetable(mine, monday), null, changes, calendar, 8)
        assertEquals(7, direct.days.size)
        val movedDay = direct.days[1]
        assertEquals(listOf(3 to 4), movedDay.blocks.filter { !it.free }.map { it.startNode to it.endNode })
        assertEquals("a", movedDay.blocks.single { !it.free }.mine.single().title)
        assertEquals(listOf(1 to 8), direct.days[2].free.map { it.startNode to it.endNode })
    }

    @Test fun periodsOutsideMyProfileAndMissingDatesDoNotDisappear() {
        val me = SharedTimetable(emptyList(), monday, timingSlots = listOf(ClassSlotTime(1, 2, "08:00", "09:45")))
        val them = SharedTimetable(listOf(course("after", 7, 8, 9).copy(weeks = listOf(1))), null)
        assertEquals(9, compareWeek(monday, me, them).days.last().blocks.last().endNode)
        assertEquals(63, compareWeek(monday.plusWeeks(1), me, them).freeCount)
    }
}
