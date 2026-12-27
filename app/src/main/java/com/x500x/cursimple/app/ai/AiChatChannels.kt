package com.x500x.cursimple.app.ai

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.x500x.cursimple.core.data.DeviceCredentials
import kotlinx.coroutines.CancellationException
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

internal class AiChatChannels(private val store: AiChatChannelStore) {
    var preferences by mutableStateOf(AiChatChannelPreferences())
        private set
    var busy by mutableStateOf(true)
        private set
    var loadFailed by mutableStateOf(false)
        private set
    private var unsaved by mutableStateOf<AiChatChannelPreferences?>(null)
    val saveFailed get() = unsaved != null

    suspend fun load() {
        busy = true
        try {
            preferences = store.read()
            loadFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Never silently switch the recipient of a draft when the selected channel is unreadable.
            loadFailed = true
        } finally {
            busy = false
        }
    }

    suspend fun save(value: AiChatChannelPreferences) {
        if (busy || loadFailed) return
        busy = true
        try {
            store.write(value)
            preferences = value
            unsaved = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            unsaved = value
        } finally {
            busy = false
        }
    }

    suspend fun retry() {
        if (busy) return
        unsaved?.let { save(it) } ?: load()
    }
}

internal class AiChatChannelStore(private val path: File) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "ai-chat-channels.json"))

    private val file = AtomicFile(path)
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(): AiChatChannelPreferences = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!path.exists() && !File(path.path + ".bak").exists()) return@synchronized AiChatChannelPreferences()
            val bytes = file.readFully()
            val legacy = bytes.firstOrNull() == '{'.code.toByte()
            val decoded = if (legacy) bytes else DeviceCredentials.open(PURPOSE, bytes)
            val result = json.decodeFromString<AiChatChannelPreferences>(decoded.decodeToString())
            check(result.activeId == null || result.channels.any { it.id == result.activeId })
            if (legacy) persist(bytes)
            result
        }
    }

    suspend fun write(value: AiChatChannelPreferences) = withContext(Dispatchers.IO) {
        synchronized(lock) { persist(json.encodeToString(value).encodeToByteArray()) }
    }

    private fun persist(data: ByteArray) {
        val encrypted = DeviceCredentials.seal(PURPOSE, data)
        val output = file.startWrite()
        try {
            output.write(encrypted)
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
    }

    private companion object {
        const val PURPOSE = "ai-chat-channels"
        val lock = Any()
    }
}
