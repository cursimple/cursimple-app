package com.x500x.cursimple.app.mcp

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

internal const val MCP_VERSION = "2025-11-25"
internal val MCP_VERSIONS = setOf(MCP_VERSION, "2025-06-18", "2025-03-26")

internal class ScheduleMcpProtocol(
    private val version: String,
    private val call: suspend (String, JsonObject, () -> Boolean) -> JsonObject,
) {
    suspend fun handle(body: String, writable: () -> Boolean): JsonObject? {
        val request = try {
            Json.parseToJsonElement(body) as? JsonObject
        } catch (_: IllegalArgumentException) {
            return error(JsonNull, -32700, "Parse error")
        }
        val id = request?.get("id") ?: JsonNull
        val method = (request?.get("method") as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
        if (request?.get("jsonrpc") != JsonPrimitive("2.0") || method == null ||
            (id !is JsonPrimitive) || (id != JsonNull && !id.isString && id.longOrNull == null)
        ) return error(JsonNull, -32600, "Invalid Request")
        if ("id" !in request) return null
        val params = request["params"]?.let { it as? JsonObject ?: return error(id, -32602, "Invalid params") }
            ?: JsonObject(emptyMap())
        val result = when (method) {
            "initialize" -> buildJsonObject {
                val requested = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
                put("protocolVersion", requested?.takeIf { it in MCP_VERSIONS } ?: MCP_VERSION)
                putJsonObject("serverInfo") { put("name", "cursimple-schedule"); put("version", version) }
                putJsonObject("capabilities") { putJsonObject("tools") { put("listChanged", false) } }
                put("instructions", "Read timetable data first. Use returned term and item IDs for edits. Ask before removing a course or event.")
            }
            "ping" -> JsonObject(emptyMap())
            "tools/list" -> buildJsonObject {
                val showWrites = writable()
                put("tools", JsonArray(scheduleMcpToolDefinitions.filter { showWrites || !it.write }.map(McpToolDefinition::json)))
            }
            "tools/call" -> {
                val name = (params["name"] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
                    ?: return error(id, -32602, "A tool name is required")
                val args = params["arguments"]?.let { it as? JsonObject ?: return error(id, -32602, "Invalid arguments") }
                    ?: JsonObject(emptyMap())
                val tool = scheduleMcpToolsByName[name]
                    ?: return error(id, -32602, "Unknown tool")
                try {
                    if (tool.write && !writable()) fail("Write access is disabled in CurSimple.")
                    tool.validateArguments(args)
                    val output = call(name, args, writable)
                    buildJsonObject {
                        put("structuredContent", output)
                        put("content", textContent(output.toString()))
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: McpToolFailure) {
                    toolError(failure.message.orEmpty())
                } catch (_: Exception) {
                    toolError("CurSimple could not complete the operation.")
                }
            }
            else -> return error(id, -32601, "Method not found")
        }
        return buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", result) }
    }

    private fun error(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") { put("code", code); put("message", message) }
    }

    private fun toolError(message: String) = buildJsonObject {
        put("isError", true)
        put("content", textContent(message))
    }

    private fun textContent(value: String) = buildJsonArray {
        add(buildJsonObject { put("type", "text"); put("text", value) })
    }
}

internal data class McpToolDefinition(
    val name: String,
    val description: String,
    val fields: Map<String, JsonObject> = emptyMap(),
    val required: List<String> = emptyList(),
    val write: Boolean = false,
    val destructive: Boolean = false,
) {
    fun validateArguments(args: JsonObject) {
        if (args.keys.any { it !in fields }) fail("Unknown argument.")
        if (required.any { key ->
                key !in args || (args[key] == JsonNull && (fields[key]?.get("type") as? JsonArray)?.contains(JsonPrimitive("null")) != true)
            }) fail("Missing required arguments.")
    }

    fun inputSchema() = buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(fields))
        if (required.isNotEmpty()) put("required", JsonArray(required.map(::JsonPrimitive)))
        put("additionalProperties", false)
    }

    fun json() = buildJsonObject {
        put("name", name)
        put("description", description)
        put("inputSchema", inputSchema())
        putJsonObject("annotations") {
            put("readOnlyHint", !write)
            put("destructiveHint", destructive)
            put("openWorldHint", false)
        }
    }
}

internal fun field(
    type: String,
    description: String,
    nullable: Boolean = false,
    items: JsonObject = buildJsonObject { put("type", "integer") },
) = buildJsonObject {
    put("type", if (nullable) JsonArray(listOf(JsonPrimitive(type), JsonPrimitive("null"))) else JsonPrimitive(type))
    put("description", description)
    if (type == "array") put("items", items)
}

internal val termField = mapOf("termId" to field("string", "Timetable ID from list_terms. Defaults to the active timetable."))
internal val itemId = mapOf("id" to field("string", "Item ID returned by a read or create tool."))
internal val requestId = mapOf("requestId" to field("string", "Optional stable request ID for retrying a create without duplicates."))
internal val pageFields = mapOf("offset" to field("integer", "Pagination start."), "limit" to field("integer", "Maximum page size, 1 through 100."))
private val titleAndLocation = mapOf(
    "title" to field("string", "Name of the course or event."),
    "location" to field("string", "Room or location."),
)
private val courseFields = termField + titleAndLocation + mapOf(
    "teacher" to field("string", "Teacher's name."),
    "dayOfWeek" to field("integer", "Monday = 1, Sunday = 7."),
    "startNode" to field("integer", "First period, 1 through 32."),
    "endNode" to field("integer", "Last period, inclusive."),
    "weeks" to field("array", "Teaching weeks, 1 through 60. An empty list means every week."),
    "category" to field("string", "course or exam."),
    "startTime" to field("string", "Custom start time HH:mm. Use null with endTime to restore period-based timing.", nullable = true),
    "endTime" to field("string", "Custom end time HH:mm.", nullable = true),
    "weekTitles" to weeklyTextField("Course names for specific weeks."),
    "weekTeachers" to weeklyTextField("Teachers for specific weeks."),
    "weekLocations" to weeklyTextField("Rooms for specific weeks."),
)

private fun weeklyTextField(description: String) = buildJsonObject {
    put("type", "object")
    put("description", "$description Use teaching week numbers 1 through 60 as keys. Empty values clear an override.")
    put("additionalProperties", field("string", "Override value."))
}
internal val importCourseFields = courseFields.keys - "termId"
private val requiredCourseFields = listOf("title", "dayOfWeek", "startNode", "endNode")
internal fun courseEntriesField(required: List<String>) = field("array", "Course entries.", items = buildJsonObject {
    put("type", "object")
    put("properties", JsonObject(courseFields - "termId"))
    put("required", JsonArray(required.map(::JsonPrimitive)))
    put("additionalProperties", false)
})

private val eventFields = termField + titleAndLocation + mapOf(
    "date" to field("string", "Start date YYYY-MM-DD in the app's time zone."),
    "startTime" to field("string", "Start time HH:mm."),
    "endTime" to field("string", "End time HH:mm."),
    "note" to field("string", "Event notes."),
    "repeatWeekly" to field("boolean", "Repeat every week from date."),
    "repeatUntil" to field("string", "Last date for weekly recurrence, inclusive. Use null for no end.", nullable = true),
    "weekDates" to textArray("Exact dates YYYY-MM-DD. A nonempty list replaces weekly recurrence."),
    "reminderMinutes" to field("integer", "Minutes before the event, 0 disables, null follows the app preference.", nullable = true),
)

internal val scheduleMcpToolDefinitions by lazy { listOf(
    McpToolDefinition("list_terms", "List timetable terms and find the currently active term."),
    McpToolDefinition("get_schedule", "Get courses, exams and events for today or up to 14 calendar days. Includes holiday and timetable adjustments.",
        termField + mapOf("date" to field("string", "First date YYYY-MM-DD, defaults to today."),
            "days" to field("integer", "Number of days, 1 through 14."))),
    McpToolDefinition("list_courses", "Search course titles, teachers or rooms in a term. Returns IDs and the course source.",
        termField + pageFields + mapOf("query" to field("string", "Substring to search for."), "dayOfWeek" to field("integer", "Monday = 1, Sunday = 7."))),
    McpToolDefinition("add_course", "Add a manual course or exam.", courseFields + requestId,
        requiredCourseFields, write = true),
    McpToolDefinition("add_courses", "Import up to 100 manual courses or exams into a timetable in one operation.",
        termField + requestId + mapOf("courses" to courseEntriesField(requiredCourseFields)), listOf("courses"), write = true),
    McpToolDefinition("update_course", "Update a course or exam. Synced courses are edited as local overrides.", courseFields + itemId,
        listOf("id"), write = true, destructive = true),
    McpToolDefinition("remove_course", "Recycle a manual course or exam, or hide a synced one locally.", termField + itemId,
        listOf("id"), write = true, destructive = true),
    McpToolDefinition("add_event", "Add a dated timetable event.", eventFields + requestId,
        listOf("title", "date", "startTime", "endTime"), write = true),
    McpToolDefinition("update_event", "Update supplied fields on a user-created event.", eventFields + itemId,
        listOf("id"), write = true, destructive = true),
    McpToolDefinition("remove_event", "Remove a user-created event and any recurrence.", termField + itemId,
        listOf("id"), write = true, destructive = true),
) + libraryMcpDefinitions + memoMcpDefinitions + planningMcpDefinitions + reminderMcpDefinitions }

internal val scheduleMcpToolsByName by lazy { scheduleMcpToolDefinitions.associateBy(McpToolDefinition::name) }
