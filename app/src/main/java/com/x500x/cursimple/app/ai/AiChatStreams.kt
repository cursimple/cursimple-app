package com.x500x.cursimple.app.ai

import com.x500x.cursimple.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okio.BufferedSource

internal data class AiChatStreamUpdate(
    val reply: String = "",
    val reasoning: String = "",
    val mcpCalls: List<String> = emptyList(),
    val toolRunning: Boolean = false,
)

internal fun combineAiReasoning(previous: String, current: String): String = when {
    previous.isEmpty() -> current
    current.isEmpty() -> previous
    else -> "$previous\n\n$current".take(AI_CHAT_REPLY_LIMIT)
}

private class StreamToolCall {
    var id = ""
    var name = ""
    val arguments = StringBuilder()

    fun finish(): AiPendingToolCall {
        aiImportRequire(id.isNotBlank() && name.isNotBlank(), R.string.ai_chat_failed)
        return AiPendingToolCall(id, name, arguments.toString())
    }
}

internal fun readAiEventStream(
    source: BufferedSource,
    json: Json,
    limit: Long,
    apiKey: String = "",
    requestId: String? = null,
    publish: (AiChatStreamUpdate) -> Unit,
): AiTextResponse {
    val text = StringBuilder()
    val eventData = StringBuilder()
    var consumed = 0L
    var finished = false
    var hasFinishedChoice = false
    var usage: AiTokenUsage? = null
    var visibleText = ""
    var visibleReasoning = ""
    val reasoning = mutableMapOf<Pair<Int, Int>, StringBuilder>()
    val calls = sortedMapOf<Int, StreamToolCall>()
    fun tool(index: Int): StreamToolCall {
        aiImportRequire(index >= 0 && (index in calls || calls.size < MAX_AI_CALLS_PER_ROUND), R.string.ai_chat_failed)
        return calls.getOrPut(index, ::StreamToolCall)
    }
    var completedCalls = emptyList<AiPendingToolCall>()
    var visibleTextComplete = false
    var eventType: String? = null
    var lastPublished = AiChatStreamUpdate()
    fun handleEvent(data: String) {
        if (data == "[DONE]") {
            finished = true
            return
        }
        val event = json.parseToJsonElement(data) as? JsonObject ?: return
        val type = event.text("type") ?: eventType
        val choice = (event["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        val delta = choice?.get("delta") as? JsonObject
        val response = event["response"] as? JsonObject
        val previousLength = text.length
        usage = usage.updatedWith(response?.aiTokenUsage() ?: event.aiTokenUsage())
        if (event.reportsAiUpstreamFailure() || response?.reportsAiUpstreamFailure() == true ||
            type in setOf("response.failed", "response.incomplete", "error")
        ) {
            throw aiUpstreamError(event, status = null, apiKey, requestId)
        }
        when (type) {
            "response.output_text.delta" -> text.append(event.text("delta").orEmpty())
            "response.reasoning_summary_text.delta", "response.reasoning_summary_text.done" -> {
                val key = event.index("output_index") to event.index("summary_index")
                val part = reasoning[key] ?: if (reasoning.size < 32) {
                    StringBuilder().also { reasoning[key] = it }
                } else return
                if (type.endsWith(".done")) {
                    event.text("text")?.takeIf(String::isNotBlank)?.let { part.clear().append(it.take(AI_CHAT_REPLY_LIMIT)) }
                } else {
                    part.append(event.text("delta").orEmpty().take(AI_CHAT_REPLY_LIMIT - part.length))
                }
                visibleReasoning = reasoning.values.joinToString("\n\n").take(AI_CHAT_REPLY_LIMIT)
            }
            "response.output_item.added", "response.output_item.done" -> {
                val item = event["item"] as? JsonObject ?: return
                if (item.text("type") != "function_call") return
                val call = tool(event.index("output_index"))
                call.id = item.text("call_id") ?: call.id
                call.name = item.text("name") ?: call.name
                item.text("arguments")?.takeIf(String::isNotEmpty)?.let { call.arguments.clear().append(it) }
            }
            "response.function_call_arguments.delta", "response.function_call_arguments.done" -> {
                val call = tool(event.index("output_index"))
                if (type.endsWith(".done")) {
                    event.text("arguments")?.let { call.arguments.clear().append(it) }
                } else call.arguments.append(event.text("delta").orEmpty())
            }
            "response.completed" -> {
                finished = true
                if (response != null) {
                    completedCalls = extractAiToolCalls(response, responses = true)
                    if (text.isEmpty() && calls.isEmpty() && completedCalls.isEmpty()) text.append(extractAiTextContent(response))
                }
                response?.aiReasoningText()?.takeIf(String::isNotBlank)?.let { visibleReasoning = it }
            }
            else -> {
                text.append(delta?.text("content").orEmpty())
                (delta?.get("tool_calls") as? JsonArray)?.forEach { element ->
                    val fragment = element as? JsonObject ?: return@forEach
                    val call = tool(fragment.index("index"))
                    fragment.text("id")?.takeIf(String::isNotBlank)?.let { call.id = it }
                    val function = fragment["function"] as? JsonObject ?: return@forEach
                    function.text("name")?.takeIf(String::isNotBlank)?.let { call.name = it }
                    call.arguments.append(function.text("arguments").orEmpty())
                }
                delta?.reasoningContent()?.let { piece ->
                    visibleReasoning += piece.take(AI_CHAT_REPLY_LIMIT - visibleReasoning.length)
                }
                val finish = choice?.text("finish_reason")
                if (finish == "length" || finish == "content_filter") {
                    throw aiUpstreamError(JsonObject(mapOf("code" to JsonPrimitive(finish))), status = null, apiKey, requestId)
                }
                if (finish == "stop" || finish == "tool_calls") hasFinishedChoice = true
            }
        }
        if (!visibleTextComplete && text.length != previousLength) {
            val preview = extractStreamPreview(text)
            visibleTextComplete = preview.complete
            val visible = preview.text
            if (visible.isNotBlank()) visibleText = visible
        }
        val update = AiChatStreamUpdate(visibleText, visibleReasoning)
        if (update != lastPublished) {
            lastPublished = update
            publish(update)
        }
    }
    while (!finished && !source.exhausted()) {
        aiImportRequire(consumed < limit, R.string.ai_error_response_too_large)
        val nextLine = source.indexOf('\n'.code.toByte(), 0, limit - consumed)
        aiImportRequire(nextLine >= 0, R.string.ai_error_response_too_large)
        val line = source.readUtf8LineStrict(nextLine)
        consumed += nextLine + 1
        when {
            line.isEmpty() -> {
                if (eventData.isNotEmpty()) handleEvent(eventData.toString())
                eventData.clear()
                eventType = null
            }
            line.startsWith("event:") -> eventType = line.removePrefix("event:").trim()
            line.startsWith("data:") -> {
                if (eventData.isNotEmpty()) eventData.append('\n')
                eventData.append(line.removePrefix("data:").removePrefix(" "))
            }
        }
    }
    if (!finished && eventData.isNotEmpty()) handleEvent(eventData.toString())
    aiImportRequire(finished || hasFinishedChoice, R.string.ai_chat_failed)
    return AiTextResponse(text.toString(), usage, visibleReasoning.trim(), completedCalls.ifEmpty { calls.values.map { it.finish() } })
}

private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull

private fun JsonObject.index(name: String): Int = (get(name) as? JsonPrimitive)?.intOrNull ?: 0

private fun JsonObject.reasoningContent(): String? = text("reasoning_content") ?: text("reasoning")

internal fun JsonObject.aiReasoningText(): String {
    val output = get("output") as? JsonArray
    val summary = output.orEmpty().asSequence()
        .filterIsInstance<JsonObject>()
        .filter { it.text("type") == "reasoning" }
        .flatMap { (it["summary"] as? JsonArray).orEmpty().asSequence() }
        .filterIsInstance<JsonObject>()
        .filter { it.text("type") == "summary_text" }
        .mapNotNull { it.text("text")?.take(AI_CHAT_REPLY_LIMIT) }
        .joinToString("\n\n")
    val choice = (get("choices") as? JsonArray)?.firstOrNull() as? JsonObject
    val message = choice?.get("message") as? JsonObject
    return summary.ifBlank { message?.reasoningContent().orEmpty() }.take(AI_CHAT_REPLY_LIMIT).trim()
}

private val replyValueStart = Regex("\"reply\"\\s*:\\s*\"")
private val questionTextStart = Regex("\"question\"\\s*:\\s*\\{\\s*\"text\"\\s*:\\s*\"")

internal fun aiStreamPreview(output: String): String {
    return extractStreamPreview(output).text
}

private data class AiStreamPreview(val text: String = "", val complete: Boolean = false)

private fun extractStreamPreview(output: CharSequence): AiStreamPreview {
    val text = output.trimStart()
    if (text.isEmpty() || "```json".startsWith(text, ignoreCase = true)) return AiStreamPreview()
    val candidate = if (text.startsWith("```json", ignoreCase = true)) text.drop(7).trimStart() else text
    if (candidate.startsWith('[')) {
        val next = candidate.drop(1).trimStart().firstOrNull() ?: return AiStreamPreview()
        if (next == '{') return AiStreamPreview(complete = true)
    }
    if (!candidate.startsWith('{')) {
        return AiStreamPreview(candidate.take(AI_CHAT_REPLY_LIMIT).toString(), candidate.length >= AI_CHAT_REPLY_LIMIT)
    }
    val reply = readPreviewString(candidate, replyValueStart)
    return if (reply.text.isNotBlank()) reply else readPreviewString(candidate, questionTextStart)
}

private fun readPreviewString(text: CharSequence, field: Regex): AiStreamPreview {
    val start = field.find(text)?.range?.last?.plus(1) ?: return AiStreamPreview()
    var complete = false
    val preview = buildString {
        var index = start
        while (index < text.length && length < AI_CHAT_REPLY_LIMIT) {
            when (val char = text[index++]) {
                '"' -> {
                    complete = true
                    break
                }
                '\\' -> {
                    if (index >= text.length) break
                    when (val escape = text[index++]) {
                        'n' -> append('\n')
                        'r' -> append('\r')
                        't' -> append('\t')
                        'u' -> {
                            if (index + 4 > text.length) break
                            val decoded = text.substring(index, index + 4).toIntOrNull(16) ?: break
                            append(decoded.toChar())
                            index += 4
                        }
                        else -> append(escape)
                    }
                }
                else -> append(char)
            }
        }
    }.let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
    return AiStreamPreview(preview, complete || preview.length >= AI_CHAT_REPLY_LIMIT)
}
