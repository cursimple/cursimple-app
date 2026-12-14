package com.x500x.cursimple.feature.schedule

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.hwpf.extractor.WordExtractor
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.ZipFile

private const val DOCX_MAIN = "word/document.xml"
private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val WORD_STRICT_NS = "http://purl.oclc.org/ooxml/wordprocessingml/main"
private const val MAX_XML_BYTES = 8 * 1024 * 1024
private const val MAX_TEXT_CHARS = 300_000

/** Extract plain text from a legacy binary Word (.doc) stream for in-app preview or AI import. */
fun extractLegacyWordDocText(source: InputStream): String =
    WordExtractor(source).use { word -> word.text.orEmpty() }

private sealed interface MemoDocumentBlock {
    data class Text(val value: String, val heading: Boolean = false) : MemoDocumentBlock
    data class Picture(val entry: String) : MemoDocumentBlock
}

private data class MemoDocumentContent(val blocks: List<MemoDocumentBlock>, val truncated: Boolean)

@Composable
internal fun MemoDocumentPreview(
    file: File,
    name: String,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Boolean,
) {
    MemoAttachmentPreview(name, onDismiss) {
        var retry by remember(file, name) { mutableIntStateOf(0) }
        val current by produceState<Result<MemoDocumentContent>?>(null, file, name, retry) {
            value = null
            value = try {
                Result.success(withContext(Dispatchers.IO) {
                    when (name.substringAfterLast('.').lowercase()) {
                        "docx" -> readDocx(file)
                        "doc" -> textPreview(file.inputStream().use(::extractLegacyWordDocText))
                        else -> readPlainText(file)
                    }
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
        val document = current?.getOrNull()
        when {
            current == null -> CircularProgressIndicator()
            document == null -> MemoAttachmentPreviewError(R.string.memo_attachment_preview_error, { retry++ }, onOpenExternal)
            document.blocks.isEmpty() -> MemoAttachmentPreviewError(R.string.memo_attachment_preview_empty, { retry++ }, onOpenExternal)
            else -> SelectionContainer {
                LazyColumn(
                    Modifier.fillMaxWidth().fillMaxHeight().testTag("memo-document-preview"),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(document.blocks) { block ->
                        when (block) {
                            is MemoDocumentBlock.Text -> Text(block.value,
                                style = if (block.heading) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                            is MemoDocumentBlock.Picture -> MemoDocxPicture(file, block.entry)
                        }
                    }
                    if (document.truncated || name.endsWith(".doc", ignoreCase = true) || name.endsWith(".docx", ignoreCase = true)) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (document.truncated) Text(stringResource(R.string.memo_attachment_text_limit))
                                var failed by remember { mutableStateOf(false) }
                                AppOutlinedButton(onClick = { failed = !onOpenExternal() }) {
                                    Text(stringResource(R.string.memo_attachment_open_external))
                                }
                                if (failed) Text(stringResource(R.string.memo_document_open_failed))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoDocxPicture(file: File, entry: String) {
    val result by produceState<Result<Bitmap>?>(null, file, entry) {
        value = withContext(Dispatchers.IO) { runCatching { decodeDocxPicture(file, entry) } }
    }
    val picture = result?.getOrNull()
    when {
        picture != null -> Image(picture.asImageBitmap(), stringResource(R.string.memo_attachment_word_picture),
            Modifier.fillMaxWidth().heightIn(max = 420.dp).testTag("memo-word-picture"))
        result == null -> CircularProgressIndicator()
        else -> Text(stringResource(R.string.memo_attachment_picture_unavailable), style = MaterialTheme.typography.bodySmall)
    }
}

private fun decodeDocxPicture(file: File, name: String): Bitmap {
    return ZipFile(file).use { zip ->
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        zip.withEntry(name, MAX_XML_BYTES) { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (options.outWidth / options.inSampleSize > 1600 || options.outHeight / options.inSampleSize > 1600) {
            options.inSampleSize *= 2
        }
        requireNotNull(zip.withEntry(name, MAX_XML_BYTES) { BitmapFactory.decodeStream(it, null, options) })
    }
}

private fun readDocx(file: File): MemoDocumentContent = ZipFile(file).use { zip ->
    val pictures = readPictureRelationships(zip)
    val blocks = mutableListOf<MemoDocumentBlock>()
    val paragraph = StringBuilder()
    var bodyDepth = 0
    var paragraphDepth = 0
    var textDepth = 0
    var heading = false
    var textSize = 0
    var truncated = false
    fun flushParagraph() {
        if (paragraph.isNotBlank()) blocks += MemoDocumentBlock.Text(paragraph.toString(), heading)
        paragraph.clear()
    }
    val found = zip.withEntry(DOCX_MAIN, MAX_XML_BYTES) { input ->
        val xml = previewXml(input)
        while (xml.nextToken() != XmlPullParser.END_DOCUMENT) {
            require(xml.eventType != XmlPullParser.DOCDECL)
            require(xml.depth <= 128)
            when (xml.eventType) {
                XmlPullParser.START_TAG -> {
                    if (xml.isWordElement()) {
                        when (xml.name) {
                            "body" -> bodyDepth = xml.depth
                            "p" -> if (bodyDepth != 0 && paragraphDepth == 0) {
                                paragraphDepth = xml.depth
                                heading = false
                            }
                            "pStyle" -> if (paragraphDepth != 0) {
                                heading = (0 until xml.attributeCount).any { i ->
                                    xml.getAttributeName(i) == "val" &&
                                        (xml.getAttributeValue(i).startsWith("Heading") || xml.getAttributeValue(i) == "Title")
                                }
                            }
                            "t" -> if (paragraphDepth != 0) textDepth = xml.depth
                            "tab" -> if (paragraphDepth != 0) paragraph.append('\t')
                            "br", "cr" -> if (paragraphDepth != 0) paragraph.append('\n')
                        }
                    }
                    if (paragraphDepth != 0 && (xml.name == "blip" || xml.name == "imagedata")) {
                        val id = (0 until xml.attributeCount).firstNotNullOfOrNull { i ->
                            val local = xml.getAttributeName(i)
                            xml.getAttributeValue(i).takeIf { (local == "embed" || local == "id") && it in pictures }
                        }
                        if (id != null) {
                            flushParagraph()
                            blocks += MemoDocumentBlock.Picture(pictures.getValue(id))
                        }
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> if (textDepth != 0) {
                    val text = xml.text.orEmpty()
                    paragraph.append(text.take((MAX_TEXT_CHARS - textSize).coerceAtLeast(0)))
                    textSize += text.length
                }
                XmlPullParser.END_TAG -> when (xml.depth) {
                    textDepth -> textDepth = 0
                    paragraphDepth -> {
                        flushParagraph()
                        paragraphDepth = 0
                    }
                    bodyDepth -> bodyDepth = 0
                }
            }
            if (textSize >= MAX_TEXT_CHARS || blocks.size >= 2500) {
                flushParagraph()
                truncated = true
                break
            }
        }
        true
    }
    require(found == true)
    MemoDocumentContent(blocks, truncated)
}

private fun XmlPullParser.isWordElement(): Boolean = namespace == WORD_NS || namespace == WORD_STRICT_NS

private fun readPictureRelationships(zip: ZipFile): Map<String, String> =
    zip.withEntry("word/_rels/document.xml.rels", 256 * 1024) { source ->
        buildMap {
            val xml = previewXml(source)
            while (xml.nextToken() != XmlPullParser.END_DOCUMENT) {
                require(xml.eventType != XmlPullParser.DOCDECL)
                if (xml.eventType != XmlPullParser.START_TAG || xml.name != "Relationship") continue
                val id = xml.getAttributeValue(null, "Id") ?: continue
                val target = xml.getAttributeValue(null, "Target") ?: continue
                if (xml.getAttributeValue(null, "TargetMode").equals("External", ignoreCase = true)) continue
                if (xml.getAttributeValue(null, "Type")?.endsWith("/image") != true) continue
                val entry = if (target.startsWith('/')) target.drop(1) else "word/$target"
                if (entry.startsWith("word/media/") && entry.split('/').none { it == ".." }) put(id, entry)
            }
        }
    }.orEmpty()

private fun previewXml(input: InputStream): XmlPullParser = Xml.newPullParser().apply {
    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    setInput(input, null)
}

/** Check the advertised size and cap the actual inflated stream. */
private fun <T> ZipFile.withEntry(name: String, limit: Int, read: (InputStream) -> T): T? {
    val entry = getEntry(name) ?: return null
    require(!entry.isDirectory && entry.size in 0..limit.toLong())
    return getInputStream(entry).use { source ->
        read(object : FilterInputStream(source) {
            private var bytes = 0
            override fun read(): Int = super.read().also { if (it >= 0) count(1) }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                super.read(buffer, offset, length).also { if (it > 0) count(it) }
            private fun count(read: Int) {
                bytes += read
                require(bytes <= limit)
            }
        })
    }
}

private fun readPlainText(file: File): MemoDocumentContent = PushbackInputStream(file.inputStream(), 3).use { source ->
    val signature = ByteArray(3)
    val size = source.read(signature)
    val charset = when {
        size >= 2 && signature[0] == 0xFF.toByte() && signature[1] == 0xFE.toByte() -> Charsets.UTF_16LE
        size >= 2 && signature[0] == 0xFE.toByte() && signature[1] == 0xFF.toByte() -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    val bom = when {
        charset != Charsets.UTF_8 -> 2
        size == 3 && signature.contentEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) -> 3
        else -> 0
    }
    if (size > bom) source.unread(signature, bom, size - bom)
    source.reader(charset).buffered().use { reader ->
        val text = StringBuilder()
        val buffer = CharArray(DEFAULT_BUFFER_SIZE)
        while (text.length <= MAX_TEXT_CHARS) {
            val count = reader.read(buffer, 0, minOf(buffer.size, MAX_TEXT_CHARS + 1 - text.length))
            if (count < 0) break
            text.append(buffer, 0, count)
        }
        textPreview(text.toString())
    }
}

private fun textPreview(raw: String): MemoDocumentContent {
    val lines = raw.take(MAX_TEXT_CHARS).lines()
    val blocks = lines.chunked(24).mapNotNull { linesInBlock ->
        linesInBlock.joinToString("\n").takeUnless(String::isBlank)?.let { MemoDocumentBlock.Text(it) }
    }
    return MemoDocumentContent(blocks, raw.length > MAX_TEXT_CHARS)
}
