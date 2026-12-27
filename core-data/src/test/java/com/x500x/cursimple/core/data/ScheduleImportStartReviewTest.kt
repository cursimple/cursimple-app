package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleImportStartReviewTest {
    private fun course(
        index: Int,
        title: String = "Course $index",
        day: Int = (index % 5) + 1,
        start: Int = ((index / 5) * 2) + 1,
        weeks: List<Int> = (1..16).toList(),
        location: String = "Room $index",
        teacher: String = "Teacher $index",
    ) = CourseItem(
        id = "c-$index",
        title = title,
        teacher = teacher,
        location = location,
        weeks = weeks,
        time = CourseTimeSlot(day, start, start + 1),
    )

    @Test fun initialAndNewTermImportsAlwaysPromptWhenCoursesExist() {
        val items = listOf(course(1))
        assertTrue(shouldRequestTermStartReviewOnImport(false, emptyList(), items, null, null))
        assertTrue(shouldRequestTermStartReviewOnImport(true, emptyList(), items, null, null))
        assertFalse(shouldRequestTermStartReviewOnImport(true, emptyList(), emptyList(), null, null))
    }

    @Test fun identicalAndMinorBulkImportsDoNotPromptAgain() {
        val semester = (0 until 10).map { course(it) }
        // Identical re-sync
        assertFalse(shouldRequestTermStartReviewOnImport(false, semester, semester, "2026-09-07", null))
        // Identical re-sync with same startDate
        assertFalse(shouldRequestTermStartReviewOnImport(false, semester, semester, "2026-09-07", LocalDate.of(2026, 9, 7)))
        // Location & teacher edits across all courses do not change schedule weeks/slots
        val renamedRooms = semester.map { it.copy(location = "New ${it.location}", teacher = "New ${it.teacher}") }
        assertFalse(shouldRequestTermStartReviewOnImport(false, semester, renamedRooms, "2026-09-07", null))
        // Adding 2 electives or tweaking 3 of 10 courses stays below major-change threshold
        val plusTwo = semester + listOf(course(10), course(11))
        assertFalse(shouldRequestTermStartReviewOnImport(false, semester, plusTwo, "2026-09-07", null))
        val threeTweaked = semester.drop(3) + listOf(course(10), course(11), course(12))
        assertFalse(shouldRequestTermStartReviewOnImport(false, semester, threeTweaked, "2026-09-07", null))
    }

    @Test fun majorBulkChangesOrNewStartDatePromptForReview() {
        val semester = (0 until 10).map { course(it) }
        // 40% replaced (4 of 10)
        val fourReplaced = semester.drop(4) + (10 until 14).map { course(it) }
        assertTrue(shouldRequestTermStartReviewOnImport(false, semester, fourReplaced, "2026-09-07", null))
        // New semester (all different)
        val nextSemester = (20 until 30).map { course(it) }
        assertTrue(shouldRequestTermStartReviewOnImport(false, semester, nextSemester, "2026-09-07", null))
        // Large timetable (18 courses) with 6 slots replaced (>= 6 threshold)
        val large = (0 until 18).map { course(it) }
        val sixReplaced = large.drop(6) + (20 until 26).map { course(it) }
        assertTrue(shouldRequestTermStartReviewOnImport(false, large, sixReplaced, "2026-09-07", null))
        // Explicit startDate change triggers review even when courses are unchanged
        assertTrue(shouldRequestTermStartReviewOnImport(false, semester, semester, "2026-09-07", LocalDate.of(2027, 2, 22)))
        // Shifting weeks across half the courses counts as a major change
        val shiftedWeeks = semester.mapIndexed { idx, item -> if (idx < 4) item.copy(weeks = (5..20).toList()) else item }
        assertTrue(shouldRequestTermStartReviewOnImport(false, semester, shiftedWeeks, "2026-09-07", null))
    }
}
