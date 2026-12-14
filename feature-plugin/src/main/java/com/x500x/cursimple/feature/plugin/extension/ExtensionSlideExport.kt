package com.x500x.cursimple.feature.plugin.extension

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

internal object ExtensionSlideExport {
    private const val MAX_PAGES = 200
    private const val MAX_PAGE_BYTES = 12L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 160L * 1024 * 1024
    private val exportLock = Mutex()
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS).build()

    data class Spec(val key: String, val name: String, val format: String, val urls: List<String>) {
        val mime: String get() = if (format == "pdf") "application/pdf" else "application/zip"
    }

    fun parse(payload: JsonObject, allowedHosts: List<String>): Spec {
        val format = payload.fieldText("format")
        val key = payload.fieldText("key")
        val pages = payload["pages"] as? JsonArray ?: error("缺少课件页面")
        require(format in setOf("pdf", "zip") && key.matches(Regex("[A-Za-z0-9:_-]{1,150}"))) { "课件导出参数无效" }
        require(pages.size in 1..MAX_PAGES) { "一次最多导出 $MAX_PAGES 页" }
        val urls = pages.map { page ->
            val url = (page as? JsonPrimitive)?.contentOrNull.orEmpty()
            require(url.length <= 4096 && ExtensionUrls.isAllowed(url, allowedHosts)) { "课件地址不在组件声明的站点内" }
            val uri = URI(url)
            require(uri.fragment == null && uri.port in setOf(-1, 443)) { "课件地址无效" }
            requireNotNull(extensionMediaUrl(url)) { "课件地址无效" }
        }
        // Leave room for the digest prefix and extension within the file system's byte limit.
        val title = extensionMediaFileName(payload.fieldText("name")).take(72).trimEnd { it.isHighSurrogate() }
        return Spec("$key:$format", "$title.$format", format, urls)
    }

    suspend fun <T> export(
        spec: Spec,
        cache: File,
        progress: suspend (Int) -> Unit,
        fetch: suspend (String, File, Long) -> Unit = ::download,
        save: suspend (File) -> T,
    ): T = withContext(Dispatchers.IO) {
        check(exportLock.tryLock()) { "已有课件正在导出" }
        try {
            val output = File.createTempFile("component-export-", ".part", cache)
            try {
                var total = 0L
                suspend fun page(index: Int, url: String, write: (File, BitmapFactory.Options) -> Unit) {
                    val image = File.createTempFile("component-slide-", ".part", cache)
                    try {
                        fetch(url, image, minOf(MAX_PAGE_BYTES, MAX_TOTAL_BYTES - total))
                        total += image.length()
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(image.path, bounds)
                        check(bounds.outWidth > 0 && bounds.outHeight > 0) { "平台没有返回有效的图片" }
                        write(image, bounds)
                        coroutineContext.ensureActive()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        throw IOException("第 ${index + 1} 页导出失败，${failure.message ?: "请重试"}", failure)
                    } finally {
                        image.delete()
                    }
                    progress(index + 1)
                }
                if (spec.format == "zip") {
                    ZipOutputStream(output.outputStream().buffered()).use { zip ->
                        spec.urls.forEachIndexed { index, url ->
                            page(index, url) { image, bounds ->
                                val extension = when (bounds.outMimeType) {
                                    "image/jpeg" -> "jpg"
                                    "image/png" -> "png"
                                    "image/webp" -> "webp"
                                    "image/gif" -> "gif"
                                    else -> error("图片格式不支持")
                                }
                                zip.putNextEntry(ZipEntry("第%03d页.%s".format(Locale.ROOT, index + 1, extension)))
                                image.inputStream().use { it.copyTo(zip) }
                                zip.closeEntry()
                            }
                        }
                    }
                } else {
                    output.outputStream().buffered().use { stream ->
                        val pdf = SlidePdfWriter(stream, spec.urls.size)
                        spec.urls.forEachIndexed { index, url ->
                            page(index, url) { image, bounds ->
                                var sample = 1
                                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2_048) sample *= 2
                                val bitmap = BitmapFactory.decodeFile(image.path, BitmapFactory.Options().apply { inSampleSize = sample })
                                    ?: error("图片无法解码")
                                val flattened = if (bitmap.hasAlpha()) {
                                    Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { opaque ->
                                        Canvas(opaque).apply {
                                            drawColor(Color.WHITE)
                                            drawBitmap(bitmap, 0f, 0f, null)
                                        }
                                    }
                                } else bitmap
                                try {
                                    val encoded = java.io.ByteArrayOutputStream()
                                    check(flattened.compress(Bitmap.CompressFormat.JPEG, 91, encoded)) { "图片无法编码" }
                                    pdf.addPage(bitmap.width, bitmap.height, encoded.toByteArray())
                                } finally {
                                    if (flattened !== bitmap) flattened.recycle()
                                    bitmap.recycle()
                                }
                            }
                        }
                        pdf.finish()
                    }
                }
                coroutineContext.ensureActive()
                save(output)
            } finally {
                output.delete()
            }
        } finally {
            exportLock.unlock()
        }
    }

    private suspend fun download(url: String, file: File, limit: Long) {
        check(limit > 0L) { "课件过大，请分批导出" }
        coroutineContext.ensureActive()
        // Classroom covers use temporary signed URLs. No account cookies cross into this client.
        val request = Request.Builder().url(url).header("Accept", "image/*").build()
        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                check(response.isSuccessful) { "图片暂不可用（HTTP ${response.code}）" }
                val body = response.body
                check(body.contentLength() <= limit) { "图片或课件过大，请分批导出" }
                body.byteStream().use { input ->
                    file.outputStream().buffered().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var size = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            size += count
                            check(size <= limit) { "图片或课件过大，请分批导出" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }
        } catch (failure: IOException) {
            // Request errors can include a signed URL. Return a message without it.
            throw IOException("图片下载失败，请检查网络后重试", failure)
        } finally {
            call.cancel()
        }
    }
}

/** Writes one JPEG per page, keeping only object offsets and the current image in memory. */
internal class SlidePdfWriter(private val output: OutputStream, private val pageCount: Int) {
    private val offsets = LongArray(3 + pageCount * 3)
    private var bytesWritten = 0L
    private var pagesWritten = 0

    init {
        text("%PDF-1.4\n")
        obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        val pages = (0 until pageCount).joinToString(" ") { "${3 + it * 3} 0 R" }
        obj(2, "<< /Type /Pages /Count $pageCount /Kids [$pages] >>")
    }

    fun addPage(width: Int, height: Int, jpeg: ByteArray) {
        check(pagesWritten < pageCount)
        val page = 3 + pagesWritten++ * 3
        obj(page, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] /Resources << /XObject << /Slide ${page + 1} 0 R >> >> /Contents ${page + 2} 0 R >>")
        stream(page + 1, "/Type /XObject /Subtype /Image /Width $width /Height $height /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", jpeg)
        stream(page + 2, "", "q $width 0 0 $height 0 0 cm /Slide Do Q\n".toByteArray(Charsets.US_ASCII))
    }

    fun finish() {
        check(pagesWritten == pageCount)
        val xref = bytesWritten
        text("xref\n0 ${offsets.size}\n0000000000 65535 f \n")
        offsets.drop(1).forEach { text("${it.toString().padStart(10, '0')} 00000 n \n") }
        text("trailer\n<< /Size ${offsets.size} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
    }

    private fun obj(id: Int, body: String) {
        offsets[id] = bytesWritten
        text("$id 0 obj\n$body\nendobj\n")
    }

    private fun stream(id: Int, attributes: String, data: ByteArray) {
        offsets[id] = bytesWritten
        text("$id 0 obj\n<< $attributes /Length ${data.size} >>\nstream\n")
        bytes(data)
        text("\nendstream\nendobj\n")
    }

    private fun text(value: String) = bytes(value.toByteArray(Charsets.US_ASCII))
    private fun bytes(value: ByteArray) {
        output.write(value)
        bytesWritten += value.size
    }
}
