package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Test

/** Same-slot courses stay grouped in one cell, so the stack button shows them instead of two narrow lanes. */
class ScheduleThursdayLayoutTest {
    private fun entry(title: String, thursday: Int, rowIndex: Int, inactive: Boolean) = CourseRenderEntry(
        course = CourseItem(
            id = "$title-$rowIndex",
            title = title,
            time = CourseTimeSlot(dayOfWeek = 4, startNode = rowIndex + 1, endNode = rowIndex + 1),
        ),
        placement = CoursePlacement(dayIndex = thursday, rowIndex = rowIndex, rowSpan = 1),
        inactive = inactive,
    )

    @Test fun sameSlotCoursesShareOneCellAndFoldIntoTheStackButton() {
        val entries = listOf(
            entry("学术英语阅读与写作", thursday = 3, rowIndex = 3, inactive = false),
            entry("高级可编程逻辑程序设计与应用", thursday = 3, rowIndex = 3, inactive = true),
            entry("高级可编程逻辑程序设计与应用", thursday = 3, rowIndex = 4, inactive = true),
        )
        val cells = groupCourseCells(entries)
        // The two courses of the 4th period share one cell (the stack button shows the other course);
        // the 5th-period course is its own cell.
        assertEquals(2, cells.size)
        assertEquals(2, cells.single { it.main.course.title.startsWith("学术") }.entries.size)
    }

    @Test fun stableStackOrderKeepsHighlightedImportsAheadOfActiveAndInactiveCourses() {
        val inactive = entry("Inactive", 3, 2, true)
        val first = entry("B", 3, 2, false)
        val next = entry("A", 3, 2, false)
        val imported = entry("Imported", 3, 2, false)
        val spanning = entry("Other span", 3, 2, false).copy(placement = CoursePlacement(3, 2, 2))
        val cells = groupCourseCells(listOf(inactive, spanning, first, next, imported, imported.copy()),
            setOf(imported.course.id, inactive.course.id))
        assertEquals(listOf(imported, first, next, inactive), cells.first().entries)
        assertEquals(listOf(spanning), cells.last().entries)
    }

    @Test fun twoCoursesInOnePeriodSplitTopAndBottom() {
        val stack = stackCellItems(listOf("learning", "advanced"), 52.dp)
        assertEquals(2, stack.pieces.size)
        assertEquals(0.dp, stack.moreHeight)
    }
}
