package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import org.junit.Test

class ScheduleThursdayLayoutTest {
    private val slots = List(6) { SlotClock(480 + 60 * it, 540 + 60 * it) }
    private val timeline = GridTimeline.build(slots, emptyList())
    private fun entry(title: String, thursday: Int, rowIndex: Int, inactive: Boolean) = CourseRenderEntry(
        course = CourseItem(
            id = "$title-$rowIndex",
            title = title,
            time = CourseTimeSlot(dayOfWeek = 4, startNode = rowIndex + 1, endNode = rowIndex + 1),
        ),
        placement = CoursePlacement(dayIndex = thursday, rowIndex = rowIndex, rowSpan = 1),
        inactive = inactive,
    )

    @Test fun currentCourseOwnsTheWholePeriodAndAdjacentInactiveCourseRemains() {
        val entries = listOf(
            entry("学术英语阅读与写作", thursday = 3, rowIndex = 3, inactive = false),
            entry("高级可编程逻辑程序设计与应用", thursday = 3, rowIndex = 3, inactive = true),
            entry("高级可编程逻辑程序设计与应用", thursday = 3, rowIndex = 4, inactive = true),
        )
        val visible = weekGridEntries(entries, slots, emptyList())
        assertEquals(listOf(entries[0], entries[2]), visible)
        val cells = groupCourseCells(visible, timeline, 0.2f)
        assertEquals(2, cells.size)
        assertEquals(listOf(entries[0]), cells.single { !it.main.inactive }.entries)
    }

    @Test fun stableStackOrderKeepsHighlightedImportsAheadOfActiveAndInactiveCourses() {
        val inactive = entry("Inactive", 3, 2, true)
        val first = entry("B", 3, 2, false)
        val next = entry("A", 3, 2, false)
        val imported = entry("Imported", 3, 2, false)
        val spanning = entry("Other span", 3, 2, false).copy(placement = CoursePlacement(3, 2, 2))
        val cells = groupCourseCells(listOf(inactive, spanning, first, next, imported, imported.copy()),
            timeline, 0.2f, setOf(imported.course.id, inactive.course.id))
        assertEquals(listOf(imported, first, next, inactive), cells.first().entries)
        assertEquals(listOf(spanning), cells.last().entries)
    }

    @Test fun twoCurrentCoursesInOnePeriodShareACellForTheCountBadgeAndSwitcher() {
        val first = entry("lab", 3, 1, false)
        val second = entry("math", 3, 1, false)
        val cells = groupCourseCells(listOf(first, second, first.copy()), timeline, 0.2f)
        assertEquals(listOf(listOf(first, second)), cells.map { it.entries })
        assertEquals(listOf(first.course, second.course), cells.single().siblings)
    }

    @Test fun typedHoursOverrideSharedPeriodAndTouchingTimesRemainSeparate() {
        val lab = entry("lab", 5, 0, false).let {
            it.copy(course = it.course.copy(reminderStartTime = "08:30", reminderEndTime = "10:30"),
                placement = CoursePlacement(5, 0, 3), movedIn = true, sourceWeekIndex = 13)
        }
        val old = entry("old", 5, 0, true)
        val previous = old.copy(course = old.course.copy(reminderStartTime = "08:00", reminderEndTime = "08:30"))
        val partial = entry("partial", 5, 2, true)
        val otherDay = entry("other", 4, 0, true)
        val next = entry("next", 5, 3, true)
        assertEquals(listOf(lab, previous, otherDay, next), weekGridEntries(
            listOf(lab, old, previous, partial, otherDay, next), slots, emptyList()))
    }

    @Test fun noBellTimesUseResolvedRowsAndDontHideUnrelatedPeriods() {
        val live = entry("now", 1, 3, false)
        val past = entry("old", 1, 2, true).copy(placement = CoursePlacement(1, 2, 2))
        val adjacent = entry("later", 1, 4, true)
        assertEquals(listOf(live, adjacent), weekGridEntries(listOf(live, past, adjacent), emptyList(), emptyList()))
    }

    @Test fun overlappingInactiveCoursesStayAccessibleAsOneGreyCellWithoutAPlusChip() {
        val old = entry("old", 2, 0, true).copy(placement = CoursePlacement(2, 0, 2))
        val middle = entry("middle", 2, 1, true)
        val later = entry("later", 2, 2, true)
        val cells = groupCourseCells(listOf(later, middle, old), timeline, 0.2f)
        assertEquals(listOf(listOf(old, middle), listOf(later)), cells.map { it.entries })
    }

    @Test fun eventBlocksOnlyTheConflictingReference() {
        val event = ScheduleEvent("event", "meeting", "2026-10-08", "08:30", "09:00")
        val first = entry("old", 0, 0, true)
        val next = entry("next", 0, 1, true)
        val active = entry("active", 0, 0, false)
        assertEquals(listOf(next), weekGridEntries(listOf(first, next), slots, listOf(listOf(event))))
        assertEquals(listOf(active), weekGridEntries(listOf(active), slots, listOf(listOf(event))))
    }
}
