package com.x500x.cursimple.app.ai

import android.content.Context
import com.x500x.cursimple.R
import com.x500x.cursimple.app.mcp.fail
import com.x500x.cursimple.app.mcp.weekFields
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import com.x500x.cursimple.core.data.coerceAiImportTimeoutSeconds
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.DailySchedule
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.kernel.model.groupCourses
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class AiScheduleImportClient(
    private val client: OkHttpClient = OkHttpClient(),
    private val json: Json = AiImportJson,
) {
    internal suspend fun prepareImage(context: Context, imageUri: Uri): PreparedAiScheduleImage =
        withContext(Dispatchers.IO) { context.imageDataUrl(imageUri) }

    internal suspend fun recognize(
        image: PreparedAiScheduleImage?,
        config: AiImportConfig,
        turns: List<AiScheduleTurn>,
        prompt: String,
        termContext: String,
        newAttachment: Boolean,
    ): AiScheduleTurn = requestTurn(image, config, turns, prompt, termContext, newAttachment, onText = null)

    internal suspend fun recognizeStreaming(
        image: PreparedAiScheduleImage?,
        config: AiImportConfig,
        turns: List<AiScheduleTurn>,
        prompt: String,
        termContext: String,
        newAttachment: Boolean,
        mcpToolExecutor: AiMcpToolExecutor? = null,
        clarificationText: ((AiImportException) -> String?)? = null,
        today: LocalDate = LocalDate.now(),
        replyLanguage: String = Locale.getDefault().toLanguageTag(),
        localLookupReply: ((AiScheduleSource) -> AiScheduleTurn)? = null,
        position: AiAttachmentPosition? = null,
        onUpdate: (AiChatStreamUpdate) -> Unit,
    ): AiScheduleTurn = coroutineScope {
        val partial = MutableStateFlow<AiChatStreamUpdate?>(null)
        val listen = launch {
            partial.filterNotNull().collect { update ->
                onUpdate(update)
                delay(48)
            }
        }
        try {
            requestTurn(image, config, turns, prompt, termContext, newAttachment, mcpToolExecutor, clarificationText, today, replyLanguage, localLookupReply, position) {
                partial.value = it
            }
        } finally {
            listen.cancel()
        }
    }

    internal suspend fun prepareDocument(context: Context, uri: Uri): PreparedAiScheduleImage =
        withContext(Dispatchers.IO) { prepareAiDocument(context, uri) }

    private suspend fun requestTurn(
        image: PreparedAiScheduleImage?,
        config: AiImportConfig,
        turns: List<AiScheduleTurn>,
        prompt: String,
        termContext: String,
        newAttachment: Boolean,
        executor: AiMcpToolExecutor? = null,
        clarificationText: ((AiImportException) -> String?)? = null,
        today: LocalDate = LocalDate.now(),
        replyLanguage: String = Locale.getDefault().toLanguageTag(),
        localLookupReply: ((AiScheduleSource) -> AiScheduleTurn)? = null,
        position: AiAttachmentPosition? = null,
        onText: ((AiChatStreamUpdate) -> Unit)?,
    ): AiScheduleTurn = withContext(Dispatchers.Default) {
        val intent = aiChatIntent(prompt, turns, newAttachment, answeringAttachment = !newAttachment && position != null)
        aiImportRequire(config.apiUrl.isNotBlank() && config.apiKey.isNotBlank(), R.string.ai_error_config_incomplete)
        val endpoint = normalizeAiEndpoint(config.apiUrl)
        val responses = URI(endpoint).path.endsWith("/responses", ignoreCase = true)
        val streaming = onText != null
        val source = image.takeIf { newAttachment || intent.canDraft || intent.revisitAttachment }
        val completed = linkedSetOf<String>()
        var reasoning = ""
        suspend fun runTool(name: String, args: JsonObject, batch: AiImportBatch? = null): JsonObject {
            if (name !in intent.tools) fail("This action was not requested.")
            if (batch != null && name !in aiImportTools) fail("Other actions cannot run in a course preview.")
            onText?.invoke(AiChatStreamUpdate(reasoning = reasoning, mcpCalls = (completed + name).toList(), toolRunning = true))
            try {
                val output = batch?.collect(name, args) ?: executor?.invoke(name, args)
                    ?: aiImportError(R.string.ai_chat_schedule_unavailable)
                completed += name
                return output
            } finally {
                onText?.invoke(AiChatStreamUpdate(reasoning = reasoning, mcpCalls = completed.toList()))
            }
        }
        val schedule = if (executor != null && !newAttachment) {
            intent.readScheduleSource(prompt, today, termContext) { name, args -> runTool(name, args) }
        } else null
        if (schedule?.lookup != null && localLookupReply != null &&
            (schedule.lookup.clarification != null || schedule.context.length > MAX_AI_TOOL_RESULT_CHARS)
        ) return@withContext localLookupReply(schedule)
        if (schedule != null) aiImportRequire(schedule.context.length <= MAX_AI_TOOL_RESULT_CHARS, R.string.ai_chat_schedule_unavailable)
        val history = turns.chatContext(prompt, intent, newAttachment, schedule != null)
        fun initialBody(tools: Set<String>) = buildAiConversationRequest(
            endpoint, config.model, source?.dataUrl, history, prompt, if (intent.needsTiming) termContext else "",
            newAttachment, source?.previousDataUrl,
            stream = streaming, streamUsage = streaming, reasoningSummary = streaming,
            documentName = source?.documentName, documentText = source?.documentText,
            extraImageUrls = source?.extraImageUrls.orEmpty(), tools = tools, allowDraft = intent.canDraft,
            scheduleSource = schedule, replyLanguage = replyLanguage, position = position,
        )
        val exposedTools = if (executor == null || schedule != null) emptySet()
            else if (source != null) intent.tools - aiImportTools else intent.tools
        var body = initialBody(exposedTools)
        val calls = linkedMapOf<String, Pair<AiPendingToolCall, String>>()
        var usage: AiTokenUsage? = null
        fun finish(parse: () -> AiScheduleTurn): AiScheduleTurn {
            val turn = try {
                parse()
            } catch (failure: AiImportException) {
                if (!intent.canDraft) throw failure
                when (failure.messageRes) {
                    R.string.ai_error_missing_title, R.string.ai_error_missing_weekday,
                    R.string.ai_error_missing_start_node, R.string.ai_error_invalid_clock -> {
                        val question = clarificationText?.invoke(failure)?.take(240) ?: throw failure
                        AiScheduleTurn(prompt, "", emptyList(), updatesDraft = false,
                            question = AiScheduleQuestion(question, emptyList(), multiple = false))
                    }
                    else -> throw failure
                }
            }
            return turn.copy(usage = usage, reasoning = reasoning, mcpCalls = completed.toList(),
                previewWeek = schedule?.previewWeek, showTimetables = schedule?.showTimetables == true,
                targetTermId = if (schedule == null) turn.targetTermId else schedule.targetTermId,
                draftQuestion = intent.canDraft && turn.question != null,
                lookup = schedule?.courseLookup, queryDate = schedule?.queryDate)
        }
        fun publish(update: AiChatStreamUpdate) {
            onText?.invoke(update.copy(
                reasoning = combineAiReasoning(reasoning, update.reasoning),
                mcpCalls = completed.toList(),
            ))
        }
        var rounds = 0
        while (rounds <= MAX_AI_MCP_TOOL_ROUNDS) {
            val result = try {
                postConversation(config, endpoint, body, responses, ::publish)
            } catch (error: AiUpstreamException) {
                body = when {
                    error.toolsUnsupported && "tools" in body && rounds == 0 ->
                        JsonObject(initialBody(emptySet()).filterKeys { it in body })
                    error.streamOptionsUnsupported && "stream_options" in body -> JsonObject(body - "stream_options")
                    error.reasoningSummaryUnsupported && "reasoning" in body -> JsonObject(body - "reasoning")
                    error.streamUnsupported && "stream" in body -> JsonObject(body - "stream" - "stream_options")
                    else -> throw error
                }
                continue
            }
            reasoning = combineAiReasoning(reasoning, result.reasoning)
            usage = usage.plusRound(result.usage)
            if (result.toolCalls.isEmpty()) {
                return@withContext finish {
                    parseAiScheduleTurn(prompt, result.text, json, readOnly = !intent.canDraft)
                }
            }
            if (executor == null || "tools" !in body || result.toolCalls.none { it.name in exposedTools }) {
                aiImportError(R.string.ai_chat_tool_blocked)
            }
            if (rounds == MAX_AI_MCP_TOOL_ROUNDS) aiImportError(R.string.ai_chat_failed)
            aiImportRequire(result.toolCalls.size <= MAX_AI_CALLS_PER_ROUND, R.string.ai_chat_failed)
            val unique = result.toolCalls.distinctBy(AiPendingToolCall::callId)
            aiImportRequire(unique.size == result.toolCalls.size, R.string.ai_chat_failed)
            val imports = unique.count { it.name in aiImportTools && it.name in exposedTools }
            val batch = if (imports > 0) AiImportBatch() else null
            val roundExecutor: AiMcpToolExecutor = { name, args ->
                if (name !in exposedTools) fail("This action was not requested.")
                runTool(name, args, batch)
            }
            val outputs = unique.map { call ->
                val previous = calls[call.callId]
                aiImportRequire(previous == null || previous.first == call, R.string.ai_chat_failed)
                if (previous != null && call.name !in aiImportTools) previous
                else (call to executeAiMcpToolCall(call, roundExecutor, json)).also { calls[call.callId] = it }
            }
            if (batch != null && batch.complete(imports)) return@withContext finish { batch.preview(prompt) }
            if (rounds == 0 && unique.size == 1 && "show_settings" in completed) {
                return@withContext finish { AiScheduleTurn(prompt, "", emptyList(), updatesDraft = false, localSchedule = true) }
            }
            body = appendAiToolRoundToRequest(body, outputs, responses, result.reasoning)
            rounds++
        }
        aiImportError(R.string.ai_chat_failed)
    }

    private suspend fun postConversation(
        config: AiImportConfig,
        endpoint: String,
        payload: JsonObject,
        responses: Boolean,
        publish: (AiChatStreamUpdate) -> Unit,
    ): AiTextResponse {
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .apply { if ("stream" in payload) header("Accept", "text/event-stream, application/json") }
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return requestText(request, config.timeoutSeconds) { response ->
            if (!response.isSuccessful) throw readUpstreamError(response, config.apiKey)
            val body = response.body
            if (body.contentType()?.subtype == "event-stream") {
                readAiEventStream(body.source(), json, MAX_AI_RESPONSE_BYTES, config.apiKey, response.aiRequestId(), publish)
            } else {
                val root = readResponseObject(response, config.apiKey)
                val finish = root["choices"]?.asArrayOrNull()?.firstOrNull()?.asObjectOrNull()
                    ?.get("finish_reason")?.asTextOrNull()
                if (finish == "length" || finish == "content_filter") {
                    throw aiUpstreamError(buildJsonObject { put("code", finish) }, null, config.apiKey, response.aiRequestId())
                }
                val calls = extractAiToolCalls(root, responses)
                AiTextResponse(if (calls.isEmpty()) extractAiTextContent(root) else "", root.aiTokenUsage(), root.aiReasoningText(), calls)
            }
        }
    }

    internal suspend fun listModels(config: AiImportConfig): List<AiAvailableModel> {
        aiImportRequire(config.isComplete, R.string.ai_error_config_incomplete)
        val request = Request.Builder()
            .url(aiModelListEndpoint(config.apiUrl))
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .build()
        val root = requestText(request, config.timeoutSeconds) { response ->
            if (!response.isSuccessful) throw readUpstreamError(response, config.apiKey)
            readResponseObject(response, config.apiKey)
        }
        return withContext(Dispatchers.Default) {
            val models = root["data"]?.asArrayOrNull() ?: root["models"]?.asArrayOrNull()
            models.orEmpty().asSequence()
                .mapNotNull(::parseAiAvailableModel).distinctBy(AiAvailableModel::id)
                .sortedWith(compareBy({ it.provider.orEmpty().lowercase() }, { it.name.lowercase() }, { it.id })).toList()
        }
    }

    /** Send a minimal live ping against the configured endpoint and model to verify key, route, and permissions. */
    internal suspend fun testConnection(config: AiImportConfig): AiConnectionTestResult {
        aiImportRequire(config.isComplete, R.string.ai_error_config_incomplete)
        val endpoint = normalizeAiEndpoint(config.apiUrl)
        val model = effectiveAiModel(config)
        val payload = buildAiConnectionTestRequest(endpoint, model).toString()
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val startedNanos = System.nanoTime()
        requestText(request, config.timeoutSeconds.coerceAtMost(30)) { response ->
            if (!response.isSuccessful) throw readUpstreamError(response, config.apiKey)
            val root = readResponseObject(response, config.apiKey)
            extractAiTextContent(root)
        }
        val elapsedMs = ((System.nanoTime() - startedNanos) / 1_000_000L).coerceAtLeast(1L)
        return AiConnectionTestResult(model = model, elapsedMs = elapsedMs)
    }

    private fun readResponseObject(response: Response, apiKey: String): JsonObject {
        val root = json.parseToJsonElement(readBoundedText(response)).asObjectOrNull()
            ?: aiImportError(R.string.ai_error_not_json_object)
        if (root.reportsAiUpstreamFailure()) throw aiUpstreamError(root, status = null, apiKey, response.aiRequestId())
        return root
    }

    private fun readUpstreamError(response: Response, apiKey: String): AiUpstreamException {
        val body = try {
            response.peekBody(MAX_AI_ERROR_BYTES).string()
        } catch (_: IOException) {
            ""
        }
        return parseAiUpstreamError(json, body, response.code, apiKey, response.aiRequestId(), response.header("Retry-After"))
    }

    private fun readBoundedText(response: Response): String {
        val source = response.body.source()
        source.request(MAX_AI_RESPONSE_BYTES + 1)
        aiImportRequire(source.buffer.size <= MAX_AI_RESPONSE_BYTES, R.string.ai_error_response_too_large)
        return source.readUtf8()
    }

    private suspend fun <T> requestText(request: Request, timeoutSeconds: Int, read: (Response) -> T): T {
        val requestClient = client.withAiImportTimeout(timeoutSeconds)
        return suspendCancellableCoroutine { continuation ->
            val call = requestClient.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use(read)
                    }
                    if (continuation.isActive) continuation.resumeWith(result)
                }
            })
        }
    }

    private fun Context.imageDataUrl(uri: Uri): PreparedAiScheduleImage {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) aiImportError(R.string.ai_error_open_image)
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        aiImportRequire(bounds.outWidth > 0 && bounds.outHeight > 0, R.string.ai_error_image_format)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = aiImageSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_SIDE)
        }
        val decoded = contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) aiImportError(R.string.ai_error_open_image)
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: aiImportError(R.string.ai_error_image_format)
        // Apply EXIF orientation before sending camera images for recognition.
        val bitmap = applyExifOrientation(uri, decoded)
        val scaled = bitmap.scaleDown(MAX_IMAGE_SIDE)
        if (scaled !== bitmap) bitmap.recycle()
        return try {
            PreparedAiScheduleImage(scaled.aiJpegUrl(JPEG_QUALITY, R.string.ai_error_image_format))
        } finally {
            scaled.recycle()
        }
    }

    /** Correct EXIF rotation; preserve the bitmap if orientation is unavailable. */
    private fun Context.applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            contentResolver.openInputStream(uri).use { stream ->
                stream ?: return bitmap
                android.media.ExifInterface(stream).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
        val matrix = android.graphics.Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val rotated = runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrNull() ?: return bitmap
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    private companion object {
        const val MAX_IMAGE_SIDE = 2400
        const val JPEG_QUALITY = 90
        // Limit schedule JSON responses to 2 MiB.
        const val MAX_AI_RESPONSE_BYTES = 2L * 1024 * 1024
        const val MAX_AI_ERROR_BYTES = 32L * 1024
    }
}

internal data class AiAvailableModel(val id: String, val name: String, val provider: String?)

private fun parseAiAvailableModel(row: JsonElement): AiAvailableModel? {
    val entry = row.asObjectOrNull()
    val rawId = entry?.getAny("id", "name")?.asTextOrNull() ?: (row as? JsonPrimitive)?.asTextOrNull()
    val id = rawId?.trim()?.takeIf { it.isNotEmpty() && it.length <= 160 && it.none(Char::isISOControl) } ?: return null
    val name = entry?.getAny("display_name", "displayName", "label")?.asTextOrNull()
        ?.filterNot(Char::isISOControl)?.trim()?.take(120)?.takeIf(String::isNotEmpty) ?: id
    val namespace = id.substringBefore('/', missingDelimiterValue = "").takeIf(String::isNotEmpty)
    val provider = namespace?.takeIf { it in setOf("auto", "group") } ?: entry?.getAny("provider_name", "provider", "owned_by")?.asTextOrNull()
        ?.filterNot(Char::isISOControl)?.trim()?.take(60)?.takeIf(String::isNotEmpty)
        ?: namespace
    return AiAvailableModel(id, name, provider)
}

private fun Response.aiRequestId(): String? =
    header("x-request-id") ?: header("request-id") ?: header("x-correlation-id")

private val AiImportJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

internal fun OkHttpClient.withAiImportTimeout(timeoutSeconds: Int): OkHttpClient {
    val timeout = Duration.ofSeconds(coerceAiImportTimeoutSeconds(timeoutSeconds).toLong())
    return newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(timeout)
        .connectTimeout(timeout)
        .readTimeout(timeout)
        .writeTimeout(timeout)
        .build()
}

internal fun extractAiTextContent(
    bodyText: String,
    json: Json = AiImportJson,
): String {
    val root = json.parseToJsonElement(bodyText).asObjectOrNull()
        ?: aiImportError(R.string.ai_error_not_json_object)
    return extractAiTextContent(root)
}

internal fun extractAiTextContent(root: JsonObject): String {
    root["output_text"]?.asTextOrNull()?.takeIf(String::isNotBlank)?.let { return it }
    root["choices"]?.asArrayOrNull()
        ?.firstOrNull()
        ?.asObjectOrNull()
        ?.let { choice ->
            choice["text"]?.asTextOrNull()?.takeIf(String::isNotBlank)?.let { return it }
            choice["message"]?.asObjectOrNull()
                ?.get("content")
                ?.asTextOrNull()
                ?.takeIf(String::isNotBlank)
                ?.let { return it }
        }
    root["output"]?.asArrayOrNull()?.forEach { item ->
        val output = item.asObjectOrNull() ?: return@forEach
        if (output["type"]?.asTextOrNull() == "reasoning") return@forEach
        output["content"]?.asArrayOrNull()?.forEach { content ->
            content.asTextOrNull()?.takeIf(String::isNotBlank)?.let { return it }
        }
    }
    root["content"]?.asTextOrNull()?.takeIf(String::isNotBlank)?.let { return it }
    aiImportError(R.string.ai_error_no_text)
}

internal fun parseAiScheduleImportContent(
    text: String,
    json: Json = AiImportJson,
): AiScheduleImportPayload = parseAiScheduleImportElement(json.parseToJsonElement(extractAiJsonPayload(text)))

internal fun parseAiScheduleImportElement(
    rootElement: JsonElement,
    allowEmpty: Boolean = false,
    requireValidWeeks: Boolean = false,
): AiScheduleImportPayload {
    val root = when (rootElement) {
        is JsonObject -> rootElement
        is JsonArray -> buildJsonObject { put("courses", rootElement) }
        else -> aiImportError(R.string.ai_error_not_schedule)
    }
    if (requireValidWeeks) validateAiWeekArrays(root)
    val schedule = parseSchedule(root)
    val manualCourses = parseCourseArray(
        root.getAny("manualCourses", "manual_courses", "manual", "手动课程")?.asArrayOrNull(),
        dailyDayOfWeek = null,
        sourceName = AiImportTextArg(R.string.ai_source_manual_courses),
    )
    aiImportRequire(allowEmpty || schedule != null || manualCourses.isNotEmpty(), R.string.ai_error_no_courses)
    schedule?.let(::validateImportedSchedule)
    validateImportedManualCourses(manualCourses)
    return AiScheduleImportPayload(schedule = schedule, manualCourses = manualCourses)
}

private fun validateAiWeekArrays(element: JsonElement, depth: Int = 0) {
    aiImportRequire(depth <= 24, R.string.ai_error_not_schedule)
    when (element) {
        is JsonArray -> element.forEach { validateAiWeekArrays(it, depth + 1) }
        is JsonObject -> element.forEach { (key, value) ->
            if (key.lowercase() in AI_WEEK_FIELDS) {
                aiImportRequire(value is JsonArray &&
                    value.all { ((it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0) in 1..60 },
                    R.string.ai_error_invalid_week)
            } else validateAiWeekArrays(value, depth + 1)
        }
        else -> Unit
    }
}

private val AI_WEEK_FIELDS = setOf("weeks", "week", "weekrange", "周次", "教学周")

internal fun extractAiJsonPayload(text: String): String {
    val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```")
        .find(text)
        ?.groupValues
        ?.getOrNull(1)
    val candidate = fenced ?: text
    if (candidate.trim().startsWith('[') && candidate.trim().endsWith(']')) return candidate.trim()
    val objectStart = candidate.indexOf('{')
    val objectEnd = candidate.lastIndexOf('}')
    if (objectStart >= 0 && objectEnd > objectStart) {
        return candidate.substring(objectStart, objectEnd + 1)
    }
    val arrayStart = candidate.indexOf('[')
    val arrayEnd = candidate.lastIndexOf(']')
    aiImportRequire(arrayStart >= 0 && arrayEnd > arrayStart, R.string.ai_error_no_json)
    return candidate.substring(arrayStart, arrayEnd + 1)
}

private fun parseSchedule(root: JsonObject): TermSchedule? {
    val scheduleElement = root.getAny("schedule", "termSchedule", "课表")
    val source = when (scheduleElement) {
        is JsonObject -> scheduleElement
        is JsonArray -> buildJsonObject { put("courses", scheduleElement) }
        else -> root
    }
    val dailySchedules = parseDailySchedules(source).ifEmpty {
        groupCourses(parseFlatCourses(source))
    }
    if (dailySchedules.isEmpty()) return null
    val uniqueDailySchedules = ensureUniqueScheduleCourseIds(dailySchedules)
    return TermSchedule(
        termId = source.getAny("termId", "term", "学期")?.asTextOrNull()?.takeIf(String::isNotBlank)
            ?: "ai-image-import",
        updatedAt = source.getAny("updatedAt", "更新时间")?.asTextOrNull().orEmpty(),
        dailySchedules = uniqueDailySchedules,
    )
}

private fun parseDailySchedules(source: JsonObject): List<DailySchedule> {
    val dailyArray = source.getAny("dailySchedules", "days", "daySchedules", "weeklySchedule", "日程", "每日课程")
        ?.asArrayOrNull()
    if (dailyArray != null) {
        return dailyArray
            .flatMap { daily ->
                val dailyObject = daily.asObjectOrNull() ?: return@flatMap emptyList()
                val dailyDay = parseDayOfWeek(
                    dailyObject.getAny("dayOfWeek", "weekday", "day", "星期", "周几"),
                )
                val courses = parseCourseArray(
                    dailyObject.getAny("courses", "classes", "lessons", "items", "课程", "课程列表")
                        ?.asArrayOrNull(),
                    dailyDayOfWeek = dailyDay,
                    sourceName = AiImportTextArg(R.string.ai_source_daily_courses),
                )
                groupCourses(courses)
            }
    }
    return source.entries.flatMap { (key, value) ->
        val day = parseDayOfWeekText(key) ?: return@flatMap emptyList()
        val coursesArray = when (value) {
            is JsonArray -> value
            is JsonObject -> value.getAny("courses", "classes", "lessons", "items", "课程", "课程列表")
                ?.asArrayOrNull()
            else -> null
        } ?: return@flatMap emptyList()
        groupCourses(parseCourseArray(coursesArray, dailyDayOfWeek = day, sourceName = key))
    }
}

private fun parseFlatCourses(source: JsonObject): List<CourseItem> {
    val courses = source.getAny("courses", "classes", "lessons", "items", "courseItems", "课程", "课程列表")
        ?.asArrayOrNull()
        ?: return emptyList()
    return parseCourseArray(courses, dailyDayOfWeek = null, sourceName = AiImportTextArg(R.string.ai_source_courses))
}

private fun parseCourseArray(
    courses: JsonArray?,
    dailyDayOfWeek: Int?,
    sourceName: Any,
): List<CourseItem> {
    if (courses == null) return emptyList()
    return ensureUniqueCourseIds(
        courses.mapIndexed { index, element ->
            val courseObject = element.asObjectOrNull()
                ?: aiImportError(R.string.ai_error_item_not_course, sourceName, index + 1)
            parseCourse(courseObject, dailyDayOfWeek, index)
        },
    )
}

private fun parseCourse(
    course: JsonObject,
    dailyDayOfWeek: Int?,
    index: Int,
): CourseItem {
    val title = course.getAny("title", "name", "courseName", "课程名", "课程名称", "课程")
        ?.asTextOrNull()
        ?.takeIf(String::isNotBlank)
        ?: aiImportError(R.string.ai_error_missing_title, index + 1)
    val slot = course.getAny("time", "slot", "courseTime", "上课时间", "时间")
    val time = slot.asObjectOrNull()
    val dayOfWeek = parseDayOfWeek(
        time?.getAny("dayOfWeek", "weekday", "day", "星期", "周几")
            ?: course.getAny("dayOfWeek", "weekday", "day", "星期", "周几"),
    ) ?: dailyDayOfWeek ?: aiImportError(R.string.ai_error_missing_weekday, title)
    fun timeField(vararg names: String): JsonElement? =
        time?.getAny(*names)?.takeUnless { it == JsonNull } ?: course.getAny(*names)?.takeUnless { it == JsonNull }
    val nodeRange = parseNodeRange(
        timeField("nodes", "sections", "periods", "period", "node", "节次", "上课节次", "節次", "上課節次")
            ?: slot?.takeIf { it is JsonPrimitive && ('节' in it.content || '節' in it.content) },
    )
    val startClock = timeField("reminderStartTime", "startTime", "start_time", "beginTime", "开始时间", "開始時間")
    val endClock = timeField("reminderEndTime", "endTime", "end_time", "finishTime", "结束时间", "結束時間")
    val rangeClock = parseAiClockRange(
        time?.getAny("clock", "timeRange", "time", "时间", "上课时间")
            ?: course.getAny("clock", "timeRange", "时间", "上课时间") ?: slot,
    )
    val clock = when {
        startClock != null || endClock != null -> {
            val start = parseAiClock(startClock)
            val end = parseAiClock(endClock)
            aiImportRequire(start != null && end != null && start < end, R.string.ai_error_invalid_clock, title)
            start!! to end!!
        }
        rangeClock != null -> rangeClock
        else -> null
    }
    val inferredFromClock = clock?.let { (start, end) -> inferNodeRangeFromClock(start, end) }
    val startNode = parseNode(
        timeField("startNode", "start_node", "startSection", "startPeriod", "sectionStart", "periodStart", "start", "开始节次", "開始節次"),
    ) ?: nodeRange?.first ?: inferredFromClock?.first ?: aiImportError(R.string.ai_error_missing_start_node, title)
    val endNode = parseNode(
        timeField("endNode", "end_node", "endSection", "endPeriod", "sectionEnd", "periodEnd", "end", "结束节次", "結束節次"),
    ) ?: nodeRange?.second ?: inferredFromClock?.second ?: startNode
    val teacher = course.getAny("teacher", "teachers", "instructor", "教师", "老师")
        ?.asTextOrNull()
        .orEmpty()
    val location = course.getAny("location", "room", "classroom", "place", "地点", "教室")
        ?.asTextOrNull()
        .orEmpty()
    val weeks = parseWeeks(
        course.getAny("weeks", "week", "weekRange", "周次", "教学周"),
        time?.getAny("weeks", "week", "weekRange", "周次", "教学周"),
    )
    return CourseItem(
        id = course.getAny("id", "courseId", "课程ID")
            ?.asTextOrNull()
            ?.takeIf(String::isNotBlank)
            ?: buildCourseId(title, teacher, location, dayOfWeek, startNode, endNode, weeks, index),
        title = title,
        teacher = teacher,
        location = location,
        weeks = weeks,
        weekTitles = course.weekFields("weekTitles", emptyMap(), 160),
        weekTeachers = course.weekFields("weekTeachers", emptyMap(), 120),
        weekLocations = course.weekFields("weekLocations", emptyMap(), 160),
        category = parseCourseCategory(course.getAny("category", "type", "类别", "类型")),
        time = CourseTimeSlot(dayOfWeek = dayOfWeek, startNode = startNode, endNode = endNode),
        reminderStartTime = clock?.first?.toString(),
        reminderEndTime = clock?.second?.toString(),
    )
}

private val AI_CLOCK_FORMAT = Regex("([01]?\\d|2[0-3])[:：]([0-5]\\d)")
private val AI_CLOCK_RANGE_FORMAT = Regex("([01]?\\d|2[0-3])(?:[:：]([0-5]\\d))?\\s*[-–—~至到]\\s*([01]?\\d|2[0-3])[:：]([0-5]\\d)")

private fun parseAiClock(element: JsonElement?): LocalTime? {
    val text = (element as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull?.trim() ?: return null
    val match = AI_CLOCK_FORMAT.matchEntire(text) ?: return null
    return runCatching { LocalTime.of(match.groupValues[1].toInt(), match.groupValues[2].toInt()) }.getOrNull()
}

private fun parseAiClockRange(element: JsonElement?): Pair<LocalTime, LocalTime>? {
    val text = (element as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.contentOrNull?.trim() ?: return null
    val match = AI_CLOCK_RANGE_FORMAT.find(text) ?: return null
    val startHour = match.groupValues[1].toIntOrNull() ?: return null
    val startMin = match.groupValues[2].toIntOrNull() ?: 0
    val endHour = match.groupValues[3].toIntOrNull() ?: return null
    val endMin = match.groupValues[4].toIntOrNull() ?: return null
    val start = runCatching { LocalTime.of(startHour, startMin) }.getOrNull() ?: return null
    val end = runCatching { LocalTime.of(endHour, endMin) }.getOrNull() ?: return null
    return if (start < end) start to end else null
}

/** Map clock-only courses (without numbered periods) to sensible grid positions while preserving exact clock times. */
internal fun inferNodeRangeFromClock(start: LocalTime, end: LocalTime): Pair<Int, Int> {
    val startNode = when {
        start < LocalTime.of(9, 45) -> 1
        start < LocalTime.of(12, 30) -> 3
        start < LocalTime.of(15, 45) -> 5
        start < LocalTime.of(18, 0) -> 7
        else -> 9
    }
    val durationMinutes = java.time.Duration.between(start, end).toMinutes().coerceAtLeast(30)
    val span = ((durationMinutes + 35) / 55).toInt().coerceIn(1, 4)
    return startNode to (startNode + span - 1).coerceAtMost(12)
}

private fun ensureUniqueCourseIds(courses: List<CourseItem>): List<CourseItem> {
    val seen = mutableMapOf<String, Int>()
    return courses.map { course ->
        val previousCount = seen[course.id] ?: 0
        seen[course.id] = previousCount + 1
        if (previousCount == 0) course else course.copy(id = course.uniqueId(previousCount + 1))
    }
}

private fun ensureUniqueScheduleCourseIds(dailySchedules: List<DailySchedule>): List<DailySchedule> {
    val seen = mutableMapOf<String, Int>()
    return dailySchedules.map { daily ->
        daily.copy(
            courses = daily.courses.map { course ->
                val previousCount = seen[course.id] ?: 0
                seen[course.id] = previousCount + 1
                if (previousCount == 0) course else course.copy(id = course.uniqueId(previousCount + 1))
            },
        )
    }
}

private fun CourseItem.uniqueId(occurrence: Int): String =
    "$id-${time.dayOfWeek}-${time.startNode}-${time.endNode}-$occurrence"

private fun JsonObject.getAny(vararg keys: String): JsonElement? {
    keys.forEach { key -> this[key]?.let { return it } }
    keys.forEach { key ->
        entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value?.let { return it }
    }
    return null
}

private fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

private fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray

private fun JsonElement?.asTextOrNull(): String? {
    return when (this) {
        null, JsonNull -> null
        is JsonPrimitive -> contentOrNull?.trim()
        is JsonArray -> mapNotNull { it.asTextOrNull()?.takeIf(String::isNotBlank) }
            .joinToString("、")
            .takeIf(String::isNotBlank)
        is JsonObject -> getAny("text", "output_text", "value", "name", "content")?.asTextOrNull()
    }
}

private fun parseDayOfWeek(element: JsonElement?): Int? {
    val text = element.asTextOrNull() ?: return null
    return parseDayOfWeekText(text)
}

private fun parseDayOfWeekText(text: String): Int? {
    val normalized = text.trim().lowercase()
    if (normalized.isBlank()) return null
    if (normalized.contains("sun") || normalized.contains("周日") || normalized.contains("星期日") ||
        normalized.contains("礼拜日") || normalized.contains("周天") || normalized.contains("星期天")
    ) {
        return 7
    }
    listOf(
        "mon" to 1,
        "tue" to 2,
        "wed" to 3,
        "thu" to 4,
        "fri" to 5,
        "sat" to 6,
        "一" to 1,
        "二" to 2,
        "三" to 3,
        "四" to 4,
        "五" to 5,
        "六" to 6,
    ).firstOrNull { (token, _) -> normalized.contains(token) }?.let { return it.second }
    return Regex("\\d").find(normalized)?.value?.toIntOrNull()?.takeIf { it in 1..7 }
}

private val nodeNumber = Regex("""(?<!\d)\d{1,2}(?!\d)|[一二三四五六七八九十]+""")
private const val nodeDigits = "零一二三四五六七八九"

private fun parseNodeNumber(text: String): Int? {
    val value = text.toIntOrNull() ?: when {
        text.length == 1 && text != "十" -> nodeDigits.indexOf(text)
        text.indexOf('十') in 0..1 -> {
            val tens = text.substringBefore('十').ifEmpty { "一" }
            val ones = text.substringAfter('十').ifEmpty { "零" }
            if (tens.length != 1 || ones.length != 1 || ones !in nodeDigits) return null
            nodeDigits.indexOf(tens) * 10 + nodeDigits.indexOf(ones)
        }
        else -> return null
    }
    return value.takeIf { it in 1..32 }
}

private fun nodeNumbers(element: JsonElement?): Sequence<Int> {
    val raw = element.asTextOrNull() ?: return emptySequence()
    val text = when {
        ':' in raw || '：' in raw -> {
            if ('节' !in raw && '節' !in raw) return emptySequence()
            raw.substringBefore('节').substringBefore('節').substringAfter('第')
        }
        else -> raw.substringAfter('第')
    }
    return nodeNumber.findAll(text).mapNotNull { parseNodeNumber(it.value) }
}

private fun parseNode(element: JsonElement?): Int? {
    if (element is JsonPrimitive) element.intOrNull?.let { return it.takeIf { node -> node in 1..32 } }
    return nodeNumbers(element).firstOrNull()
}

private fun parseNodeRange(element: JsonElement?): Pair<Int, Int>? {
    return when (element) {
        is JsonArray -> {
            val nodes = element.mapNotNull(::parseNode)
            if (nodes.isEmpty()) null else nodes.first() to nodes.last()
        }
        else -> {
            val numbers = nodeNumbers(element).iterator()
            if (!numbers.hasNext()) return null
            val start = numbers.next()
            var end = start
            while (numbers.hasNext()) end = numbers.next()
            start to end
        }
    }
}

private fun parseWeeks(vararg elements: JsonElement?): List<Int> {
    elements.forEach { element ->
        parseWeeksElement(element)?.let { return it }
    }
    return emptyList()
}

private fun parseWeeksElement(element: JsonElement?): List<Int>? {
    return when (element) {
        null, JsonNull -> null
        is JsonArray -> element
            .flatMap { parseWeeksElement(it).orEmpty() }
            .filter { it in 1..60 }
            .distinct()
            .sorted()
        is JsonObject -> {
            element.getAny("weeks", "week", "weekRange", "周次", "教学周")
                ?.let(::parseWeeksElement)
                ?: parseWeekRangeObject(element)
        }
        else -> parseWeeksText(element.asTextOrNull())
    }
}

private fun parseWeekRangeObject(obj: JsonObject): List<Int>? {
    val start = obj.getAny("start", "from", "begin", "开始周")?.asTextOrNull()?.firstNumber()
    val end = obj.getAny("end", "to", "结束周")?.asTextOrNull()?.firstNumber() ?: start
    if (start == null || end == null) return null
    val text = obj.asTextOrNull().orEmpty()
    return filterOddEven((maxOf(start, 1)..minOf(end, 60)).toList(), text)
}

private fun parseWeeksText(rawText: String?): List<Int>? {
    val text = rawText?.trim() ?: return null
    if (text.isBlank()) return emptyList()
    if (text.contains("全") || text.contains("每周") || text.contains("all", ignoreCase = true)) {
        return emptyList()
    }
    val normalized = text
        .replace("第", "")
        .replace("周", "")
        .replace(" ", "")
    val weeks = mutableListOf<Int>()
    WEEK_OR_NODE_RANGE_REGEX.findAll(normalized).forEach { match ->
        val start = match.groupValues[1].toIntOrNull()
        val end = match.groupValues[2].toIntOrNull()
        if (start != null && end != null) weeks += start..end
    }
    val withoutRanges = WEEK_OR_NODE_RANGE_REGEX.replace(normalized, " ")
    Regex("\\d{1,2}").findAll(withoutRanges).forEach { match ->
        match.value.toIntOrNull()?.let { weeks += it }
    }
    return filterOddEven(weeks, text)
        .filter { it in 1..60 }
        .distinct()
        .sorted()
}

private fun filterOddEven(weeks: List<Int>, text: String): List<Int> {
    val oddOnly = text.contains("单") || text.contains("odd", ignoreCase = true)
    val evenOnly = text.contains("双") || text.contains("even", ignoreCase = true)
    return weeks.filter { week ->
        (!oddOnly || week % 2 == 1) && (!evenOnly || week % 2 == 0)
    }
}

private fun String.firstNumber(): Int? = Regex("\\d{1,2}").find(this)?.value?.toIntOrNull()

private fun parseCourseCategory(element: JsonElement?): CourseCategory {
    val text = element.asTextOrNull()?.lowercase().orEmpty()
    return if (text.contains("exam") || text.contains("考试") || text.contains("测验")) {
        CourseCategory.Exam
    } else {
        CourseCategory.Course
    }
}

private fun buildCourseId(
    title: String,
    teacher: String,
    location: String,
    dayOfWeek: Int,
    startNode: Int,
    endNode: Int,
    weeks: List<Int>,
    index: Int,
): String {
    val raw = listOf(title, teacher, location, dayOfWeek, startNode, endNode, weeks.joinToString(","))
        .joinToString("|")
    val hash = MessageDigest.getInstance("SHA-1")
        .digest(raw.toByteArray(Charsets.UTF_8))
        .take(6)
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    return "ai-$dayOfWeek-$startNode-$endNode-$index-$hash"
}

private fun validateImportedCourseBounds(course: CourseItem) {
    aiImportRequire(course.id.isNotBlank(), R.string.ai_error_empty_course_id)
    aiImportRequire(course.title.isNotBlank(), R.string.ai_error_empty_course_title)
    aiImportRequire(course.time.dayOfWeek in 1..7, R.string.ai_error_invalid_course_weekday, course.time.dayOfWeek)
    aiImportRequire(course.time.startNode in 1..32, R.string.ai_error_invalid_start_node, course.time.startNode)
    aiImportRequire(course.time.endNode in course.time.startNode..32, R.string.ai_error_invalid_end_node, course.time.endNode)
    aiImportRequire(course.weeks.all { it in 1..60 }, R.string.ai_error_invalid_week)
}

private fun validateImportedSchedule(schedule: TermSchedule) {
    val courses = schedule.dailySchedules.flatMap { daily ->
        aiImportRequire(daily.dayOfWeek in 1..7, R.string.ai_error_invalid_weekday, daily.dayOfWeek)
        daily.courses.onEach { course ->
            validateImportedCourseBounds(course)
            aiImportRequire(course.time.dayOfWeek == daily.dayOfWeek, R.string.ai_error_weekday_mismatch)
        }
    }
    aiImportRequire(courses.size <= 1000, R.string.ai_error_too_many_courses)
}

/** Apply the same schedule validation to manually entered courses. */
private fun validateImportedManualCourses(courses: List<CourseItem>) {
    courses.forEach(::validateImportedCourseBounds)
    aiImportRequire(courses.size <= 1000, R.string.ai_error_too_many_courses)
}

private val WEEK_OR_NODE_RANGE_REGEX = Regex("(\\d{1,2})\\s*(?:-|~|—|–|至|到)\\s*(\\d{1,2})")

private val KNOWN_AI_ENDPOINT_SUFFIXES = listOf(
    "/chat/completions",
    "/completions",
    "/responses",
    "/messages",
)
private val AI_VERSION_SEGMENT = Regex("/v\\d+$", RegexOption.IGNORE_CASE)

internal fun normalizeAiEndpoint(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return trimmed
    return requireHttpsAiEndpoint(if (trimmed.contains("://")) trimmed else "https://$trimmed").let { endpoint ->
        val route = URI(endpoint)
        val path = route.rawPath.orEmpty().trimEnd('/')
        val preset = AiImportPreset.forEndpoint(route)
        val suffix = when {
            KNOWN_AI_ENDPOINT_SUFFIXES.any { path.endsWith(it, ignoreCase = true) } -> ""
            path.isEmpty() && preset != null -> URI(preset.endpoint).rawPath
            AI_VERSION_SEGMENT.containsMatchIn(path) -> "/chat/completions"
            else -> "/v1/chat/completions"
        }
        "https://${route.rawAuthority}$path$suffix" + (route.rawQuery?.let { "?$it" } ?: "")
    }
}

internal data class AiConnectionTestResult(
    val model: String,
    val elapsedMs: Long,
)

internal fun buildAiConnectionTestRequest(endpoint: String, model: String): JsonObject {
    val path = URI(endpoint).path.orEmpty()
    return if (path.endsWith("/responses", ignoreCase = true)) {
        buildJsonObject {
            put("model", model)
            put("input", "Reply OK")
            put("max_output_tokens", 16)
        }
    } else {
        buildJsonObject {
            put("model", model)
            put("max_tokens", 16)
            put("temperature", 0)
            put("messages", JsonArray(listOf(
                buildJsonObject {
                    put("role", "user")
                    put("content", "Reply OK")
                },
            )))
        }
    }
}

internal fun aiModelListEndpoint(rawUrl: String): String {
    val endpoint = URI(normalizeAiEndpoint(rawUrl))
    val path = endpoint.rawPath
    val suffix = KNOWN_AI_ENDPOINT_SUFFIXES.firstOrNull { path.endsWith(it, ignoreCase = true) }.orEmpty()
    return "https://${endpoint.rawAuthority}${path.dropLast(suffix.length)}/models" +
        (endpoint.rawQuery?.let { "?$it" } ?: "")
}

// Choose a power-of-two decode sample before loading oversized images.
internal fun aiImageSampleSize(width: Int, height: Int, maxSide: Int): Int {
    if (width <= 0 || height <= 0 || maxSide <= 0) return 1
    var side = width.coerceAtLeast(height)
    var sampleSize = 1
    while (side / 2 >= maxSide) {
        side /= 2
        sampleSize *= 2
    }
    return sampleSize
}

internal fun requireHttpsAiEndpoint(url: String): String {
    val uri = runCatching { URI(url) }.getOrNull()
    aiImportRequire(uri?.scheme.equals("https", ignoreCase = true) && uri?.host != null &&
        uri.rawUserInfo == null && uri.rawFragment == null && (uri.port == -1 || uri.port in 1..65535),
        R.string.ai_error_https_required)
    return url
}
