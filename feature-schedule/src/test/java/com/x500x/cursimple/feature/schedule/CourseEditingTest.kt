package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseDetailField
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseEditingTest {
    private val first = CourseItem(
        "one", "Math", teacher = "Lee", location = "A", time = CourseTimeSlot(1, 1, 2),
        weeks = listOf(1, 3, 5), weekLocations = mapOf(3 to "Lab"),
    )
    private val second = first.copy(
        id = "two", time = CourseTimeSlot(4, 5, 6), weeks = listOf(2, 4),
        reminderStartTime = "14:10", reminderEndTime = "15:40", slotLabelOverride = "Lab",
        weekLocations = emptyMap(), details = listOf(CourseDetailField("Code", "133")), aiRecognized = true,
    )

    @Test fun loneOccurrenceAndUnknownWeekSkipTheChoice() {
        val one = first.copy(weeks = listOf(1))
        val unrelated = listOf(
            one.copy(id = "exam", category = CourseCategory.Exam),
            one.copy(id = "hidden", hidden = true),
            one.copy(id = "purged", purged = true),
            one.copy(id = "placeholder", reminderOnly = true),
        )
        assertNull(timetableEditOptions(one, unrelated, 1).whole)
        assertNull(timetableEditOptions(first, emptyList(), null).whole)
        assertNull(timetableEditOptions(first, emptyList(), 2).whole)
    }

    @Test fun recurringWeekUsesTheSourceWeekAndKeepsAllWeeksImplicit() {
        val recurring = first.copy(weeks = emptyList())
        val options = timetableEditOptions(recurring, listOf(recurring), 3)
        assertEquals(CourseEditMode.Slot, options.whole!!.mode)
        assertEquals("A", options.whole.initial.location)
        assertEquals("Lab", options.single.initial.location)
        val result = options.single.save(second.copy(title = "Workshop", location = "B")).single()
        assertEquals(recurring.copy(weekLocations = mapOf(3 to "B"), weekTitles = mapOf(3 to "Workshop")), result)
    }

    @Test fun singleSlotTracksRenamesAndOnlyEditsTheStoredSlotOfAMovedLesson() {
        val moved = first.copy(time = CourseTimeSlot(6, 7, 8))
        val options = timetableEditOptions(moved, listOf(first, second), 1)
        assertEquals(CourseEditMode.Slot, options.single.mode)
        val result = options.single.save(options.single.initial.copy(title = "Workshop"))
        assertEquals(listOf(first.copy(title = "Workshop", variantOf = "Math")), result)
        val cards = groupCourseLibrary(buildCourseLibrary(emptyList(), result + second))
        assertTrue(cards.first { it.main.course.id == first.id }.isVariant)
        assertFalse(cards.first { it.main.course.id == second.id }.isVariant)
    }

    @Test fun wholeCourseMergesSharedFieldsWithoutCopyingSchedulesOrMetadata() {
        val options = timetableEditOptions(first, listOf(second, first, second), 3)
        assertEquals(CourseEditMode.Weeks, options.single.mode)
        val whole = options.whole!!
        assertEquals(CourseEditMode.Shared, whole.mode)
        assertEquals("A", whole.initial.location)
        fun updated(course: CourseItem) = course.copy(
            title = "Calculus", teacher = "Wang", location = "B", category = CourseCategory.Exam,
            colorArgb = 1L, colorEndArgb = 2L, borderArgb = 3L,
        )
        val result = whole.save(updated(whole.initial).copy(time = CourseTimeSlot(7, 9, 9), weeks = emptyList()))
        assertEquals(listOf(updated(first), updated(second)), result)
    }

    @Test fun timetableRenameKeepsDistinctTeachersAndAppearance() {
        val other = second.copy(teacher = "Wu", colorArgb = 1L)
        val target = timetableEditOptions(first, listOf(other), 1).whole!!
        assertEquals(listOf(first.copy(title = "New"), other.copy(title = "New")), target.save(target.initial.copy(title = "New")))
    }

    @Test fun replacingOrClearingASolidFillRemovesTheOtherSlotsGradientEnd() {
        val solid = first.copy(colorArgb = 1L, borderArgb = 2L)
        val gradient = second.copy(colorArgb = 3L, colorEndArgb = 4L, borderArgb = 5L)
        val target = CourseEditTarget(listOf(solid, gradient))
        for (fill in listOf(6L, null)) {
            val result = target.save(target.initial.copy(colorArgb = fill))
            assertEquals(solid.copy(colorArgb = fill), result.first())
            assertEquals(gradient.copy(colorArgb = fill, colorEndArgb = null), result.last())
        }
    }

    @Test fun changingOnlyTheGradientEndCopiesBothColoursAndBorderEditsKeepEachFill() {
        val gradient = first.copy(colorArgb = 1L, colorEndArgb = 2L)
        val other = second.copy(colorArgb = 3L, borderArgb = 4L)
        val target = CourseEditTarget(listOf(gradient, other))
        val changedEnd = target.save(target.initial.copy(colorEndArgb = 5L))
        assertEquals(other.copy(colorArgb = 1L, colorEndArgb = 5L), changedEnd.last())
        val changedBorder = target.save(target.initial.copy(borderArgb = 6L))
        assertEquals(listOf(gradient.copy(borderArgb = 6L), other.copy(borderArgb = 6L)), changedBorder)
    }

    @Test fun scheduleOnlyChangesKeepTheSlotInTheMainCard() {
        val slot = first.copy(weekLocations = emptyMap())
        val target = timetableEditOptions(slot, listOf(slot, second), 1).single
        val drafts = listOf(
            slot.copy(time = CourseTimeSlot(5, 7, 8)),
            slot.copy(weeks = listOf(2, 6)),
            slot.copy(reminderStartTime = "11:10", reminderEndTime = "12:30"),
        )
        for (draft in drafts) {
            val saved = target.save(draft).single()
            assertNull(saved.variantOf)
            assertEquals(draft, saved)
            val card = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(saved, second))).single()
            assertFalse(card.isVariant)
            assertEquals(CourseEditMode.Shared, card.editTarget.mode)
        }
    }

    @Test fun revertingSharedFieldsRejoinsTheMainCardAndBatchSaveClearsTheMarker() {
        val slot = first.copy(weekLocations = emptyMap())
        val single = timetableEditOptions(slot, listOf(slot, second), 1).single
        for (draft in listOf(
            slot.copy(location = "B"), slot.copy(teacher = "Wu"), slot.copy(colorArgb = 42L), slot.copy(title = "Lab"),
        )) {
            val changed = single.save(draft).single()
            assertEquals(slot.title, changed.variantOf)
            val cards = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(changed, second)))
            assertEquals(second, cards.single { !it.isVariant }.main.course)
            val variant = cards.single { it.isVariant }.editTarget
            val reverted = variant.save(slot.copy(variantOf = changed.variantOf)).single()
            val merged = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(reverted, second))).single()
            assertFalse(merged.isVariant)
            assertEquals(listOf(slot, second), merged.editTarget.save(merged.editTarget.initial))
        }
    }

    @Test fun markedSlotsCanBecomeMainOnlyWhenTheirOriginalNameMatches() {
        val restored = second.copy(variantOf = " Math ")
        val renamed = second.copy(id = "renamed", variantOf = "Physics", location = "B")
        val cards = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(renamed, restored)))
        assertEquals(restored, cards.single { !it.isVariant }.main.course)
        assertEquals(renamed, cards.single { it.isVariant }.main.course)
        val target = CourseEditTarget(listOf(restored, renamed))
        assertEquals(listOf(null, "Physics"), target.save(target.initial).map { it.variantOf })
        assertEquals(listOf(" Math ", null), target.save(target.initial.copy(title = "Physics")).map { it.variantOf })
    }

    @Test fun weekdayFilterKeepsTheUneditedManualSlotAsMainAfterEditingMonday() {
        val monday = first.copy(weekLocations = emptyMap())
        val wednesday = monday.copy(id = "wed", time = CourseTimeSlot(3, 1, 2))
        val catalog = buildCourseLibrary(emptyList(), listOf(monday, wednesday))
        val filter = CourseLibraryFilters(weekdays = setOf(1))
        val visible = filterCourseCards(groupCourseLibrary(catalog), filter, "", emptySet(), false, emptySet()).single()
        assertFalse(visible.isVariant)
        assertTrue(visible.editTarget.separateSlot)
        val saved = visible.editTarget.save(monday.copy(location = "B")).single()
        assertEquals("Math", saved.variantOf)
        val cards = groupCourseLibrary(buildCourseLibrary(emptyList(), listOf(saved, wednesday)))
        assertEquals(wednesday, cards.single { !it.isVariant }.main.course)
        assertEquals(saved, cards.single { it.isVariant }.main.course)
    }

    @Test fun mainCardEditsOnlyMatchingSlotsAndWeeklyCardsUpdateOnlyTheirWeeks() {
        val slot = first.copy(weekLocations = mapOf(1 to "Lab", 3 to "Lab"), weekTeachers = mapOf(5 to "Wu"))
        val divergent = second.copy(id = "other", location = "B")
        val custom = second.copy(id = "colour", colorArgb = 12L)
        val edited = second.copy(id = "individual", variantOf = "Math")
        val entries = buildCourseLibrary(listOf(slot), listOf(second, divergent, custom, edited))
        val cards = groupCourseLibrary(entries)
        assertEquals(5, cards.size)
        assertEquals(5, cards.map { it.key }.distinct().size)
        val main = cards.single { !it.isVariant }
        assertEquals(listOf(second, edited), main.entries.map { it.course })
        val lab = cards.single { it.weekOverride && it.variants.single().location == "Lab" }.editTarget
        assertEquals(listOf(1, 3), lab.weeks)
        assertEquals(
            listOf(slot.copy(weekLocations = mapOf(1 to "C", 3 to "C"))),
            lab.save(lab.initial.copy(location = "C")),
        )
        val withDefaults = slot.copy(weeks = listOf(1, 3, 5, 7))
        val full = buildCourseLibrary(listOf(withDefaults), listOf(second, divergent, custom, edited))
        val batch = groupCourseLibrary(full).single { !it.isVariant }.editTarget
        assertEquals(
            listOf(withDefaults.copy(location = "C"), second.copy(location = "C"), edited.copy(location = "C", variantOf = null)),
            batch.save(batch.initial.copy(location = "C")),
        )
        val separate = filterCourseCards(groupCourseLibrary(full), CourseLibraryFilters(), "", emptySet(),
            onlyNoted = true, notedIds = setOf(divergent.id)).single()
        assertTrue(separate.isVariant)
        assertEquals(listOf(divergent), separate.editTarget.courses)
    }

    @Test fun anImportedOverrideDoesNotBecomeTheMainCardWhenSortChanges() {
        val original = first.copy(weekLocations = emptyMap())
        val override = original.copy(teacher = "Wu")
        val entries = buildCourseLibrary(listOf(original, second), listOf(override))
        for (order in listOf(entries, entries.reversed())) {
            val cards = groupCourseLibrary(order)
            assertEquals(second, cards.single { !it.isVariant }.main.course)
            assertTrue(cards.single { it.isVariant }.main.restorable)
        }
    }

    @Test fun legacyColoursSurviveRenamesAndResettingOneSlotKeepsItsSiblingColour() {
        val colors = mutableMapOf("Math" to 123L, "two" to 456L)
        val courses = listOf(first, second)
        val options = timetableEditOptions(first, courses, 1, colors)
        val whole = options.whole!!
        val renamed = whole.save(whole.initial.copy(title = "New"))
        assertEquals(listOf(123L, 456L), renamed.map { it.colorArgb })
        colors.remove("two")
        val reset = options.single.save(options.single.initial.copy(colorArgb = null))
        clearEditedLegacyColors(reset, courses, colors) { key, value ->
            if (value == null) colors.remove(key) else colors[key] = value
        }
        assertEquals(mapOf("two" to 123L), colors)
    }

    @Test fun searchAndTitleFilterCanReachOnlyTheWeeklyArrangement() {
        val lab = first.copy(weekTitles = mapOf(3 to "Seminar"))
        val catalog = buildCourseLibrary(emptyList(), listOf(lab, second))
        val cards = filterCourseCards(groupCourseLibrary(catalog), CourseLibraryFilters(titles = setOf("Seminar")),
            "lab", emptySet(), false, emptySet())
        val target = cards.single().editTarget
        assertEquals(listOf(3), target.weeks)
        assertEquals("Seminar", target.initial.title)
        assertEquals("Lab", target.initial.location)
        val reset = target.save(target.initial.copy(title = "Math", location = "A"))
        assertEquals(listOf(lab.copy(weekTitles = emptyMap(), weekLocations = emptyMap())), reset)
    }

    @Test fun onlyScheduledWeekWithAnOverrideOpensItsActualValue() {
        val one = first.copy(weeks = listOf(3))
        val options = timetableEditOptions(one, listOf(one), 3)
        assertEquals("Lab", options.single.initial.location)
        assertEquals("A", options.whole!!.initial.location)
        assertEquals(listOf(one.copy(weekLocations = mapOf(3 to "B"))), options.single.save(one.copy(location = "B")))
    }
}
