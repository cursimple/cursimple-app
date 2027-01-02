package com.x500x.cursimple.app.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
internal data class AiImportReceipt(
    val termId: String,
    val termName: String,
    val courses: List<CourseItem>,
    val savedAt: Long = System.currentTimeMillis(),
) {
    fun preview() = AiChatPreviewRequest(courses, alreadyAppended = true, termId = termId)
}

@Serializable
internal data class AiChatRecord(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val pinned: Boolean = false,
    val unread: Boolean = false,
    val updated: Long = System.currentTimeMillis(),
    val opened: Long = updated,
    val turns: List<AiScheduleTurn> = emptyList(),
    val draft: String = "",
    val attachment: String? = null,
    val editing: Long? = null,
    val beforeEdit: Pair<String, String?>? = null,
    val selection: Set<String> = emptySet(),
    val newTerm: Boolean = false,
    val answers: Set<String> = emptySet(),
    val imports: List<AiImportReceipt> = emptyList(),
    val extraAttachments: List<String> = emptyList(),
    val beforeEditExtras: List<String> = emptyList(),
    val replyTo: Long? = null,
    val reviewId: Long? = null,
    val pausedBatch: List<AiAttachmentPosition> = emptyList(),
    val otherSelections: Map<Long, Set<String>> = emptyMap(),
    val otherNewTerms: Set<Long> = emptySet(),
) {
    val attachmentKeys get() = if (attachment == null) extraAttachments else listOf(attachment) + extraAttachments
    val hasContent get() = turns.isNotEmpty() || imports.isNotEmpty() || draft.isNotBlank() ||
        attachment != null || extraAttachments.isNotEmpty() || name.isNotBlank() || pinned
    val files: Set<String> get() = buildSet {
        turns.mapNotNullTo(this) { it.sourceKey }
        attachment?.let(::add)
        addAll(extraAttachments)
        addAll(beforeEditExtras)
        beforeEdit?.second?.let(::add)
    }
}

internal class AiChatStore(private val root: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val secret by lazy {
        synchronized(keyLock) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(alias, null) as? SecretKey)
                ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                    init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
                }.generateKey()
        }
    }

    private fun directory(id: String) = File(root, UUID.fromString(id).toString())
    private fun attachment(id: String, key: String) = File(directory(id), UUID.fromString(key).toString())

    suspend fun read(only: Set<String>? = null): Map<String, AiChatRecord?> = withContext(Dispatchers.IO) {
        if (!root.exists()) return@withContext emptyMap()
        val directories = only?.map(::directory) ?: checkNotNull(root.listFiles()).asList()
        val records = mutableMapOf<String, AiChatRecord?>()
        for (directory in directories) {
            ensureActive()
            if (!directory.isDirectory) continue
            val file = File(directory, "chat")
            if (!file.exists() && !File(directory, "chat.bak").exists()) continue
            val id = directory.name
            if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id) continue
            records[id] = try {
                json.decodeFromString<AiChatRecord>(decrypt(file)).also { check(it.id == id) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        records
    }

    suspend fun image(id: String, key: String, preview: Boolean): PreparedAiScheduleImage = withContext(Dispatchers.IO) {
        val image = json.decodeFromString<PreparedAiScheduleImage>(decrypt(attachment(id, key)))
        check(image.key == key)
        if (preview) image.withPreview() else image
    }

    suspend fun save(
        record: AiChatRecord,
        images: List<PreparedAiScheduleImage>,
        previous: AiChatRecord? = null,
    ) = withContext(Dispatchers.IO) {
        val directory = directory(record.id)
        check(directory.isDirectory || directory.mkdirs())
        val chat = File(directory, "chat")
        if (images.isEmpty() && previous?.id == record.id && previous.turns === record.turns &&
            previous.attachment == record.attachment && previous.extraAttachments == record.extraAttachments &&
            previous.beforeEdit?.second == record.beforeEdit?.second && previous.beforeEditExtras == record.beforeEditExtras
        ) {
            encrypt(chat, json.encodeToString(record))
            return@withContext
        }
        val files = record.files
        images.forEach { image ->
            if (image.key !in files) return@forEach
            val file = attachment(record.id, image.key)
            if (!file.exists()) encrypt(file, json.encodeToString(image))
        }
        check(files.all { attachment(record.id, it).isFile })
        encrypt(chat, json.encodeToString(record))
        checkNotNull(directory.listFiles()).filter { it.name != "chat" && it.name !in files }.forEach {
            check(it.delete())
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        check(directory(id).deleteRecursively())
    }

    private fun decrypt(file: File): String {
        val bytes = AtomicFile(file).readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(file.relativeTo(root).path.encodeToByteArray())
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }

    private fun encrypt(file: File, text: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        cipher.updateAAD(file.relativeTo(root).path.encodeToByteArray())
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(cipher.doFinal(text.encodeToByteArray()))
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
    }

    private companion object {
        const val alias = "cursimple_chats_v1"
        val keyLock = Any()
    }
}
