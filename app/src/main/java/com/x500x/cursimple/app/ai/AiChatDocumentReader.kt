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
            AiDocumentKind.Doc -> extractLegacyWordDocText(input)
            AiDocumentKind.Html -> stripHtmlToText(input.bufferedReader().readText())
            AiDocumentKind.Text -> input.bufferedReader().readText()
            else -> {
                val file = File.createTempFile("ai-import-", ".tmp", context.cacheDir)
                try {
                    file.outputStream().use { input.copyTo(it) }
                    if (kind == AiDocumentKind.Pdf) return renderPdfForAi(file, fileName)
                    ZipFile(file).use { extractOfficeText(it, kind) }
                } finally {
                    file.delete()
                }
            }
        }
    }
    val cleaned = normalizeExtractedDocumentText(extracted)
    aiImportRequire(cleaned.isNotBlank(), R.string.ai_error_document_empty)
    return PreparedAiScheduleImage(
        dataUrl = "",
        preview = null,
        documentName = fileName,
        documentFormat = kind.badge,
        documentText = cleaned,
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
            var preview: Bitmap? = null
            val pages = List(count) { index ->
                renderer.openPage(index).use { page ->
                    val scale = minOf(MAX_AI_PDF_SIDE.toFloat() / maxOf(page.width, page.height, 1), 2.5f)
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val image = bitmap.aiJpegUrl(86, R.string.ai_error_document_read)
                        if (index == 0) preview = bitmap.scaleDown(720)
                        image
                    } finally {
                        if (bitmap !== preview) bitmap.recycle()
                    }
                }
            }
            PreparedAiScheduleImage(
                dataUrl = pages.first(),
                preview = preview,
                documentName = fileName,
                documentFormat = "PDF",
                documentText = "PDF document ($fileName): pages 1–$count of ${renderer.pageCount} attached as images.",
                extraImageUrls = pages.drop(1),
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
    aiImportRequire(entry.size <= MAX_AI_DOC_XML_BYTES, R.string.ai_error_document_too_large)
    LimitedInput(getInputStream(entry), MAX_AI_DOC_XML_BYTES.toLong()).use { officeParser().parse(it, handler) }
}

private val slidePath = Regex("^ppt/slides/slide(\\d+)\\.xml$")
private val sheetPath = Regex("^xl/worksheets/sheet(\\d+)\\.xml$")
private val cellWhitespace = Regex("\\s+")

internal fun extractOfficeText(archive: ZipFile, kind: AiDocumentKind): String {
    if (kind == AiDocumentKind.Docx) {
        val document = archive.getEntry("word/document.xml") ?: aiImportError(R.string.ai_error_document_read)
        return archive.readParagraphs(document)
    }
    val slides = kind == AiDocumentKind.Pptx
    val pattern = if (slides) slidePath else sheetPath
    val pages = archive.entries().asSequence().mapNotNull { entry ->
        pattern.matchEntire(entry.name)?.groupValues?.get(1)?.toIntOrNull()?.let { it to entry }
    }.sortedBy { it.first }
    val shared = if (slides) emptyList() else archive.getEntry("xl/sharedStrings.xml")?.let { archive.readSharedStrings(it) }.orEmpty()
    return buildString {
        for ((number, entry) in pages) {
            if (length >= MAX_AI_DOC_CHARS) break
            val text = if (slides) archive.readParagraphs(entry) else archive.readSheet(entry, shared)
            if (text.isBlank()) continue
            append(if (slides) "--- Slide " else "--- Sheet ").append(number).append(" ---\n").append(text).append('\n')
        }
    }.take(MAX_AI_DOC_CHARS).ifEmpty { aiImportError(R.string.ai_error_document_empty) }
}

private fun ZipFile.readParagraphs(entry: ZipEntry): String {
    val out = StringBuilder()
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
            if (!inText || out.length >= MAX_AI_DOC_CHARS) return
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
    return out.toString()
}

private fun ZipFile.readSheet(entry: ZipEntry, sharedStrings: List<String>): String {
    val sheet = StringBuilder()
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
            if (reading) cell.append(ch, start, minOf(length, MAX_AI_DOC_CHARS - cell.length))
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            if (sheet.length >= MAX_AI_DOC_CHARS) return
            when (qName.substringAfter(':')) {
                "v", "t" -> reading = false
                "c" -> {
                    if (rowLength < MAX_AI_DOC_CHARS) {
                        val raw = cell.toString().trim()
                        val value = if (type == "s") raw.toIntOrNull()?.let(sharedStrings::getOrNull).orEmpty() else raw
                        val text = value.take(MAX_AI_DOC_CHARS - rowLength).replace(cellWhitespace, " ").trim()
                        row.add(text)
                        rowLength += text.length + 3
                    }
                    type = null
                }
                "row" -> if (row.any(String::isNotEmpty)) {
                    sheet.append("| ").append(row.joinToString(" | ")).append(" |\n")
                }
            }
        }
    })
    return sheet.toString()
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

internal fun normalizeExtractedDocumentText(raw: String): String = raw
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()
    .take(MAX_AI_DOC_CHARS)
