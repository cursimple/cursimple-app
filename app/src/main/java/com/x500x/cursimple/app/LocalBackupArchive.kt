package com.x500x.cursimple.app

import com.x500x.cursimple.core.data.AppBackupPayload
import com.x500x.cursimple.core.data.AppBackupStores
import com.x500x.cursimple.core.data.memo.MemoTransferDocument
import com.x500x.cursimple.core.data.memo.MemoTransferImage
import com.x500x.cursimple.core.data.PreferencesBackupEntry
import com.x500x.cursimple.core.data.PreferencesBackupValueType
import com.x500x.cursimple.core.kernel.model.MemoDocumentRef
import com.x500x.cursimple.core.kernel.model.MemoImageRef
import com.x500x.cursimple.core.kernel.model.MemoNote
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Local, user-selected backup archive. It deliberately wraps the existing app payload. */
internal object LocalBackupArchive {
    const val MANIFEST_ENTRY = "manifest.json"
    const val PAYLOAD_ENTRY = "app-backup.json"
    const val MEMO_IMAGE_PREFIX = "memo-images/"
    const val MEMO_DOCUMENT_PREFIX = "memo-documents/"
    const val FORMAT_VERSION = 1
    const val MAX_ARCHIVE_BYTES = 96L * 1024 * 1024
    const val MAX_ENTRY_BYTES = 90L * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 64L * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    data class Manifest(
        val formatVersion: Int,
        val payloadVersion: Int,
        val createdAt: Long?,
        val storeNames: List<String>,
        val includesMemoImages: Boolean,
        val includesMemoDocuments: Boolean = false,
    )

    data class Decoded(
        val manifest: Manifest,
        val payload: AppBackupPayload,
    )

    fun encode(
        payload: AppBackupPayload,
        selectedStores: Set<String> = payload.stores.map { it.storeName }.toSet(),
    ): ByteArray {
        require(selectedStores.isNotEmpty()) { "backup_no_stores" }
        require(selectedStores.all { it in payload.stores.map { store -> store.storeName }.toSet() }) {
            "backup_unknown_store"
        }
        val selectedPayload = payload.copy(
            stores = payload.stores.filter { it.storeName in selectedStores },
            memoImages = if (AppBackupStores.MEMOS in selectedStores) payload.memoImages else emptyList(),
            memoDocuments = if (AppBackupStores.MEMOS in selectedStores) payload.memoDocuments else emptyList(),
        )
        val externalImages = selectedPayload.memoImages.mapNotNull { image ->
            runCatching { image.id to image.bytes() }.getOrNull()
        }
        val externalDocuments = selectedPayload.memoDocuments.mapNotNull { document ->
            runCatching { document.id to document.bytes() }.getOrNull()
        }
        val payloadWithoutAttachments = selectedPayload.copy(memoImages = emptyList(), memoDocuments = emptyList())
        val manifest = Manifest(
            formatVersion = FORMAT_VERSION,
            payloadVersion = payloadWithoutAttachments.version,
            createdAt = payloadWithoutAttachments.createdAt,
            storeNames = payloadWithoutAttachments.stores.map { it.storeName },
            includesMemoImages = externalImages.isNotEmpty(),
            includesMemoDocuments = externalDocuments.isNotEmpty(),
        )
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            writeEntry(zip, MANIFEST_ENTRY, json.encodeToString(Manifest.serializer(), manifest).toByteArray())
            writeEntry(
                zip,
                PAYLOAD_ENTRY,
                json.encodeToString(AppBackupPayload.serializer(), payloadWithoutAttachments).toByteArray(),
            )
            externalImages.forEach { (id, bytes) -> writeEntry(zip, "$MEMO_IMAGE_PREFIX$id", bytes) }
            externalDocuments.forEach { (id, bytes) -> writeEntry(zip, "$MEMO_DOCUMENT_PREFIX$id", bytes) }
        }
        return output.toByteArray().also { require(it.size <= MAX_ARCHIVE_BYTES) { "backup_too_large" } }
    }

    fun decode(bytes: ByteArray): Decoded {
        require(bytes.size.toLong() <= MAX_ARCHIVE_BYTES) { "backup_too_large" }
        return ByteArrayInputStream(bytes).use(::decode)
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun decode(input: InputStream): Decoded {
        var manifest: Manifest? = null
        var payload: AppBackupPayload? = null
        val decodedImages = linkedMapOf<String, MemoTransferImage>()
        val decodedDocuments = linkedMapOf<String, MemoTransferDocument>()
        val archive = LimitedBackupInput(input, MAX_ARCHIVE_BYTES, "backup_too_large")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        ZipInputStream(archive).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val limit = if (entry.name == MANIFEST_ENTRY) MAX_MANIFEST_BYTES else MAX_ENTRY_BYTES
                val content = LimitedBackupInput(zip, limit, "backup_entry_too_large")
                when {
                    entry.name == MANIFEST_ENTRY -> {
                        require(manifest == null) { "backup_duplicate_entry" }
                        manifest = json.decodeFromStream(Manifest.serializer(), content)
                        require(manifest.formatVersion == FORMAT_VERSION) { "backup_format_too_new" }
                    }
                    entry.name == PAYLOAD_ENTRY -> {
                        require(payload == null) { "backup_duplicate_entry" }
                        payload = json.decodeFromStream(AppBackupPayload.serializer(), content)
                    }
                    entry.name.startsWith(MEMO_IMAGE_PREFIX) -> {
                        val id = entry.name.removePrefix(MEMO_IMAGE_PREFIX)
                        if (id.isNotBlank()) {
                            val bytes = content.readBytes()
                            runCatching { MemoTransferImage.from(bytes) }
                                .getOrNull()
                                ?.takeIf { it.id == id }
                                ?.let { decodedImages[id] = it }
                        }
                    }
                    entry.name.startsWith(MEMO_DOCUMENT_PREFIX) -> {
                        val id = entry.name.removePrefix(MEMO_DOCUMENT_PREFIX)
                        if (id.isNotBlank()) {
                            val bytes = content.readBytes()
                            runCatching { MemoTransferDocument.from(bytes) }
                                .getOrNull()
                                ?.takeIf { it.id == id }
                                ?.let { decodedDocuments[id] = it }
                        }
                    }
                    else -> error("backup_unexpected_entry")
                }
                content.drain(buffer)
                zip.closeEntry()
            }
            // ZipInputStream can stop at the central directory with input still unread.
            archive.drain(buffer)
        }
        val verifiedManifest = checkNotNull(manifest) { "backup_manifest_missing" }
        val verifiedPayload = checkNotNull(payload) { "backup_payload_missing" }
        val payloadWithAttachments = verifiedPayload.copy(
            memoImages = (verifiedPayload.memoImages.mapNotNull { image ->
                runCatching { image.bytes() }.getOrNull()?.let { image }
            } + decodedImages.values).distinctBy { it.id },
            memoDocuments = (verifiedPayload.memoDocuments.mapNotNull { document ->
                runCatching { document.bytes() }.getOrNull()?.let { document }
            } + decodedDocuments.values).distinctBy { it.id },
        ).removeMissingMemoReferences()
        require(verifiedManifest.payloadVersion == payloadWithAttachments.version) { "backup_manifest_mismatch" }
        require(verifiedManifest.storeNames == verifiedPayload.stores.map { it.storeName }) { "backup_manifest_mismatch" }
        // Attachment entries are optional. Invalid image or document files were skipped above.
        require(verifiedManifest.includesMemoDocuments == payloadWithAttachments.memoDocuments.isNotEmpty() ||
            !verifiedManifest.includesMemoDocuments) { "backup_manifest_mismatch" }
        require(payloadWithAttachments.stores.isNotEmpty()) { "backup_no_stores" }
        require(payloadWithAttachments.stores.all { it.storeName in AppBackupStores.ALL }) { "backup_unknown_store" }
        return Decoded(verifiedManifest, payloadWithAttachments)
    }

    private fun AppBackupPayload.removeMissingMemoReferences(): AppBackupPayload {
        val memoStore = stores.firstOrNull { it.storeName == AppBackupStores.MEMOS } ?: return this
        val validImages = memoImages.map { it.id }.toSet()
        val validDocuments = memoDocuments.map { it.id }.toSet()
        val entries = memoStore.entries.map { entry ->
            val raw = entry.stringValue
            if (entry.name != "memo_notes_json" || raw == null) return@map entry
            val notes = runCatching {
                json.decodeFromString(ListSerializer(MemoNote.serializer()), raw)
            }.getOrNull() ?: return@map entry
            val cleaned = notes.map { note ->
                val body = note.body.lineSequence().filter { line ->
                    MemoImageRef.parse(line)?.id?.let { it in validImages } ?:
                        MemoDocumentRef.parse(line)?.id?.let { it in validDocuments } ?: true
                }.joinToString("\\n")
                note.copy(body = body)
            }
            entry.copy(
                type = PreferencesBackupValueType.String,
                stringValue = json.encodeToString(ListSerializer(MemoNote.serializer()), cleaned),
            )
        }
        return copy(stores = stores.map { if (it.storeName == AppBackupStores.MEMOS) it.copy(entries = entries) else it })
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        require(bytes.size.toLong() <= MAX_ENTRY_BYTES) { "backup_entry_too_large" }
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private class LimitedBackupInput(
        private val input: InputStream,
        private var remaining: Long,
        private val error: String,
    ) : InputStream() {
        override fun read(): Int = input.read().also {
            if (it >= 0) consume(1)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            input.read(buffer, offset, minOf(length.toLong(), remaining + 1).toInt()).also {
                if (it > 0) consume(it)
            }

        fun drain(buffer: ByteArray) {
            while (read(buffer) >= 0) {
                // Count trailing bytes without keeping them.
            }
        }

        private fun consume(count: Int) {
            remaining -= count
            require(remaining >= 0) { error }
        }
    }
}
