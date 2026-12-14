package com.x500x.cursimple.app.ai

import android.content.Context
import com.x500x.cursimple.R
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Pure parsing carries resource IDs and arguments; the UI localizes errors. */
class AiImportException(
    val messageRes: Int,
    val formatArgs: List<Any> = emptyList(),
) : IllegalArgumentException()

class AiImportTextArg(val res: Int)

fun Context.aiImportErrorText(error: Throwable): String? {
    return when (error) {
        is AiImportException -> {
            val args = error.formatArgs.map { if (it is AiImportTextArg) getString(it.res) else it }
            getString(error.messageRes, *args.toTypedArray())
        }
        is AiUpstreamException -> error.status?.let { getString(R.string.ai_error_request_failed, it) }
            ?: getString(R.string.ai_chat_upstream_failed)
        is SocketTimeoutException -> getString(R.string.ai_chat_timeout)
        is UnknownHostException -> getString(R.string.ai_chat_dns_failed)
        is SSLException -> getString(R.string.ai_chat_tls_failed)
        else -> null
    }
}

/** Safe, bounded fields for the chat UI. The exception message never contains the response body. */
internal class AiUpstreamException(
    val status: Int?,
    val detail: String?,
    val gatewayCode: String?,
    val provider: String?,
    val requestId: String?,
    val retryAfter: String?,
    val streamUnsupported: Boolean,
    val streamOptionsUnsupported: Boolean,
    val reasoningSummaryUnsupported: Boolean,
    val toolsUnsupported: Boolean = false,
) : IOException() {
    val hasDetails: Boolean
        get() = detail != null || gatewayCode != null || provider != null || requestId != null || retryAfter != null
}

internal fun JsonObject.reportsAiUpstreamFailure(): Boolean =
    get("error")?.let { it != JsonNull && (it !is JsonPrimitive || it.contentOrNull?.isNotBlank() == true) } == true ||
        field("status") in setOf("failed", "incomplete", "error")

internal fun parseAiUpstreamError(
    json: Json,
    body: String,
    status: Int?,
    apiKey: String = "",
    requestId: String? = null,
    retryAfter: String? = null,
): AiUpstreamException {
    val text = body.trim()
    val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    val plainText = text.takeUnless { it.startsWith('{') || it.startsWith('[') || it.startsWith('<') }
    return aiUpstreamError(root, status, apiKey, requestId, retryAfter, plainText)
}

internal fun aiUpstreamError(
    root: JsonObject?,
    status: Int?,
    apiKey: String,
    requestId: String? = null,
    retryAfter: String? = null,
    plainText: String? = null,
): AiUpstreamException {
    val response = root?.get("response") as? JsonObject ?: root
    val failure = response?.get("error")
    val error = failure as? JsonObject
    val incomplete = response?.get("incomplete_details") as? JsonObject
    val metadata = error?.get("metadata") as? JsonObject
    val raw = metadata?.get("raw")
    val rawText = raw.errorPrimitive()?.take(12_000)
    val upstream = error?.get("upstream") as? JsonObject ?: raw as? JsonObject
        ?: rawText?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    val upstreamError = upstream?.get("error") as? JsonObject ?: upstream
    val detail = error.field("message", "detail", "msg")
        ?: failure.errorPrimitive()
        ?: response.field("message", "detail", "msg", "error_description")
        ?: incomplete.field("reason")
        ?: plainText
    val upstreamDetail = upstreamError.field("message", "detail", "msg")
        ?: upstream?.get("error").errorPrimitive()
        ?: rawText?.trim()?.takeUnless { it.startsWith('{') || it.startsWith('[') || it.startsWith('<') }
    val code = error.field("code", "type")
        ?: response.field("code", "error_code")
        ?: response.field("type")?.takeUnless { it.startsWith("response.") || it == "error" }
    val parameter = error.field("param") ?: response.field("param")
    val unsupported = status in setOf(405, 415, 501) ||
        (status in setOf(400, 404, 422) &&
            (parameter.equals("stream", true) || STREAM_UNSUPPORTED.containsMatchIn(detail.orEmpty())))
    val optionsUnsupported = status in setOf(400, 422) && (
        parameter.equals("stream_options", true) || parameter.equals("stream_options.include_usage", true) ||
            parameter.equals("include_usage", true) ||
            (STREAM_USAGE_OPTION.containsMatchIn(detail.orEmpty()) && UNSUPPORTED_OPTION.containsMatchIn(detail.orEmpty()))
        )
    return AiUpstreamException(
        status = status,
        detail = listOfNotNull(detail, upstreamDetail).distinct()
            .mapNotNull { it.safeErrorField(apiKey, if (upstreamDetail != null && upstreamDetail != detail) 500 else 1_000) }
            .joinToString("\n").takeIf(String::isNotBlank),
        gatewayCode = listOfNotNull(code, upstreamError.field("code", "type")).distinct()
            .mapNotNull { it.safeErrorField(apiKey, 100) }.joinToString(" / ").takeIf(String::isNotBlank),
        provider = (metadata.field("provider_name", "provider") ?: error.field("provider") ?: response.field("provider"))
            .safeErrorField(apiKey, 120),
        requestId = (requestId ?: root.field("request_id", "requestId") ?: error.field("request_id") ?: upstream.field("request_id"))
            .safeErrorField(apiKey, 160),
        retryAfter = retryAfter.safeErrorField(apiKey, 80),
        streamUnsupported = unsupported,
        streamOptionsUnsupported = optionsUnsupported,
        reasoningSummaryUnsupported = status in setOf(400, 422) && (
            parameter.equals("reasoning", true) || parameter.equals("reasoning.summary", true) ||
                (REASONING_OPTION.containsMatchIn(detail.orEmpty()) && UNSUPPORTED_OPTION.containsMatchIn(detail.orEmpty()))
            ),
        toolsUnsupported = status in setOf(400, 422) && (
            parameter.equals("tools", true) || parameter.equals("tool_choice", true) ||
                (TOOLS_OPTION.containsMatchIn(detail.orEmpty()) && UNSUPPORTED_OPTION.containsMatchIn(detail.orEmpty()))
            ),
    )
}

private fun JsonObject?.field(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { key -> this?.get(key).errorPrimitive() }

private fun JsonElement?.errorPrimitive(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)

private val STREAM_UNSUPPORTED = Regex(
    """(?i)\bstream(?:ing)?\b.{0,40}\b(?:unsupported|not supported|not allowed)\b|\b(?:unsupported|unknown|unrecognized)\b.{0,35}\bstream(?:ing)?\b""",
)
private val TOOLS_OPTION = Regex("""(?i)\b(?:tools?|tool_choice|function\s*call(?:ing)?)\b""")
private val STREAM_USAGE_OPTION = Regex("""(?i)\b(?:stream_options|include_usage)\b""")
private val REASONING_OPTION = Regex("""(?i)\b(?:reasoning|reasoning_summary)\b""")
private val UNSUPPORTED_OPTION = Regex("""(?i)\b(?:unsupported|unknown|unrecognized|unexpected|invalid|extra|not supported|not allowed|forbidden)\b""")
private val ERROR_AUTHORIZATION = Regex("""(?i)\b(?:Bearer|Basic)\s+[A-Za-z0-9._~+/\-=]+""")
private val ERROR_SECRET_ASSIGNMENT = Regex(
    """(?i)(\b(?:x-api-key|api[_-]?key|access[_-]?token|refresh[_-]?token|client[_-]?secret|authorization)\b["']?\s*[:=]\s*)["']?[^"'\s,;&<>]+["']?""",
)
private val ERROR_SECRET_PREFIX = Regex("""(?i)\b(?:sk|rk)[-_][A-Za-z0-9_-]{8,}\b""")
private val ERROR_URL_CREDENTIALS = Regex("""(?i)(https?://)[^\s/@]+@""")
private val ERROR_QUERY_CREDENTIALS = Regex("""(?i)([?&](?:key|token|signature|sig|x-amz-signature)=)[^&\s"'<>]+""")

private fun String?.safeErrorField(apiKey: String, limit: Int): String? {
    if (this.isNullOrBlank()) return null
    // Redact first so a length limit cannot expose part of a credential.
    val key = apiKey.trim()
    val safe = if (key.isEmpty()) this else replace(key, "[…]")
    return safe.replace(ERROR_AUTHORIZATION, "[…]")
        .replace(ERROR_SECRET_ASSIGNMENT) { "${it.groupValues[1]}[…]" }
        .replace(ERROR_SECRET_PREFIX, "[…]")
        .replace(ERROR_URL_CREDENTIALS) { "${it.groupValues[1]}[…]@" }
        .replace(ERROR_QUERY_CREDENTIALS) { "${it.groupValues[1]}[…]" }
        .filterNot { it.isISOControl() && it != '\n' && it != '\t' || Character.getType(it) == Character.FORMAT.toInt() }
        .trim().take(limit).takeIf(String::isNotEmpty)
}

internal fun aiImportError(messageRes: Int, vararg formatArgs: Any): Nothing =
    throw AiImportException(messageRes, formatArgs.toList())

internal fun aiImportRequire(value: Boolean, messageRes: Int, vararg formatArgs: Any) {
    if (!value) aiImportError(messageRes, *formatArgs)
}
