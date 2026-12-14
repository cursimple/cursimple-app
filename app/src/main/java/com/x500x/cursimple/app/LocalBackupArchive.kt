package com.x500x.cursimple.app

import com.x500x.cursimple.core.data.AppBackupPayload
import com.x500x.cursimple.core.data.AppBackupStores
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
        val manifest = Manifest(
            formatVersion = FORMAT_VERSION,
            payloadVersion = selectedPayload.version,
            createdAt = selectedPayload.createdAt,
            storeNames = selectedPayload.stores.map { it.storeName },
            includesMemoImages = selectedPayload.memoImages.isNotEmpty(),
            includesMemoDocuments = selectedPayload.memoDocuments.isNotEmpty(),
        )
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            writeEntry(zip, MANIFEST_ENTRY, json.encodeToString(Manifest.serializer(), manifest).toByteArray())
            writeEntry(
                zip,
                PAYLOAD_ENTRY,
                json.encodeToString(AppBackupPayload.serializer(), selectedPayload).toByteArray(),
            )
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
        val archive = LimitedBackupInput(input, MAX_ARCHIVE_BYTES, "backup_too_large")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        ZipInputStream(archive).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val limit = if (entry.name == MANIFEST_ENTRY) MAX_MANIFEST_BYTES else MAX_ENTRY_BYTES
                val content = LimitedBackupInput(zip, limit, "backup_entry_too_large")
                when (entry.name) {
                    MANIFEST_ENTRY -> {
                        require(manifest == null) { "backup_duplicate_entry" }
                        manifest = json.decodeFromStream(Manifest.serializer(), content)
                        require(manifest.formatVersion == FORMAT_VERSION) { "backup_format_too_new" }
                    }
                    PAYLOAD_ENTRY -> {
                        require(payload == null) { "backup_duplicate_entry" }
                        payload = json.decodeFromStream(AppBackupPayload.serializer(), content)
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
        require(verifiedManifest.payloadVersion == verifiedPayload.version) { "backup_manifest_mismatch" }
        require(verifiedManifest.storeNames == verifiedPayload.stores.map { it.storeName }) { "backup_manifest_mismatch" }
        require(verifiedManifest.includesMemoImages == verifiedPayload.memoImages.isNotEmpty()) { "backup_manifest_mismatch" }
        require(verifiedManifest.includesMemoDocuments == verifiedPayload.memoDocuments.isNotEmpty()) { "backup_manifest_mismatch" }
        require(verifiedPayload.stores.isNotEmpty()) { "backup_no_stores" }
        require(verifiedPayload.stores.all { it.storeName in AppBackupStores.ALL }) { "backup_unknown_store" }
        return Decoded(verifiedManifest, verifiedPayload)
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
