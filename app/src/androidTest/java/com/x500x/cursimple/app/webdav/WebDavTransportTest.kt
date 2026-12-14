package com.x500x.cursimple.app.webdav

import com.x500x.cursimple.R
import java.io.IOException
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavTransportTest {
    private val config = WebDavConfig("https://example.org/dav/", "测试用户", "test")
    private val directory = "${config.url}cursimple/backups/"

    private fun client(reply: (Request) -> Pair<Int, String>): WebDavClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(Credentials.basic(config.username, config.password, Charsets.UTF_8), request.header("Authorization"))
            val (status, content) = reply(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .message("test").body(content.toResponseBody()).build()
        }.build()
        return WebDavClient(http)
    }

    @Test fun depthAndPropertiesWorkWithNamespacesAndMixedStatuses() {
        val calls = mutableListOf<String>()
        val dav = client { request ->
            calls.add("${request.method} ${request.header("Depth")} ${request.url}")
            207 to """
                <D:multistatus xmlns:D="DAV:">
                  <D:response><D:href>${directory}ignored.json</D:href>
                    <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
                  </D:response>
                  <D:response><D:href>backup%201.json</D:href>
                    <D:propstat><D:prop><D:getcontentlength>23</D:getcontentlength>
                      <D:getlastmodified>Mon, 10 Aug 2026 12:00:00 GMT</D:getlastmodified></D:prop>
                      <D:status>HTTP/1.1 200 OK</D:status></D:propstat>
                    <D:propstat><D:prop><D:getcontentlength>0</D:getcontentlength></D:prop>
                      <D:status>HTTP/1.1 404 Not Found</D:status></D:propstat>
                  </D:response>
                  <D:response><D:href>/dav/cursimple/backups/backup%201.json</D:href></D:response>
                  <response xmlns="DAV:"><href>backup2.JSON</href></response>
                  <D:response><D:href>not-a-backup.txt</D:href></D:response>
                  <D:response><D:href>https://other.example.org/backup.json</D:href></D:response>
                  <D:response><D:href>other.json</D:href><D:status>HTTP/1.1 403 Forbidden</D:status></D:response>
                </D:multistatus>
            """.trimIndent() + "\n"
        }
        dav.test(config)
        val files = dav.listBackups(config)
        assertEquals(listOf("PROPFIND 0 ${config.url}", "PROPFIND 1 $directory"), calls)
        assertEquals(listOf("backup2.JSON", "backup 1.json"), files.map { it.name })
        assertEquals("${directory}backup%201.json", files.last().href)
        assertEquals(23L, files.last().size)
        assertEquals("Mon, 10 Aug 2026 12:00:00 GMT", files.last().lastModified)
    }

    @Test fun initialUploadCreatesMissingFoldersThenExistingFoldersNeedNoExtraCalls() {
        val methods = mutableListOf<String>()
        val content = "{\"version\":1}"
        val dav = client { request ->
            methods.add(request.method)
            when (request.method) {
                "PUT" -> {
                    val buffer = Buffer()
                    request.body!!.writeTo(buffer)
                    assertEquals(content, buffer.readUtf8())
                    (if (methods.size == 1) 409 else 201) to ""
                }
                "MKCOL" -> (if (request.url.toString() == directory) 201 else 405) to ""
                "GET" -> 200 to content
                "DELETE" -> 204 to ""
                else -> error(request.method)
            }
        }
        val bytes = content.toByteArray()
        val file = dav.uploadBackup(config, "backup 1.json", bytes)
        assertEquals("${directory}backup%201.json", file.href)
        dav.uploadBackup(config, "backup 2.json", bytes)
        assertArrayEquals(bytes, dav.download(config, file.href))
        dav.delete(config, file.href)
        assertEquals(listOf("PUT", "MKCOL", "MKCOL", "PUT", "PUT", "GET", "DELETE"), methods)
    }

    @Test fun invalidXmlDoesNotBecomeAnEmptyOrPartialListing() {
        for (content in listOf("<html/>", "<multistatus><response><href>ok.json</href></response>",
            "<!DOCTYPE multistatus><multistatus/>")) {
            val failure = runCatching { client { 207 to content }.listBackups(config) }.exceptionOrNull()
            assertTrue("$content: $failure", failure is IOException)
        }
    }

    @Test fun rejectedRequestsKeepLocalizedHintAndAreNotRetried() {
        var count = 0
        val dav = client { count++; 401 to "" }
        val failure = runCatching { dav.listBackups(config) }.exceptionOrNull() as WebDavRequestException
        assertEquals(1, count)
        assertEquals(R.string.webdav_request_failed_status_hint, failure.messageRes)
        assertEquals(R.string.webdav_hint_unauthorized, (failure.formatArgs.last() as WebDavTextArg).res)
    }
}
