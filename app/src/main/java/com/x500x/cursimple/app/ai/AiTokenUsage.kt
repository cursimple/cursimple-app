package com.x500x.cursimple.app.ai

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.Serializable

@Serializable
internal data class AiTokenUsage(val input: Long?, val output: Long?, val reportedTotal: Long?) {
    val total: Long? get() = reportedTotal ?: if (input != null && output != null && input <= Long.MAX_VALUE - output) {
        input + output
    } else null
}

internal data class AiTextResponse(
    val text: String,
    val usage: AiTokenUsage? = null,
    val reasoning: String = "",
    val toolCalls: List<AiPendingToolCall> = emptyList(),
)

internal fun JsonObject.aiTokenUsage(): AiTokenUsage? {
    val usage = this["usage"] as? JsonObject ?: return null
    fun count(key: String) = (usage[key] as? JsonPrimitive)?.longOrNull?.takeIf { it >= 0 }
    val input = count("input_tokens") ?: count("prompt_tokens")
    val output = count("output_tokens") ?: count("completion_tokens")
    val total = count("total_tokens")
    return AiTokenUsage(input, output, total).takeIf { input != null || output != null || total != null }
}

internal fun AiTokenUsage?.updatedWith(new: AiTokenUsage?): AiTokenUsage? = when {
    this == null -> new
    new == null -> this
    else -> AiTokenUsage(new.input ?: input, new.output ?: output, new.reportedTotal ?: reportedTotal)
}

internal fun AiTokenUsage?.plusRound(next: AiTokenUsage?): AiTokenUsage? {
    if (this == null) return next
    if (next == null) return this
    fun sum(first: Long?, second: Long?): Long? =
        if (first != null && second != null && first <= Long.MAX_VALUE - second) first + second else null
    return AiTokenUsage(sum(input, next.input), sum(output, next.output), sum(total, next.total))
}
