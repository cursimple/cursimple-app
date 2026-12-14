package com.x500x.cursimple.app.ai

import androidx.annotation.StringRes
import com.x500x.cursimple.R
import java.net.URI

internal enum class AiImportPreset(
    @param:StringRes val labelRes: Int,
    val endpoint: String,
    val model: String,
) {
    DeepSeek(R.string.settings_ai_provider_deepseek, "https://api.deepseek.com/chat/completions", "deepseek-flash"),
    Qwen(R.string.settings_ai_provider_qwen, "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions", "qwen3-vl-plus"),
    Zhipu(R.string.settings_ai_provider_zhipu, "https://open.bigmodel.cn/api/paas/v4/chat/completions", "glm-4.6v-flash"),
    OpenAi(R.string.settings_ai_provider_openai, "https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
    ;

    val origin: AiEndpointOrigin = AiEndpointOrigin.from(URI(endpoint))

    companion object {
        val default: AiImportPreset = DeepSeek

        fun forEndpoint(endpoint: URI): AiImportPreset? {
            val origin = AiEndpointOrigin.from(endpoint)
            return entries.firstOrNull { it.origin == origin }
        }
    }
}

internal data class AiEndpointOrigin(val host: String, val port: Int) {
    companion object {
        fun from(endpoint: URI): AiEndpointOrigin =
            AiEndpointOrigin(endpoint.host.lowercase(), if (endpoint.port == -1) 443 else endpoint.port)
    }
}

internal fun aiEndpointOrNull(value: String): URI? {
    if (value.isBlank()) return null
    return try {
        URI(normalizeAiEndpoint(value))
    } catch (_: AiImportException) {
        null
    }
}
