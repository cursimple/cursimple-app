package com.x500x.cursimple.feature.plugin.extension

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

class ExtensionSlideExportTest {
    private val host = "slides.example.org"
    private val urls = listOf("https://$host/slide/1", "https://$host/slide/2")

    private fun spec(format: String, pages: List<String> = urls) = ExtensionSlideExport.parse(buildJsonObject {
        put("format", format)
        put("key", "test:slides")
        put("name", "课堂样例")
        put("pages", JsonArray(pages.map(::JsonPrimitive)))
    }, listOf(host))

    @Test fun rejectsUnlistedAndUnsafePageUrls() {
        for (url in listOf("http://$host/slide", "https://$host.evil.example/slide", "https://$host:8443/slide", "https://$host/slide#fragment")) {
            assertThrows(IllegalArgumentException::class.java) { spec("pdf", listOf(url)) }
        }
    }

    @Test fun exportsCompletePdfAndOriginalImagesAndCleansUpFailedExport() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File.createTempFile("slide-qa-", "", context.cacheDir).apply { delete(); mkdir() }
        val colors = listOf(Color.RED, Color.BLUE)
        val images = colors.mapIndexed { index, color ->
            File(dir, "slide-$index.png").apply {
                val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
                try {
                    for (x in 40 until 280) for (y in 35 until 145) bitmap.setPixel(x, y, color)
                    outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                } finally { bitmap.recycle() }
            }
        }
        val progress = mutableListOf<Int>()
        val fetch: suspend (String, File, Long) -> Unit = { url, file, _ -> images[urls.indexOf(url)].copyTo(file, overwrite = true) }
        try {
            ExtensionSlideExport.export(spec("pdf"), dir, { progress += it }, fetch) { file ->
                assertEquals(listOf(1, 2), progress)
                PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                    assertEquals(2, pdf.pageCount)
                    for (index in colors.indices) pdf.openPage(index).use { page ->
                        assertEquals(320, page.width)
                        assertEquals(180, page.height)
                        val rendered = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val center = rendered.getPixel(160, 90)
                            val corner = rendered.getPixel(10, 10)
                            assertTrue(if (index == 0) Color.red(center) > 230 && Color.blue(center) < 25 else Color.blue(center) > 230 && Color.red(center) < 25)
                            assertTrue(Color.red(corner) > 240 && Color.green(corner) > 240 && Color.blue(corner) > 240)
                        } finally { rendered.recycle() }
                    }
                }
            }
            ExtensionSlideExport.export(spec("zip"), dir, {}, fetch) { file ->
                ZipFile(file).use { zip ->
                    assertEquals(2, zip.size())
                    images.forEachIndexed { index, image ->
                        val entry = zip.getEntry("第00${index + 1}页.png")
                        assertArrayEquals(image.readBytes(), zip.getInputStream(entry).use { it.readBytes() })
                    }
                }
            }
            try {
                ExtensionSlideExport.export(spec("zip"), dir, {}, { url, file, limit ->
                    if (url == urls.last()) throw IOException("fixture unavailable")
                    fetch(url, file, limit)
                }) { fail("Partial export must never be committed") }
                fail("Expected export failure")
            } catch (expected: IOException) {
                assertTrue(expected.message.orEmpty().contains("第 2 页"))
            }
            assertEquals(images.map { it.name }.toSet(), dir.list().orEmpty().toSet())
        } finally { dir.deleteRecursively() }
    }
}
