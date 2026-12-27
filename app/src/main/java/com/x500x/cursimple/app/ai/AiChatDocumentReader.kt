package com.x500x.cursimple.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.schedule.extractLegacyWordDocText
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory

private const val MAX_AI_DOC_BYTES = 15L * 1024 * 1024
private const val MAX_AI_DOC_XML_BYTES = 6 * 1024 * 1024
private const val MAX_OFFICE_EXPANDED_BYTES = 24L * 1024 * 1024
private const val MAX_OFFICE_PAGES = 512
private const val MAX_AI_DOC_CHARS = 24_000
private const val MAX_AI_PDF_PAGES = 3
private const val MAX_AI_PDF_SIDE = 1600

/**
 * Prepare a user-selected document (.docx, .doc, .pptx, .xlsx, .pdf, .txt, .csv, .md, .ics, .html)
 * into a [PreparedAiScheduleImage] attachment so the AI conversation can read it directly.
 */
internal fun prepareAiDocument(context: Context, uri: Uri): PreparedAiScheduleImage {
    val fileName = queryDocumentName(context, uri)
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val kind = resolveDocumentKind(ext, mime)
    val source = context.contentResolver.openInputStream(uri) ?: aiImportError(R.string.ai_error_document_read)
    val extracted = LimitedInput(source, MAX_AI_DOC_BYTES).use { input ->
        when (kind) {
            AiDocumentKind.Doc -> ExtractedDocumentText(extractLegacyWordDocText(input), truncated = false)
            AiDocumentKind.Html -> ExtractedDocumentText(stripHtmlToText(input.bufferedReader().readText()), truncated = false)
            AiDocumentKind.Text -> ExtractedDocumentText(input.bufferedReader().readText(), truncated = false)
            else -> {
                val file = File.createTempFile("ai-import-", ".tmp", context.cacheDir)
                try {
                    file.outputStream().use { input.copyTo(it) }
                    if (kind == AiDocumentKind.Pdf) return renderPdfForAi(file, fileName)
                    ZipFile(file).use { extractOfficeDocument(it, kind) }
                } finally {
                    file.delete()
                }
            }
        }
    }
    val normalized = normalizeExtractedDocument(extracted)
    aiImportRequire(normalized.text.isNotBlank(), R.string.ai_error_document_empty)
    return PreparedAiScheduleImage(
        dataUrl = "",
        preview = null,
        documentName = fileName,
        documentFormat = kind.badge,
        documentText = normalized.text,
        documentTruncated = normalized.truncated,
    )
}

internal enum class AiDocumentKind(val badge: String) {
    Docx("DOCX"),
    Doc("DOC"),
    Pptx("PPTX"),
    Xlsx("XLSX"),
    Pdf("PDF"),
    Html("HTML"),
    Text("TXT"),
}

internal fun resolveDocumentKind(ext: String, mime: String): AiDocumentKind = when {
    ext == "docx" || mime.contains("wordprocessingml") -> AiDocumentKind.Docx
    ext == "doc" || mime == "application/msword" -> AiDocumentKind.Doc
    ext == "pptx" || mime.contains("presentationml") -> AiDocumentKind.Pptx
    ext == "xlsx" || mime.contains("spreadsheetml") -> AiDocumentKind.Xlsx
    ext == "pdf" || mime == "application/pdf" -> AiDocumentKind.Pdf
    ext == "html" || ext == "htm" || mime == "text/html" -> AiDocumentKind.Html
    ext in setOf("txt", "csv", "tsv", "md", "markdown", "json", "ics", "xml") ||
        mime.startsWith("text/") || mime == "application/json" -> AiDocumentKind.Text
    else -> aiImportError(R.string.ai_error_document_unsupported)
}

private fun queryDocumentName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "document"
}

private class LimitedInput(source: InputStream, private var remaining: Long) : FilterInputStream(source) {
    override fun read(): Int = super.read().also { if (it >= 0) consume(1) }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        super.read(buffer, offset, length).also { if (it > 0) consume(it) }

    private fun consume(size: Int) {
        remaining -= size
        aiImportRequire(remaining >= 0, R.string.ai_error_document_too_large)
    }
}

private fun renderPdfForAi(file: File, fileName: String): PreparedAiScheduleImage {
    val descriptor = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    return descriptor.use { source ->
        PdfRenderer(source).use { renderer ->
            aiImportRequire(renderer.pageCount > 0, R.string.ai_error_document_empty)
            val count = minOf(renderer.pageCount, MAX_AI_PDF_PAGES)
            val pages = List(count) { index ->
                renderer.openPage(index).use { page ->
                    val scale = minOf(MAX_AI_PDF_SIDE.toFloat() / maxOf(page.width, page.height, 1), 2.5f)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap.aiJpegUrl(86, R.string.ai_error_document_read)
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
            PreparedAiScheduleImage(
                dataUrl = pages.first(),
                preview = null,
                documentName = fileName,
                documentFormat = "PDF",
                documentText = "PDF document ($fileName): pages 1–$count of ${renderer.pageCount} attached as images.",
                extraImageUrls = pages.drop(1),
                documentTruncated = count < renderer.pageCount,
            )
        }
    }
}

private fun officeParser() = SAXParserFactory.newInstance().apply {
    isNamespaceAware = false
    runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
}.newSAXParser()

private fun ZipFile.parseXml(entry: ZipEntry, handler: DefaultHandler) {
    aiImportRequire(entry.size in 0..MAX_AI_DOC_XML_BYTES.toLong(), R.string.ai_error_document_complex)
    LimitedInput(getInputStream(entry), entry.size).use { officeParser().parse(it, handler) }
}

private val slidePath = Regex("^ppt/slides/slide(\\d+)\\.xml$")
private val sheetPath = Regex("^xl/worksheets/sheet(\\d+)\\.xml$")
private val cellWhitespace = Regex("\\s+")

internal data class ExtractedDocumentText(
    val text: String,
    val truncated: Boolean,
)

internal fun extractOfficeText(archive: ZipFile, kind: AiDocumentKind): String =
    extractOfficeDocument(archive, kind).text

internal fun extractOfficeDocument(archive: ZipFile, kind: AiDocumentKind): ExtractedDocumentText {
    if (kind == AiDocumentKind.Docx) {
        val document = archive.getEntry("word/document.xml") ?: aiImportError(R.string.ai_error_document_read)
        return archive.readParagraphs(document)
    }
    val slides = kind == AiDocumentKind.Pptx
    val pattern = if (slides) slidePath else sheetPath
    val strings = if (slides) null else archive.getEntry("xl/sharedStrings.xml")
    var remaining = MAX_OFFICE_EXPANDED_BYTES - (strings?.size ?: 0L)
    val pages = mutableListOf<Pair<Int, ZipEntry>>()
    for (entry in archive.entries()) {
        val number = pattern.matchEntire(entry.name)?.groupValues?.get(1)?.toIntOrNull() ?: continue
        aiImportRequire(pages.size < MAX_OFFICE_PAGES && entry.size in 0..remaining,
            R.string.ai_error_document_complex)
        remaining -= entry.size
        pages.add(number to entry)
    }
    pages.sortBy { it.first }
    val shared = strings?.let { archive.readSharedStrings(it) }.orEmpty()
    var truncated = false
    val combined = buildString {
        for ((number, entry) in pages) {
            val part = if (slides) archive.readParagraphs(entry) else archive.readSheet(entry, shared)
            if (part.truncated) truncated = true
            if (part.text.isBlank()) continue
            if (length >= MAX_AI_DOC_CHARS) {
                truncated = true
                break
            }
            append(if (slides) "--- Slide " else "--- Sheet ").append(number).append(" ---\n").append(part.text).append('\n')
        }
    }
    if (combined.isEmpty()) aiImportError(R.string.ai_error_document_empty)
    if (combined.length > MAX_AI_DOC_CHARS) truncated = true
    return ExtractedDocumentText(combined.take(MAX_AI_DOC_CHARS), truncated)
}

private fun ZipFile.readParagraphs(entry: ZipEntry): ExtractedDocumentText {
    val out = StringBuilder()
    var truncated = false
    var inTable = false
    var inCell = false
    var inText = false
    val currentRow = mutableListOf<String>()
    val cellBuf = StringBuilder()
    val paraBuf = StringBuilder()
    parseXml(entry, object : DefaultHandler() {
        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            if (out.length >= MAX_AI_DOC_CHARS) return
            when (qName.substringAfter(':')) {
                "tbl" -> inTable = true
                "tr" -> { inTable = true; currentRow.clear() }
                "tc" -> if (inTable) { inCell = true; cellBuf.setLength(0) }
                "p" -> if (!inCell) paraBuf.setLength(0)
                "t" -> inText = true
                "tab" -> if (inCell) cellBuf.append(' ') else paraBuf.append('\t')
                "br" -> if (inCell) cellBuf.append(' ') else paraBuf.append('\n')
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (out.length >= MAX_AI_DOC_CHARS) {
                if (!truncated && (start until start + length).any { !ch[it].isWhitespace() }) truncated = true
                return
            }
            if (!inText) return
            if (inCell) cellBuf.append(ch, start, length) else paraBuf.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            if (out.length >= MAX_AI_DOC_CHARS) return
            when (qName.substringAfter(':')) {
                "t" -> inText = false
                "tc" -> if (inCell) {
                    inCell = false
                    currentRow += cellBuf.toString().replace(cellWhitespace, " ").trim()
                }
                "tr" -> if (inTable && currentRow.any { it.isNotEmpty() }) {
                    out.append("| ").append(currentRow.joinToString(" | ")).append(" |\n")
                }
                "tbl" -> { inTable = false; out.append('\n') }
                "p" -> if (inCell) {
                    if (cellBuf.isNotEmpty() && !cellBuf.endsWith(" ")) cellBuf.append(' ')
                } else {
                    val line = paraBuf.toString().trim()
                    if (line.isNotEmpty()) out.append(line).append('\n')
                }
            }
        }
    })
    if (out.length > MAX_AI_DOC_CHARS) truncated = true
    return ExtractedDocumentText(out.toString().take(MAX_AI_DOC_CHARS), truncated)
}

private fun ZipFile.readSheet(entry: ZipEntry, sharedStrings: List<String>): ExtractedDocumentText {
    val sheet = StringBuilder()
    var truncated = false
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var type: String? = null
    var reading = false
    var rowLength = 0
    parseXml(entry, object : DefaultHandler() {
        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            if (sheet.length >= MAX_AI_DOC_CHARS) return
            when (qName.substringAfter(':')) {
                "row" -> { row.clear(); rowLength = 0 }
                "c" -> {
                    type = attributes?.getValue("t").orEmpty()
                    cell.clear()
                    val reference = attributes?.getValue("r").orEmpty().takeWhile { it in 'A'..'Z' }
                    if (reference.length in 1..3) {
                        val column = reference.fold(0) { value, char -> value * 26 + (char - 'A') + 1 }
                        while (row.size + 1 < column && rowLength < MAX_AI_DOC_CHARS) {
                            row.add("")
                            rowLength += 3
                        }
                    }
                }
                "v", "t" -> reading = type != null
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (sheet.length >= MAX_AI_DOC_CHARS) {
                if (!truncated && (start until start + length).any { !ch[it].isWhitespace() }) truncated = true
                return
            }
            if (reading) {
                val allowed = (MAX_AI_DOC_CHARS - cell.length).coerceAtLeast(0)
                if (length > allowed) truncated = true
                if (allowed > 0) cell.append(ch, start, minOf(length, allowed))
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            if (sheet.length >= MAX_AI_DOC_CHARS) return
            when (qName.substringAfter(':')) {
                "v", "t" -> reading = false
                "c" -> {
                    if (rowLength < MAX_AI_DOC_CHARS) {
                        val raw = cell.toString().trim()
                        val value = if (type == "s") raw.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty() else raw
                        val normalizedCell = value.replace(cellWhitespace, " ").trim()
                        val remaining = (MAX_AI_DOC_CHARS - rowLength).coerceAtLeast(0)
                        if (normalizedCell.length > remaining) truncated = true
                        val text = normalizedCell.take(remaining)
                        row.add(text)
                        rowLength += text.length + 3
                    } else if (cell.isNotBlank()) {
                        truncated = true
                    }
                    type = null
                }
                "row" -> if (row.any(String::isNotEmpty)) {
                    sheet.append("| ").append(row.joinToString(" | ")).append(" |\n")
                }
            }
        }
    })
    if (sheet.length > MAX_AI_DOC_CHARS) truncated = true
    return ExtractedDocumentText(sheet.toString().take(MAX_AI_DOC_CHARS), truncated)
}

private fun ZipFile.readSharedStrings(entry: ZipEntry): List<String> {
    val list = mutableListOf<String>()
    val current = StringBuilder()
    var inSi = false
    var inT = false
    parseXml(entry, object : DefaultHandler() {
        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
            if (list.size >= 50_000) return
            when (qName.substringAfter(':')) {
                "si" -> { inSi = true; current.setLength(0) }
                "t" -> if (inSi) inT = true
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inT && list.size < 50_000) current.append(ch, start, length)
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            if (list.size >= 50_000) return
            when (qName.substringAfter(':')) {
                "t" -> inT = false
                "si" -> if (inSi) {
                    inSi = false
                    list += current.toString()
                }
            }
        }
    })
    return list
}

private fun stripHtmlToText(html: String): String = html
    .replace(Regex("<(script|style)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("</(tr|p|div|li|h[1-6]|br)[^>]*>", RegexOption.IGNORE_CASE), "\n")
    .replace(Regex("</(td|th)[^>]*>", RegexOption.IGNORE_CASE), " | ")
    .replace(Regex("<[^>]+>"), " ")
    .replace("&nbsp;", " ")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")

internal fun normalizeExtractedDocument(extracted: ExtractedDocumentText): ExtractedDocumentText {
    val normalized = extracted.text
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
    val overLimit = normalized.length > MAX_AI_DOC_CHARS
    return ExtractedDocumentText(
        text = normalized.take(MAX_AI_DOC_CHARS),
        truncated = extracted.truncated || overLimit,
    )
}

internal fun normalizeExtractedDocumentText(raw: String): String =
    normalizeExtractedDocument(ExtractedDocumentText(raw, truncated = false)).text
