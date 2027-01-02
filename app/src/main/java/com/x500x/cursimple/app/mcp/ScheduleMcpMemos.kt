package com.x500x.cursimple.app.mcp

import android.content.Context
import android.util.Base64
import com.x500x.cursimple.app.AppContainer
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.data.memo.MemoDocumentStore
import com.x500x.cursimple.core.data.memo.MemoImageStore
import com.x500x.cursimple.core.data.memo.memoTodoRevision
import com.x500x.cursimple.core.kernel.model.MemoDocumentRef
import com.x500x.cursimple.core.kernel.model.MemoImageRef
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.MemoPriority
import com.x500x.cursimple.core.kernel.model.MemoReminder
import com.x500x.cursimple.core.kernel.model.MemoReminderRepeat
import com.x500x.cursimple.core.kernel.model.memoComparator
import com.x500x.cursimple.core.kernel.model.memoCourseKey
import com.x500x.cursimple.core.kernel.model.parseChecklistLine
import com.x500x.cursimple.core.kernel.model.toggleChecklistLine
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import java.time.LocalDateTime
import java.io.RandomAccessFile

private val memoFields = mapOf(
    "title" to field("string", "Note title."),
    "body" to field("string", "Markdown text, including checklist items. Retain existing attachment links unless removeAttachments is true."),
    "removeAttachments" to field("boolean", "Allow the new body to omit existing attachments."),
    "courseTitle" to field("string", "Course notebook title. Null moves the note to General.", nullable = true),
    "priority" to field("string", "none, low, medium or high."),
    "pinned" to field("boolean", "Pin the note in the list."),
    "completed" to field("boolean", "Set the note completion state."),
    "dueAt" to field("string", "Local date and time YYYY-MM-DDTHH:mm. Null clears the deadline.", nullable = true),
    "reminders" to field("array", "Replace the reminders. An empty array clears them.", items = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            put("startsAt", field("string", "Local date and time YYYY-MM-DDTHH:mm."))
            put("repeat", field("string", "once, daily, weekly or monthly."))
        }
        putJsonArray("required") { add("startsAt") }
        put("additionalProperties", false)
    }),
)

internal val memoMcpDefinitions = listOf(
    McpToolDefinition("list_memo_notebooks", "List General and course notebooks with note counts.", pageFields),
    McpToolDefinition("list_memos", "Search memos and to-do notes. List notebook, completion, priority and deadlines.",
        pageFields + mapOf(
            "query" to field("string", "Search title, Markdown text or notebook."),
            "courseTitle" to field("string", "Filter by course notebook. Empty string selects General."),
            "completed" to field("boolean", "Filter by completion."),
        )),
    McpToolDefinition("get_memo", "Read the full Markdown, checklist line indexes, attachment metadata and reminder rules.", itemId, listOf("id")),
    McpToolDefinition("get_memo_attachment", "Read a linked memo attachment in Base64 chunks.", itemId + mapOf(
        "attachmentId" to field("string", "Attachment ID from get_memo."),
        "type" to field("string", "Attachment type from get_memo: image or file."),
        "offset" to field("integer", "Byte offset, starting at 0."),
        "length" to field("integer", "Bytes to read, up to 32768."),
    ), listOf("id", "attachmentId", "type")),
    McpToolDefinition("add_memo", "Create a general or course memo with Markdown and optional reminders.",
        memoFields + requestId, write = true),
    McpToolDefinition("update_memo", "Change selected memo fields, move notebooks, or set completion or reminders.",
        memoFields + itemId, listOf("id"), write = true, destructive = true),
    McpToolDefinition("set_memo_checklist_item", "Check or uncheck a Markdown checklist item. Read get_memo first.",
        itemId + mapOf(
            "lineIndex" to field("integer", "Zero-based Markdown line index."),
            "revision" to field("string", "checklistRevision from get_memo."),
            "checked" to field("boolean", "Desired state."),
        ), listOf("id", "lineIndex", "revision", "checked"), write = true),
    McpToolDefinition("remove_memo", "Delete a memo and its reminders.", itemId, listOf("id"), write = true, destructive = true),
)

internal class ScheduleMcpMemos(
    private val app: AppContainer,
    context: Context,
    private val memos: DataStoreMemoRepository,
) {
    private val images by lazy { MemoImageStore(context) }
    private val documents by lazy { MemoDocumentStore(context) }

    suspend fun call(name: String, args: JsonObject): JsonObject {
        if (name == "list_memos") return list(args)
        if (name == "list_memo_notebooks") return notebooks(args)
        if (name == "add_memo") {
            val id = newId("", name, args)
            val now = System.currentTimeMillis()
            val draft = args.applyTo(MemoNote(
                id = id,
                createdAt = now,
                updatedAt = now,
                termId = app.termProfileRepository.activeTermId(),
            ))
            val created = memos.importNotes(listOf(draft)) == 1
            val note = if (created) draft else find(id)
            return buildJsonObject { put("created", created); put("memo", memoResult(note, full = true)) }
        }
        val id = args.required("id", 200)
        return when (name) {
            "get_memo" -> memoResult(find(id), full = true)
            "get_memo_attachment" -> readAttachment(find(id), args)
            "update_memo" -> memoResult(memos.editNote(id, args::applyTo) ?: fail("Memo not found."), full = true)
            "set_memo_checklist_item" -> {
                val lineIndex = args.integer("lineIndex", 0..100_000) ?: fail("lineIndex is required.")
                val revision = args.required("revision", 64)
                val checked = args.boolean("checked") ?: fail("checked is required.")
                val saved = memos.editNote(id) { note ->
                    if (memoTodoRevision(note.body) != revision) fail("The memo changed. Read get_memo again.")
                    val line = note.body.lineSequence().elementAtOrNull(lineIndex)?.let(::parseChecklistLine)
                        ?: fail("Checklist item not found.")
                    if (line.first == checked) note else note.copy(
                        body = toggleChecklistLine(note.body, lineIndex),
                        updatedAt = System.currentTimeMillis(),
                    )
                } ?: fail("Memo not found.")
                memoResult(saved, full = true)
            }
            "remove_memo" -> {
                memos.editNote(id) { null } ?: fail("Memo not found.")
                buildJsonObject { put("id", id); put("removed", true) }
            }
            else -> fail("Unknown memo tool.")
        }
    }

    private suspend fun find(id: String): MemoNote =
        memos.notesFlow.first().firstOrNull { it.id == id } ?: fail("Memo not found.")

    private suspend fun list(args: JsonObject): JsonObject {
        val query = args.string("query", 120).orEmpty().trim()
        val notebook = args.string("courseTitle", 160)?.let(::memoCourseKey)
        val completion = args.boolean("completed")
        val zone = resolveAppTimeZone(app.userPreferencesRepository.preferencesFlow.first().appTimeZoneId)
        val notes = memos.notesFlow.first().filter { note ->
            (completion == null || note.completed == completion) &&
                (notebook == null || note.courseKey.orEmpty() == notebook) &&
                (note.title.contains(query, true) || note.body.contains(query, true) || note.courseTitle.contains(query, true))
        }.sortedWith(memoComparator(LocalDateTime.now(zone)))
        return args.page("memos", notes, { memoResult(it, full = false) })
    }

    private suspend fun notebooks(args: JsonObject): JsonObject {
        val notes = memos.notesFlow.first()
        val active = app.readTermSnapshot(app.termProfileRepository.activeTermId())
        val grouped = notes.groupBy { it.courseKey }
        val names = linkedMapOf<String?, String>(null to "")
        active?.courses.orEmpty().filter { !it.hidden && !it.reminderOnly }.forEach { course ->
            if (course.title.isNotBlank()) names.putIfAbsent(memoCourseKey(course.title), course.title)
        }
        notes.forEach { note -> names.putIfAbsent(note.courseKey, note.courseTitle) }
        return args.page("notebooks", names.entries.toList(), { (key, title) ->
            buildJsonObject {
                put("courseKey", key)
                put("courseTitle", title)
                put("noteCount", grouped[key].orEmpty().size)
            }
        })
    }

    private fun readAttachment(note: MemoNote, args: JsonObject): JsonObject {
        val id = args.required("attachmentId", 64)
        val type = args.required("type", 8)
        val file = when (type) {
            "image" -> images.file(id).takeIf { id in MemoImageRef.ids(note.body) }
            "file" -> documents.file(id).takeIf { id in MemoDocumentRef.ids(note.body) }
            else -> fail("type must be image or file.")
        } ?: fail("Attachment not found in this memo.")
        val offset = args.integer("offset", 0..Int.MAX_VALUE)?.toLong() ?: 0L
        val length = args.integer("length", 1..32_768) ?: 32_768
        return RandomAccessFile(file, "r").use { input ->
            val size = input.length()
            if (offset > size) fail("Offset exceeds attachment size.")
            val bytes = ByteArray(minOf(length.toLong(), size - offset).toInt())
            input.seek(offset)
            input.readFully(bytes)
            buildJsonObject {
                put("attachmentId", id)
                put("offset", offset)
                put("size", size)
                put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
                if (offset + bytes.size < size) put("nextOffset", offset + bytes.size)
            }
        }
    }
}

private fun JsonObject.applyTo(note: MemoNote): MemoNote {
    val body = string("body", 32_000)?.replace("\r\n", "\n")?.replace('\r', '\n') ?: note.body
    val allowRemoval = boolean("removeAttachments") == true
    if (body != note.body) {
        val oldImages = MemoImageRef.ids(note.body)
        val oldDocs = MemoDocumentRef.ids(note.body)
        val images = MemoImageRef.ids(body)
        val docs = MemoDocumentRef.ids(body)
        if (!oldImages.containsAll(images) || !oldDocs.containsAll(docs)) fail("New attachments are added in the CurSimple editor.")
        if (!allowRemoval && (oldImages != images || oldDocs != docs)) fail("Preserve the attachment links or set removeAttachments to true.")
    }
    val title = string("title", 160)?.trim() ?: note.title
    val notebook = if (containsKey("courseTitle")) nullableText("courseTitle", 160)?.trim().orEmpty() else note.courseTitle
    val priority = string("priority", 12)?.let { value ->
        MemoPriority.entries.firstOrNull { it.name.equals(value, true) } ?: fail("Unknown memo priority.")
    } ?: note.priority
    val reminders = get("reminders")?.let { value ->
        val list = value as? JsonArray ?: fail("reminders must be an array.")
        if (list.size > 64) fail("Too many reminders.")
        list.map { element ->
            val entry = element as? JsonObject ?: fail("Each reminder must be an object.")
            if (entry.keys.any { it !in setOf("startsAt", "repeat") }) fail("Unknown reminder field.")
            val start = localDateTime(entry.required("startsAt", 25))
            val repeat = entry.string("repeat", 10)?.let { value ->
                MemoReminderRepeat.entries.firstOrNull { it.name.equals(value, true) } ?: fail("Unknown reminder repetition.")
            } ?: MemoReminderRepeat.Once
            MemoReminder(start, repeat)
        }.distinct()
    } ?: note.reminders
    val updated = note.copy(
        title = title,
        body = body,
        courseTitle = notebook,
        courseKey = if ("courseTitle" in this) memoCourseKey(notebook).ifBlank { null } else note.courseKey,
        priority = priority,
        pinned = boolean("pinned") ?: note.pinned,
        completed = boolean("completed") ?: note.completed,
        dueAt = if ("dueAt" in this) nullableText("dueAt", 25)?.let(::localDateTime) else note.dueAt,
        reminders = reminders,
    )
    if (updated.isBlank) fail("Provide a memo title or body.")
    return if (updated == note) note else updated.copy(updatedAt = System.currentTimeMillis())
}

private fun memoResult(note: MemoNote, full: Boolean) = buildJsonObject {
    put("id", note.id)
    put("title", note.title)
    put("courseTitle", note.courseTitle)
    put("courseKey", note.courseKey)
    put("priority", note.priority.name.lowercase())
    put("pinned", note.pinned)
    put("completed", note.completed)
    put("dueAt", note.dueAt)
    put("createdAt", note.createdAt)
    put("updatedAt", note.updatedAt)
    val progress = note.checklist
    put("checklistDone", progress.done)
    put("checklistTotal", progress.total)
    put("reminderCount", note.reminders.size)
    if (full) {
        put("body", note.body)
        put("checklistRevision", memoTodoRevision(note.body))
        putJsonArray("checklist") {
            note.body.lineSequence().forEachIndexed { index, line ->
                parseChecklistLine(line)?.let { (checked, text) ->
                    add(buildJsonObject { put("lineIndex", index); put("checked", checked); put("text", text) })
                }
            }
        }
        putJsonArray("attachments") {
            note.body.lineSequence().forEachIndexed { index, line ->
                MemoImageRef.parse(line)?.let { ref ->
                    add(buildJsonObject { put("lineIndex", index); put("type", "image"); put("id", ref.id); put("name", ref.alt) })
                }
                MemoDocumentRef.parse(line)?.let { ref ->
                    add(buildJsonObject {
                        put("lineIndex", index)
                        put("type", "file")
                        put("id", ref.id)
                        put("name", ref.name)
                        put("mimeType", ref.mimeType)
                    })
                }
            }
        }
        put("reminders", Json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(MemoReminder.serializer()), note.reminders))
    }
}

internal fun JsonObject.nullableText(key: String, maxLength: Int): String? =
    if (get(key) == JsonNull) null else string(key, maxLength)

private fun localDateTime(value: String): String =
    runCatching { LocalDateTime.parse(value) }.getOrNull()
        ?.takeIf { it.year in 1900..9998 }?.withNano(0)?.toString()
        ?: fail("Use local time YYYY-MM-DDTHH:mm.")
