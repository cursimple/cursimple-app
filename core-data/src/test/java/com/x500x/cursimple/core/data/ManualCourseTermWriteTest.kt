package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 合并学期要写「指定学期」的桶，空的学期 id 不能落回旧键。 */
class ManualCourseTermWriteTest {

    @Test
    fun `each term gets its own bucket key`() {
        assertEquals("manual_courses_json__term-a", coursesBucketKey("term-a"))
        assertEquals("manual_courses_json__term-b", coursesBucketKey("term-b"))
    }

    @Test
    fun `no term means the legacy bucket`() {
        assertEquals("manual_courses_json", coursesBucketKey(""))
    }

    @Test
    fun `writing a named term is refused for a blank id`() {
        assertNull(writableCoursesKey(""))
        assertEquals("manual_courses_json__term-a", writableCoursesKey("term-a"))
    }

    @Test
    fun batchDeletionRemovesManualCoursesAndMasksSyncedCourses() {
        fun course(id: String) = CourseItem(id, id, time = CourseTimeSlot(1, 1, 1))
        val original = course("synced")
        val fresh = course("fresh-sync")
        val kept = course("kept")
        val result = applyCourseLibraryDeletion(
            current = listOf(kept, course("manual"), original.copy(title = "Edited")),
            selectedIds = setOf("manual", original.id, fresh.id),
            syncedCourses = listOf(original, fresh),
        )
        assertEquals(listOf(kept, original.copy(hidden = true), fresh.copy(hidden = true)), result)
    }

    @Test
    fun batchEditUpsertsByIdAndRetainsUnrelatedAndHiddenRecords() {
        fun course(id: String) = CourseItem(id, id, time = CourseTimeSlot(1, 1, 1))
        val current = listOf(course("manual"), course("kept"), course("removed").copy(hidden = true))
        val edited = course("manual").copy(teacher = "Wu")
        val inserted = course("plugin")
        val edits = listOf(edited, inserted, inserted, course("removed"))
        val saved = mergeCourseEdits(current, edits)
        assertEquals(listOf(edited, current[1], current[2], inserted), saved)
        assertEquals(saved, mergeCourseEdits(saved, edits))
    }

    @Test
    fun checkedBatchEditDoesNotResurrectDeletedManualRecordsWhileAllowingPluginOverrides() {
        fun course(id: String) = CourseItem(id, id, time = CourseTimeSlot(1, 1, 1))
        val current = listOf(course("manual"), course("removed").copy(hidden = true))
        val deletedManual = course("deleted-manual").copy(title = "Ghost")
        val pluginOverride = course("plugin-1").copy(location = "B202")
        val updatedManual = course("manual").copy(teacher = "Li")

        val result = mergeCourseEditsChecked(
            current = current,
            edits = listOf(updatedManual, deletedManual, pluginOverride, course("removed")),
            allowedInsertIds = setOf("plugin-1"),
        )
        assertEquals(listOf(updatedManual, current[1], pluginOverride), result.merged)
        assertEquals(listOf(updatedManual, pluginOverride), result.persisted)

        val staleOnly = mergeCourseEditsChecked(
            current = current,
            edits = listOf(deletedManual, course("removed")),
            allowedInsertIds = emptySet(),
        )
        assertEquals(current, staleOnly.merged)
        assertEquals(emptyList<CourseItem>(), staleOnly.persisted)
    }
}
