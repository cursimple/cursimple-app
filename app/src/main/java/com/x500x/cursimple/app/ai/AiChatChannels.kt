package com.x500x.cursimple.app.ai

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
internal data class AiChatChannel(
    val id: String,
    val name: String,
    val config: AiImportConfig,
)

@Serializable
internal data class AiChatChannelPreferences(
    val channels: List<AiChatChannel> = emptyList(),
    val activeId: String? = null,
    val defaultModel: String? = null,
    val defaultEndpoint: String? = null,
)

internal class AiChatChannelStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "ai-chat-channels.json"))
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(): AiChatChannelPreferences = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!file.baseFile.exists()) AiChatChannelPreferences()
            else json.decodeFromString<AiChatChannelPreferences>(file.readFully().decodeToString())
        }
    }

    suspend fun write(value: AiChatChannelPreferences) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val output = file.startWrite()
            try {
                output.write(json.encodeToString(value).encodeToByteArray())
                file.finishWrite(output)
            } catch (failure: Exception) {
                file.failWrite(output)
                throw failure
            }
        }
    }

    private companion object {
        val lock = Any()
    }
}
