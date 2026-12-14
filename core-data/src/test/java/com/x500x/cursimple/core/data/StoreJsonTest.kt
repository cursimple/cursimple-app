package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermSchedule
import java.util.concurrent.Executors
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreJsonTest {
    private inline fun <reified T> checkFormats(value: T) {
        val old = storeJson.encodeToString(value)
        val compact = compactStoreJson.encodeToString(value)
        assertEquals(value, storeJson.decodeFromString<T>(compact))
        assertEquals(value, compactStoreJson.decodeFromString<T>(old))
        assertTrue(compact.length < old.length)
    }

    @Test fun compactRecordsRoundTripInBothDirections() {
        val course = CourseItem("a", "物理", time = CourseTimeSlot(1, 1, 2))
        val exam = course.copy(id = "b", category = CourseCategory.Exam, weeks = listOf(3),
            weekLocations = mapOf(3 to "东楼"), weekTeachers = mapOf(3 to "李老师"), aiRecognized = true,
            reminderStartTime = "08:12", reminderEndTime = "09:30", colorArgb = 123L)
        checkFormats(TermSchedule("term", "now", listOf(DailySchedule(1, listOf(course, exam))), sourcePluginId = "school"))
        checkFormats(listOf(DeletedCourse(course.copy(hidden = true, purged = true), 34L, "term")))
        checkFormats(listOf(MemoNote("m", body = "- [ ] 复习", completed = true, pinned = true)))
        checkFormats(listOf(ScheduleEvent("e", "复习", "2026-09-01", "08:15", "09:30", repeatWeekly = true, reminderMinutes = 0)))
    }

    @Test fun simultaneousReadersReuseOnlyMatchingSnapshots() {
        val decoder = SnapshotDecoder(compactStoreJson, TermSchedule.serializer())
        val first = TermSchedule("first", "1")
        val second = first.copy(termId = "second")
        val raw = storeJson.encodeToString(first)
        val workers = Executors.newFixedThreadPool(4)
        try {
            val reads = List(16) { workers.submit<TermSchedule> { decoder.decode(raw) } }.map { it.get() }
            reads.forEach { assertSame(reads.first(), it) }
            assertEquals(second, decoder.decode(storeJson.encodeToString(second)))
            assertNull(decoder.decodeOrNull(null))
            assertNull(decoder.decodeOrNull("broken"))
            assertThrows(SerializationException::class.java) { decoder.decode("broken") }
            assertEquals(first, decoder.decode(raw))
        } finally {
            workers.shutdownNow()
        }
    }
}
