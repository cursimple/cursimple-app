package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.TermSchedule
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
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

    @Test fun catalogChangesPreserveOtherTermsAndForgetRemovedOrBrokenValues() = runBlocking {
        val first = TermSchedule("first", "v1")
        val second = TermSchedule("second", "v1")
        val changed = first.copy(updatedAt = "v2")
        val a = compactStoreJson.encodeToString(first)
        val b = compactStoreJson.encodeToString(second)
        val updated = compactStoreJson.encodeToString(changed)
        val catalog = flowOf(
            mapOf("a" to a, "b" to b),
            mapOf("a" to updated, "b" to b, "empty" to null),
            mapOf("a" to "broken", "empty" to null),
            mapOf("b" to b, "a" to a),
        ).decodeTermCatalog { raw -> raw?.let { runCatching { compactStoreJson.decodeFromString<TermSchedule>(it) }.getOrNull() } }
        val snapshots = catalog.toList()
        assertEquals(mapOf("a" to first, "b" to second), snapshots.first())
        assertEquals(mapOf("a" to changed, "b" to second, "empty" to null), snapshots[1])
        assertSame(snapshots.first()["b"], snapshots[1]["b"])
        assertEquals(mapOf("a" to null, "empty" to null), snapshots[2])
        assertEquals(listOf(second, first), snapshots.last().values.toList())
        assertEquals(snapshots, catalog.toList())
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

    @Test fun separateDecodersShareOneParseOfTheSameText() {
        val raw = storeJson.encodeToString(TermSchedule("shared", "1"))
        val copy = String(raw.toCharArray())
        val first = SnapshotDecoder(compactStoreJson, TermSchedule.serializer())
        val second = SnapshotDecoder(compactStoreJson, TermSchedule.serializer())
        val parsed = first.decode(raw)
        assertSame(parsed, second.decode(copy))
        val course = CourseItem("a", "物理", time = CourseTimeSlot(1, 1, 2))
        val courseSerializer = ListSerializer(CourseItem.serializer())
        val courseRaw = compactStoreJson.encodeToString(courseSerializer, listOf(course))
        val courses = SnapshotDecoder(compactStoreJson, courseSerializer)
        val coursesAgain = SnapshotDecoder(compactStoreJson, ListSerializer(CourseItem.serializer()))
        assertSame(courses.decode(courseRaw), coursesAgain.decode(String(courseRaw.toCharArray())))
        assertSame(parsed, first.decode(raw))
    }
}
