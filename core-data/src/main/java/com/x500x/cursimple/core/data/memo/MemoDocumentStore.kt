package com.x500x.cursimple.core.data.memo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.x500x.cursimple.core.kernel.model.MemoDocumentRef
import com.x500x.cursimple.core.kernel.model.MemoImageRef
import com.x500x.cursimple.core.kernel.model.MemoNote
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

@Serializable
data class MemoTransferDocument(val id: String, val data: String) {
    fun bytes(): ByteArray {
        require(MemoImageRef.validId(id) && data.length <= MAX_BYTES * 4 / 3 + 4)
        return Base64.Default.decode(data).also { bytes ->
            require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES && MemoTransferImage.imageId(bytes) == id)
        }
    }

    companion object {
        const val MAX_BYTES = 32 * 1024 * 1024

        fun from(bytes: ByteArray): MemoTransferDocument {
            require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
            return MemoTransferDocument(MemoTransferImage.imageId(bytes), Base64.Default.encode(bytes))
        }
    }
}

/** Content-addressed copies survive a document provider moving or removing the source. */
class MemoDocumentStore(context: Context) {
    private companion object {
        const val MAX_DOCUMENT_BYTES = 16 * 1024 * 1024
    }

    private val app = context.applicationContext
    private val root = File(app.filesDir, "memo-documents")

    fun file(id: String): File? = if (MemoImageRef.validId(id)) target(id).takeIf(File::isFile) else null

    suspend fun importDocument(uri: Uri): MemoDocumentRef = withContext(Dispatchers.IO) {
        val resolver = app.contentResolver
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        val name = requireNotNull(MemoDocumentRef.safeName(displayName ?: uri.lastPathSegment.orEmpty()))
        val mime = MemoDocumentRef.mimeFor(name).orEmpty()
        val sizeLimit = if (mime.startsWith("audio/") || mime.startsWith("video/")) {
            MemoTransferDocument.MAX_BYTES
        } else {
            MAX_DOCUMENT_BYTES
        }
        check(root.isDirectory || root.mkdirs())
        val temp = File.createTempFile("document-", ".tmp", root)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0
            requireNotNull(resolver.openInputStream(uri)).use { input ->
                temp.outputStream().buffered().use { out ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= sizeLimit) { "note_document_too_large" }
                        digest.update(buffer, 0, count)
                        out.write(buffer, 0, count)
                    }
                }
            }
            require(size > 0)
            if (mime == "application/pdf") {
                val header = ByteArray(5)
                require(temp.inputStream().use { it.read(header) } == header.size &&
                    header.contentEquals("%PDF-".toByteArray(Charsets.US_ASCII)))
            }
            val id = digest.digest().joinToString("") { "%02x".format(it) }
            ensureActive()
            publish(temp, id)
            MemoDocumentRef(id, name)
        } finally {
            temp.delete()
        }
    }

    fun exportDocuments(notes: List<MemoNote>, maxBytes: Int): List<MemoTransferDocument> {
        var total = 0L
        return notes.flatMap { MemoDocumentRef.ids(it.body) }.distinct().map { id ->
            val source = requireNotNull(file(id)) { "note_document_missing" }
            val length = source.length()
            total += length
            require(length in 1..MemoTransferDocument.MAX_BYTES.toLong() && total <= maxBytes) {
                "note_document_too_large"
            }
            MemoTransferDocument.from(source.readBytes()).also { require(it.id == id) }
        }
    }

    fun install(documents: List<MemoTransferDocument>) {
        if (documents.isEmpty()) return
        check(root.isDirectory || root.mkdirs())
        documents.forEach { document ->
            val bytes = document.bytes()
            if (file(document.id) == null) {
                val temp = File.createTempFile("document-", ".tmp", root)
                try {
                    temp.writeBytes(bytes)
                    publish(temp, document.id)
                } finally {
                    temp.delete()
                }
            }
        }
    }

    private fun target(id: String) = File(root, "$id.attachment")

    private fun publish(temp: File, id: String) {
        val destination = target(id)
        check(destination.isFile || temp.renameTo(destination) || destination.isFile)
    }
}
