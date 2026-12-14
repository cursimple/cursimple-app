package com.x500x.cursimple.app.ai

import com.x500x.cursimple.R
import com.x500x.cursimple.app.mcp.McpToolFailure
import com.x500x.cursimple.app.mcp.courseEntriesField
import com.x500x.cursimple.app.mcp.field
import com.x500x.cursimple.app.mcp.importCourseFields
import com.x500x.cursimple.app.mcp.fail
import com.x500x.cursimple.app.mcp.scheduleMcpToolsByName
import com.x500x.cursimple.app.mcp.string
import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal typealias AiMcpToolExecutor = suspend (name: String, arguments: JsonObject) -> JsonObject

internal data class AiPendingToolCall(
    val callId: String,
    val name: String,
    val rawArguments: String,
)

internal const val MAX_AI_MCP_TOOL_ROUNDS = 6
internal const val MAX_AI_CALLS_PER_ROUND = 8
internal const val MAX_AI_TOOL_RESULT_CHARS = 24_000

internal val aiToolLabels = mapOf(
    "get_settings" to R.string.ai_tool_get_settings,
    "show_settings" to R.string.ai_tool_show_settings,
    "list_terms" to R.string.ai_tool_terms,
    "create_term" to R.string.term_create_title,
    "update_term" to R.string.ai_tool_update_term,
    "activate_term" to R.string.ai_tool_activate_term,
    "copy_term" to R.string.ai_tool_copy_term,
    "merge_terms" to R.string.term_merge_title,
    "get_schedule" to R.string.ai_tool_schedule,
    "list_courses" to R.string.ai_tool_courses,
    "list_removed_courses" to R.string.ai_tool_list_removed,
    "restore_course" to R.string.ai_tool_restore_course,
    "get_term_stats" to R.string.ai_tool_stats,
    "list_timing_profiles" to R.string.ai_tool_timing,
    "list_events" to R.string.ai_tool_events,
    "list_schedule_adjustments" to R.string.ai_tool_adjustments,
    "list_holidays" to R.string.ai_tool_holidays,
    "list_memos" to R.string.ai_tool_memos,
    "list_memo_notebooks" to R.string.ai_tool_notebooks,
    "get_memo" to R.string.ai_tool_memo,
    "list_course_notes" to R.string.ai_tool_notes,
    "list_course_reminders" to R.string.ai_tool_reminders,
    "list_attendance" to R.string.ai_tool_attendance,
    "add_course" to R.string.ai_chat_preview,
    "add_courses" to R.string.ai_chat_preview,
    "update_course" to R.string.ai_tool_update_course,
    "remove_course" to R.string.ai_tool_remove_course,
    "add_event" to R.string.ai_tool_add_event,
    "update_event" to R.string.ai_tool_update_event,
    "remove_event" to R.string.ai_tool_remove_event,
    "reorder_events" to R.string.ai_tool_reorder_events,
    "move_course_occurrence" to R.string.ai_tool_move,
    "cancel_course_occurrence" to R.string.ai_tool_cancel,
    "set_make_up_day" to R.string.ai_tool_make_up_day,
    "remove_schedule_adjustment" to R.string.ai_tool_remove_adjustment,
    "set_holiday" to R.string.settings_holiday_adjust_day_title,
    "set_attendance" to R.string.ai_tool_attendance_change,
    "add_memo" to R.string.ai_tool_add_memo,
    "update_memo" to R.string.ai_tool_update_memo,
    "set_memo_checklist_item" to R.string.ai_tool_checklist,
    "remove_memo" to R.string.ai_tool_remove_memo,
    "set_course_note" to R.string.ai_tool_set_note,
    "set_course_reminder" to R.string.ai_tool_set_reminder,
    "remove_course_reminder" to R.string.ai_tool_remove_reminder,
)

internal val aiImportTools = setOf("add_course", "add_courses")
internal val aiPrivateReads = setOf("list_memos", "list_memo_notebooks", "get_memo", "list_course_notes",
    "list_events", "list_removed_courses", "list_attendance", "get_term_stats")
internal val aiActiveOnlyTools = setOf("list_schedule_adjustments", "move_course_occurrence", "cancel_course_occurrence",
    "set_make_up_day", "remove_schedule_adjustment", "list_course_reminders", "set_course_reminder", "remove_course_reminder")

internal val aiInternalTools by lazy {
    val previewDescription = "Preview unsaved courses or exams with periods or exact startTime and endTime. Ask if missing. Only the user can save."
    aiToolLabels.keys.associateWith { name ->
        val tool = aiSettingsTools[name] ?: scheduleMcpToolsByName.getValue(name)
        when (name) {
            "add_course" -> tool.copy(description = previewDescription, required = emptyList())
            "add_courses" -> tool.copy(description = previewDescription,
                fields = tool.fields + ("courses" to courseEntriesField(listOf("title", "dayOfWeek"))))
            "add_memo", "update_memo" -> tool.copy(fields = tool.fields - "removeAttachments" +
                ("body" to com.x500x.cursimple.app.mcp.field("string", "Markdown text. Keep existing attachment links.")))
            in aiActiveOnlyTools -> tool.copy(fields = tool.fields + com.x500x.cursimple.app.mcp.termField)
            else -> tool
        }
    }
}

internal class AiImportBatch {
    private val courses = mutableListOf<JsonElement>()
    private var processed = 0
    private var destination: String? = null

    fun collect(name: String, args: JsonObject): JsonObject {
        val target = args.string("termId", 160)
        if (processed > 0 && destination != target) fail("Preview one timetable at a time.")
        val entries = if (name == "add_courses") {
            val rows = args["courses"] as? JsonArray ?: fail("Expected courses.")
            if (rows.size !in 1..100 || rows.any { it !is JsonObject || !importCourseFields.containsAll(it.keys) }) {
                fail("Provide 1 to 100 course entries with valid fields.")
            }
            rows
        } else listOf(args)
        if (entries.size + courses.size > 250) fail("Too many courses.")
        destination = target
        courses.addAll(entries)
        processed++
        return buildJsonObject { put("saved", false) }
    }

    fun complete(expected: Int) = processed == expected && courses.isNotEmpty()

    fun preview(prompt: String): AiScheduleTurn {
        val parsed = parseAiScheduleImportElement(JsonArray(courses), requireValidWeeks = true)
        val items = parsed.schedule?.dailySchedules.orEmpty().flatMap { it.courses }
        return AiScheduleTurn(prompt, "", items.map(::canonicalAiCourse).distinctBy(CourseItem::id), targetTermId = destination)
    }
}

internal fun aiToolResult(name: String, args: JsonObject, result: JsonObject): JsonObject = when (name) {
    "get_schedule" -> result.mapObjects("days") { day ->
        day.mapObjects("events") { event -> JsonObject(event - "note") }
    }
    "add_event", "update_event" -> {
        val item = result["item"] as? JsonObject
        if (item == null) result else JsonObject(result + ("item" to JsonObject(item - "note")))
    }
    "update_memo", "set_memo_checklist_item" -> buildJsonObject {
        put("updated", true)
        put("id", args.getValue("id"))
    }
    "add_memo" -> buildJsonObject {
        put("created", result.getValue("created"))
        (result["memo"] as? JsonObject)?.get("id")?.let { put("id", it) }
    }
    else -> result
}

private inline fun JsonObject.mapObjects(key: String, transform: (JsonObject) -> JsonObject): JsonObject {
    val items = this[key] as? JsonArray ?: return this
    return JsonObject(this + (key to JsonArray(items.filterIsInstance<JsonObject>().map(transform))))
}

internal fun AiMcpToolExecutor.withSettings(
    settings: AiSettings?,
    resources: android.content.res.Resources,
    offer: (AiSetting, Boolean) -> Unit,
): AiMcpToolExecutor = { name, args ->
    when (name) {
        in aiSettingsTools -> settings?.query(args, resources) { offer(it, name == "show_settings") }
            ?: fail("Settings are unavailable.")
        in aiImportTools -> fail("Course creation requires a preview.")
        else -> this(name, args)
    }
}

private val functions by lazy {
    val target = "termId" to field("string", "Use the requested timetable ID if known. Omit for the active timetable.")
    aiInternalTools.mapValues { (_, tool) ->
        val definition = if ("termId" in tool.fields) tool.copy(fields = tool.fields + target) else tool
        buildJsonObject {
            put("name", tool.name)
            put("description", tool.description)
            put("parameters", simplifyToolSchema(definition.inputSchema()))
        }
    }
}

internal fun buildAiToolsSchema(responses: Boolean, names: Set<String>): JsonArray = buildJsonArray {
    names.forEach { name ->
        val function = functions.getValue(name)
        add(if (responses) {
            JsonObject(function + mapOf("type" to JsonPrimitive("function"), "strict" to JsonPrimitive(false)))
        } else buildJsonObject {
            put("type", "function")
            put("function", function)
        })
    }
}

/** Simplify nullable JSON-Schema type arrays (e.g. ["string","null"] -> "string") for broad model/relay compatibility. */
private fun simplifyToolSchema(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.mapValues { (key, value) ->
        if (key == "type" && value is JsonArray) {
            value.firstOrNull { (it as? JsonPrimitive)?.contentOrNull != "null" } ?: JsonPrimitive("string")
        } else {
            simplifyToolSchema(value)
        }
    })
    is JsonArray -> JsonArray(element.map(::simplifyToolSchema))
    else -> element
}

internal fun extractAiToolCalls(root: JsonObject, responses: Boolean): List<AiPendingToolCall> =
    if (responses) extractResponsesToolCalls(root) else extractChatToolCalls(root)

private fun extractResponsesToolCalls(root: JsonObject): List<AiPendingToolCall> {
    val output = root["output"] as? JsonArray ?: return emptyList()
    return output.mapNotNull { item ->
        val obj = item as? JsonObject ?: return@mapNotNull null
        if ((obj["type"] as? JsonPrimitive)?.contentOrNull != "function_call") return@mapNotNull null
        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val callId = (obj["call_id"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            ?: (obj["id"] as? JsonPrimitive)?.contentOrNull
            ?: return@mapNotNull null
        val args = obj["arguments"].rawToolArguments()
        AiPendingToolCall(callId = callId, name = name, rawArguments = args)
    }
}

private fun extractChatToolCalls(root: JsonObject): List<AiPendingToolCall> {
    val choices = root["choices"] as? JsonArray ?: return emptyList()
    val first = choices.firstOrNull() as? JsonObject ?: return emptyList()
    val message = first["message"] as? JsonObject ?: return emptyList()
    val toolCalls = message["tool_calls"] as? JsonArray ?: return emptyList()
    return toolCalls.mapNotNull { item ->
        val obj = item as? JsonObject ?: return@mapNotNull null
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val fn = obj["function"] as? JsonObject ?: return@mapNotNull null
        val name = (fn["name"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) ?: return@mapNotNull null
        val args = fn["arguments"].rawToolArguments()
        AiPendingToolCall(callId = id, name = name, rawArguments = args)
    }
}

private fun JsonElement?.rawToolArguments() = when (this) {
    null -> "{}"
    is JsonPrimitive -> contentOrNull ?: "null"
    else -> toString()
}

internal suspend fun executeAiMcpToolCall(
    call: AiPendingToolCall,
    executor: AiMcpToolExecutor,
    json: Json,
): String {
    fun error(message: String) = buildJsonObject { put("error", message) }.toString()
    val tool = aiInternalTools[call.name] ?: return error("Unknown tool.")
    val parsedArgs = runCatching { json.parseToJsonElement(call.rawArguments.ifBlank { "{}" }) as? JsonObject }
        .getOrNull() ?: return error("Expected a JSON object.")
    return try {
        tool.validateArguments(parsedArgs)
        val result = executor(call.name, parsedArgs).toString()
        if (result.length <= MAX_AI_TOOL_RESULT_CHARS) result else error("Result too large. Request fewer days or a smaller page.")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: McpToolFailure) {
        error(failure.message ?: "Tool call failed.")
    } catch (_: Exception) {
        error("CurSimple could not complete the tool call.")
    }
}

internal fun appendAiToolRoundToRequest(
    requestBody: JsonObject,
    outputs: List<Pair<AiPendingToolCall, String>>,
    responses: Boolean,
    reasoning: String,
): JsonObject {
    val key = if (responses) "input" else "messages"
    val calls = JsonArray(outputs.map { (call, _) ->
        buildJsonObject {
            if (responses) {
                put("type", "function_call")
                put("call_id", call.callId)
                put("name", call.name)
                put("arguments", call.rawArguments)
            } else {
                put("type", "function")
                put("id", call.callId)
                putJsonObject("function") {
                    put("name", call.name)
                    put("arguments", call.rawArguments)
                }
            }
        }
    })
    val messages = buildJsonArray {
        (requestBody.getValue(key) as JsonArray).forEach(::add)
        if (responses) calls.forEach(::add) else {
            add(buildJsonObject {
                put("role", "assistant")
                put("tool_calls", calls)
                if (reasoning.isNotBlank()) put("reasoning_content", reasoning)
            })
        }
        outputs.forEach { (call, output) ->
            add(buildJsonObject {
                put(if (responses) "type" else "role", if (responses) "function_call_output" else "tool")
                put(if (responses) "call_id" else "tool_call_id", call.callId)
                put(if (responses) "output" else "content", output)
            })
        }
    }
    return JsonObject(requestBody + (key to messages))
}
