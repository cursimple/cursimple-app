package com.x500x.cursimple.app

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.app.ai.AiScheduleImportClient
import com.x500x.cursimple.app.util.AiScheduleCompat
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AiScheduleSecurityTest {
    @Test fun oversizedPdfPagesStayWithinTheImageBudget() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "ai-import").apply { mkdirs() }
        val file = File.createTempFile("wide-page-", ".pdf", directory)
        try {
            val document = PdfDocument()
            try {
                repeat(4) { index ->
                    val page = document.startPage(PdfDocument.PageInfo.Builder(4000, 2000, index + 1).create())
                    document.finishPage(page)
                }
                file.outputStream().use(document::writeTo)
            } finally {
                document.close()
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val result = AiScheduleImportClient().prepareDocument(context, uri)
            assertTrue(result.documentTruncated)
            assertEquals(2, result.extraImageUrls.size)
            assertEquals(720, result.preview?.width)
            (listOf(result.dataUrl) + result.extraImageUrls).forEach { url ->
                val bytes = Base64.decode(url.substringAfter(','), Base64.NO_WRAP)
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                assertEquals(1600, size.outWidth)
                assertEquals(800, size.outHeight)
            }
        } finally {
            file.delete()
        }
    }

    @Test fun parserPreservesJsonEscapesOnRealWebView() = runBlocking {
        val result = AiScheduleCompat.executeJsParser(
            InstrumentationRegistry.getInstrumentation().targetContext,
            """function scheduleHtmlParser(html) { return [{name: html, day: 1, sections: [1], weeks: [1]}]; }""",
            "课程\n\"quoted\"\\path",
        )
        assertTrue(result.exceptionOrNull()?.toString(), result.isSuccess)
        val course = requireNotNull(result.getOrThrow().schedule).dailySchedules.flatMap { it.courses }.single()
        assertEquals("课程\n\"quoted\"\\path", course.title)
    }

    @Test fun endlessParserIsStoppedByTimeout() = runBlocking {
        val result = AiScheduleCompat.executeJsParser(
            InstrumentationRegistry.getInstrumentation().targetContext,
            "function scheduleHtmlParser(html) { while (true) {} }",
            "",
        )
        assertTrue(result.exceptionOrNull() is java.util.concurrent.TimeoutException)
    }
}
