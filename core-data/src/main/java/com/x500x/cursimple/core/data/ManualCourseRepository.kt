package com.x500x.cursimple.core.data

import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/** A removed course plus when it was removed, so the recycle bin can show and restore it. */
@Serializable
data class DeletedCourse(
    val course: CourseItem,
    val deletedAt: Long,
    /** Term the course belonged to, so restoring puts it back where it was. */
    val termId: String,
)

interface ManualCourseRepository {
    val manualCoursesFlow: Flow<List<CourseItem>>
    suspend fun addCourse(course: CourseItem)
    suspend fun addCourses(courses: List<CourseItem>)

    /** Replace by ID only; editing a missing record must not insert it. */
    suspend fun updateCourse(course: CourseItem)
    /** Save same-ID plugin overrides and edits together. */
    suspend fun saveEdits(courses: List<CourseItem>) {
        replaceAll(mergeCourseEdits(manualCoursesFlow.first(), courses))
    }

    /**
     * Save edits into an explicit [termId], inserting only IDs in [allowedInsertIds] (plugin
     * overrides) so concurrently deleted manual records are never resurrected. Returns the
     * subset of [courses] that were actually persisted.
     */
    suspend fun saveEditsFor(
        termId: String,
        courses: List<CourseItem>,
        allowedInsertIds: Set<String> = emptySet(),
    ): List<CourseItem> {
        saveEdits(courses)
        return courses
    }
    suspend fun removeCourse(courseId: String)
    suspend fun removeFromLibrary(termId: String, selectedIds: Set<String>, syncedCourses: List<CourseItem>)

    /** Deleted courses kept for recovery, newest first. */
    val deletedCoursesFlow: Flow<List<DeletedCourse>>

    suspend fun restoreCourse(courseId: String)
    suspend fun clearDeletedCourses()
    suspend fun replaceAll(courses: List<CourseItem>)
}

/** Select the courses an append would add without replacing an existing manual record. */
fun newRecognizedCourses(current: List<CourseItem>, proposed: List<CourseItem>): List<CourseItem> {
    val ids = current.mapTo(hashSetOf(), CourseItem::id)
    return proposed.filter { ids.add(it.id) }
}

internal data class CourseEditMergeResult(
    val merged: List<CourseItem>,
    val persisted: List<CourseItem>,
)

internal fun mergeCourseEdits(current: List<CourseItem>, edits: List<CourseItem>): List<CourseItem> =
    mergeCourseEditsChecked(current, edits, allowedInsertIds = null).merged

internal fun mergeCourseEditsChecked(
    current: List<CourseItem>,
    edits: List<CourseItem>,
    allowedInsertIds: Set<String>?,
): CourseEditMergeResult {
    val replacements = edits.associateByTo(linkedMapOf()) { it.id }
    val persisted = mutableListOf<CourseItem>()
    val updated = current.map { stored ->
        val edited = replacements.remove(stored.id)
        if (stored.hidden || stored.purged || edited == null) {
            stored
        } else {
            persisted += edited
            edited
        }
    }
    val inserted = replacements.values.filter { allowedInsertIds == null || it.id in allowedInsertIds }
    persisted += inserted
    return CourseEditMergeResult(merged = updated + inserted, persisted = persisted)
}
