package com.x500x.cursimple.app.mcp

import com.x500x.cursimple.app.AppContainer
import com.x500x.cursimple.app.TermSnapshot
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.event.DataStoreScheduleEventRepository
import com.x500x.cursimple.core.data.note.CourseNote
import com.x500x.cursimple.core.data.note.CourseNoteInput
import com.x500x.cursimple.core.data.note.DataStoreCourseNoteRepository
import com.x500x.cursimple.core.data.note.resolveCourseNotes
import com.x500x.cursimple.core.data.note.validateCourseNote
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*

private val queryField = mapOf("query" to field("string", "Case-insensitive search text."))
private val courseIdField = mapOf("courseId" to field("string", "Course ID from list_courses."))

internal val libraryMcpDefinitions = listOf(
    McpToolDefinition("list_events", "List timetable events and recurring series in the library, including plugin events.",
        termField + pageFields + queryField),
    McpToolDefinition("reorder_events", "Reorder the listed events in their existing library positions.",
        termField + mapOf("ids" to textArray("Event IDs in the desired order.")), listOf("ids"), write = true),
    McpToolDefinition("list_removed_courses", "List recycled manual courses and hidden synced courses in a timetable.",
        termField + pageFields),
    McpToolDefinition("restore_course", "Restore a recycled manual course or reveal a hidden synced course.",
        termField + itemId, listOf("id"), write = true),
    McpToolDefinition("list_course_notes", "List short notes from course details, including notes left without a matching course.",
        termField + pageFields + queryField + courseIdField),
    McpToolDefinition("set_course_note", "Set a short course note. Empty text removes it.",
        termField + courseIdField + mapOf("text" to field("string", "Up to 500 Unicode characters.")),
        listOf("courseId", "text"), write = true, destructive = true),
    McpToolDefinition("remove_orphan_course_note", "Remove an unmatched note identified by its anchor ID and timestamp.",
        termField + itemId + mapOf("updatedAt" to field("integer", "Timestamp from list_course_notes.")),
        listOf("id", "updatedAt"), write = true, destructive = true),
)

internal class ScheduleMcpLibrary(
    private val app: AppContainer,
    private val courses: DataStoreManualCourseRepository,
    private val events: DataStoreScheduleEventRepository,
    private val notes: DataStoreCourseNoteRepository,
) {
    suspend fun call(name: String, args: JsonObject): JsonObject {
        val termId = app.mcpTermId(args)
        return when (name) {
            "list_events" -> {
                val library = events.libraryFor(termId)
                val query = args.string("query", 120).orEmpty().trim()
                args.page("events", library.events.filter { event ->
                    listOf(event.title, event.location, event.note).any { it.contains(query, ignoreCase = true) }
                }, ::eventResult, "termId" to JsonPrimitive(termId), "hasCustomOrder" to JsonPrimitive(library.hasCustomOrder))
            }
            "reorder_events" -> {
                val ids = args.textList("ids")
                val stored = events.eventsFor(termId).mapTo(hashSetOf()) { it.id }
                if (ids.size < 2 || ids.distinct() != ids || !stored.containsAll(ids)) fail("Provide at least two distinct event IDs in this timetable.")
                events.reorderLibrary(termId, ids)
                buildJsonObject { put("termId", termId); put("reordered", true) }
            }
            "list_removed_courses" -> listRemoved(termId, args)
            "restore_course" -> restore(termId, args.required("id", 200))
            "list_course_notes" -> listNotes(termId, args)
            "set_course_note" -> setNote(termId, args)
            "remove_orphan_course_note" -> {
                val id = args.required("id", 200)
                val timestamp = (args["updatedAt"] as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.longOrNull
                    ?: fail("Use the updatedAt timestamp from list_course_notes.")
                val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
                if (!notes.removeOrphanFor(termId, snapshot.courses, id, timestamp)) fail("Unmatched note not found.")
                removed(termId, id)
            }
            else -> fail("Unknown library tool.")
        }
    }

    private suspend fun listRemoved(termId: String, args: JsonObject): JsonObject {
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val synced = snapshot.schedule.allCoursesWith(emptyList()).mapTo(hashSetOf(), CourseItem::id)
        val hidden = courses.coursesFor(termId).filter { it.hidden && !it.purged && it.id in synced }.map {
            JsonObject(courseResult(it) + ("state" to JsonPrimitive("hidden")))
        }
        val recycled = courses.deletedCoursesFlow.first().filter { it.termId == termId }.map {
            JsonObject(courseResult(it.course) + mapOf(
                "state" to JsonPrimitive("recycled"),
                "deletedAt" to JsonPrimitive(it.deletedAt),
            ))
        }
        return args.page("courses", recycled + hidden, { it }, "termId" to JsonPrimitive(termId))
    }

    private suspend fun restore(termId: String, id: String): JsonObject {
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val synced = snapshot.schedule.allCoursesWith(emptyList()).any { it.id == id }
        val restored = if (synced) courses.restoreHiddenCourseFor(termId, id) else courses.restoreCourseFor(termId, id)
        if (!restored) fail("Removed course not found.")
        app.refreshScheduleMcpOutputs()
        return buildJsonObject { put("termId", termId); put("id", id); put("restored", true) }
    }

    private suspend fun listNotes(termId: String, args: JsonObject): JsonObject {
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val query = args.string("query", 120).orEmpty().trim()
        val courseId = args.string("courseId", 200)
        val index = resolveCourseNotes(snapshot.courses, notes.notesFor(termId))
        val matches = index.byCourseId.entries.map { it.key to it.value } + index.orphans.map { null to it }
        val filtered = matches.filter { (id, note) ->
            (courseId == null || (id ?: note.anchor.courseId) == courseId) &&
                (note.text.contains(query, true) || note.anchor.title.contains(query, true))
        }.sortedByDescending { it.second.updatedAt }
        return args.page("notes", filtered, { (id, note) -> noteResult(id, note) }, "termId" to JsonPrimitive(termId))
    }

    private suspend fun setNote(termId: String, args: JsonObject): JsonObject {
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val course = snapshot.visibleCourse(args.required("courseId", 200)) ?: fail("Visible course not found.")
        val input = args.string("text", 2_000) ?: fail("Provide text. Use an empty string to remove the note.")
        val note = validateCourseNote(input) as? CourseNoteInput.Accepted ?: fail("Course notes are limited to 500 characters.")
        notes.setNoteFor(termId, snapshot.courses, course, note.text)
        return buildJsonObject { put("termId", termId); put("courseId", course.id); put("text", note.text) }
    }
}

private fun noteResult(courseId: String?, note: CourseNote) = buildJsonObject {
    put("courseId", courseId)
    put("id", note.anchor.courseId)
    put("courseTitle", note.anchor.title)
    put("text", note.text)
    put("updatedAt", note.updatedAt)
    put("orphan", courseId == null)
}

internal suspend fun AppContainer.mcpTermId(args: JsonObject): String {
    val id = args.string("termId", 160) ?: termProfileRepository.activeTermId()
    if (termProfileRepository.termsFlow.first().none { it.id == id }) fail("Timetable not found.")
    return id
}

internal suspend fun AppContainer.activeMcpTermId(args: JsonObject): String {
    val id = mcpTermId(args)
    if (id != termProfileRepository.activeTermId()) fail("This action requires the active timetable. Ask the user to switch first.")
    return id
}

internal fun TermSnapshot.visibleCourse(id: String): CourseItem? =
    courses.firstOrNull { it.id == id && !it.hidden && !it.reminderOnly }

internal fun textArray(description: String) = field("array", description, items = field("string", "Item ID."))

internal fun JsonObject.textList(key: String): List<String> {
    val list = get(key) as? JsonArray ?: fail("$key must be an array of strings.")
    if (list.size > 500) fail("$key contains too many items.")
    return list.map { item ->
        (item as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.takeIf { it.isNotBlank() && it.length <= 200 }
            ?: fail("$key must contain valid IDs.")
    }
}

internal fun <T> JsonObject.page(
    name: String,
    values: List<T>,
    encode: (T) -> JsonElement,
    vararg extra: Pair<String, JsonElement>,
): JsonObject {
    val offset = integer("offset", 0..100_000) ?: 0
    val limit = integer("limit", 1..100) ?: 50
    return buildJsonObject {
        extra.forEach { (key, value) -> put(key, value) }
        put("total", values.size)
        if (offset + limit < values.size) put("nextOffset", offset + limit)
        put(name, JsonArray(values.drop(offset).take(limit).map(encode)))
    }
}
