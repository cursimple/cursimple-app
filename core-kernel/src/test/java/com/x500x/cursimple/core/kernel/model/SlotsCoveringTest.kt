package com.x500x.cursimple.core.kernel.model

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotsCoveringTest {

    @Test fun timingCopyAndDecodeRebuildSortedCoverageWithoutChangingWireFormat() {
        val json = Json { encodeDefaults = true }
        val edited = profile.copy(termStartDate = "2027-02-22", slotTimes = listOf(
            profile.slotTimes.first(), ClassSlotTime(5, 1, "broken", ""), profile.slotTimes[1].copy(startTime = "07:45"),
        ))
        val text = json.encodeToString(TermTimingProfile.serializer(), edited)
        assertTrue("parsed" !in text && "orderedSlots" !in text)
        val loaded = json.decodeFromString(TermTimingProfile.serializer(), text)
        assertEquals(edited, loaded)
        assertEquals(LocalDate.of(2027, 2, 22), loaded.termStartLocalDate())
        assertEquals(listOf(0, 1), loaded.slotsCovering(2, 4).map { it.index })
        assertEquals(null, loaded.slotTimes[1].startLocalTimeOrNull())
        assertEquals(LocalTime.of(7, 45), loaded.slotTimes.last().startLocalTime())
        assertEquals(LocalTime.of(8, 0), profile.slotTimes[1].startLocalTime())
    }

    @Test fun occurrenceUsesSortedOverlapsAndTrimsClockFallbacks() {
        val date = LocalDate.of(2026, 9, 7)
        val timing = profile.copy(slotTimes = listOf(ClassSlotTime(2, 4, "11:00", "13:15"),
            ClassSlotTime(1, 2, " 08:45 ", "10:20")))
        val course = CourseItem("a", "Math", time = CourseTimeSlot(1, 2, 4))
        val result = scheduledCourseOccurrencesOn(date, listOf(course), timing, date, emptyList(), HolidayCalendarSettings.NONE).single()
        assertEquals(LocalTime.of(8, 45), result.start)
        assertEquals(LocalTime.of(13, 15), result.end)
        assertEquals(" 08:45 ", timing.findSlot(1, 2)?.startTime)
        assertEquals(" 08:45 ", timing.slotContaining(2)?.startTime)
        assertEquals("11:00", timing.slotContaining(4)?.startTime)
    }

    private val profile = TermTimingProfile(
        termStartDate = "2026-09-07",
        slotTimes = listOf(
            ClassSlotTime(4, 5, "10:05", "11:40", label = "第二节"),
            ClassSlotTime(1, 2, "08:00", "09:35", label = "第一节"),
            ClassSlotTime(3, 3, "12:00", "13:35", label = "午间课"),
        ),
    )

    @Test
    fun `课程正好占一个时段`() {
        val covering = profile.slotsCovering(1, 2)

        assertEquals(listOf("第一节"), covering.map { it.value.label })
        assertEquals(0, covering.single().index)
    }

    @Test
    fun `课程跨几个时段时按节次先后全部给出`() {
        val covering = profile.slotsCovering(2, 4)

        assertEquals(listOf("第一节", "午间课", "第二节"), covering.map { it.value.label })
        assertEquals(listOf(0, 1, 2), covering.map { it.index })
    }

    @Test
    fun `作息表里没有对应时段时为空`() {
        assertTrue(profile.slotsCovering(9, 10).isEmpty())
        assertTrue(profile.slotsCovering(3, 1).isEmpty())
    }
}
