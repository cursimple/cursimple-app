package com.x500x.cursimple.core.plugin.market

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class MarketIndexRepositoryTest {
    @Test
    fun `progress downloader receives callback and legacy single url injection still works`() = runBlocking {
        val expected = byteArrayOf(1, 2, 3)
        val progress = mutableListOf<Pair<Long, Long>>()
        val repository = MarketIndexRepository(
            downloadBytes = { error("progress injection must take priority") },
            downloadBytesWithProgress = { url, onProgress ->
                assertEquals("https://example.test/plugin.zip", url)
                onProgress(0L, -1L)
                onProgress(2L, -1L)
                onProgress(3L, -1L)
                expected
            },
        )
        assertArrayEquals(expected, repository.downloadPackage("https://example.test/plugin.zip") { downloaded, total ->
            progress += downloaded to total
        })
        assertEquals(listOf(0L to -1L, 2L to -1L, 3L to -1L), progress)
        val legacy = MarketIndexRepository(downloadBytes = { expected })
        assertArrayEquals(expected, legacy.downloadPackage("https://example.test/plugin.zip"))
    }

    @Test
    fun `unknown market manifest becomes empty unsupported payload`() = runBlocking {
        val repository = MarketIndexRepository(
            fetchText = { """{"schema":"future"}""" },
            downloadBytes = { ByteArray(0) },
        )

        val payload = repository.fetch("https://example.test/manifest.json")

        assertEquals("unsupported", payload.indexId)
        assertEquals("", payload.generatedAt)
        assertTrue(payload.plugins.isEmpty())
    }

    @Test
    fun `package download uses injected downloader`() = runBlocking {
        val expected = byteArrayOf(1, 2, 3)
        val repository = MarketIndexRepository(
            fetchText = { """{"schema":"future"}""" },
            downloadBytes = { expected },
        )

        assertArrayEquals(expected, repository.downloadPackage("https://example.test/plugin.zip"))
    }

    @Test
    fun `oversized market index is refused instead of being read into memory`() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(object : ResponseBody() {
                    override fun contentType(): MediaType? = null
                    override fun contentLength() = -1L
                    override fun source(): BufferedSource = Buffer().write(ByteArray(8 * 1024 * 1024 + 1))
                }).build()
        }.build()
        val repository = MarketIndexRepository(client = client)

        val error = runCatching { repository.fetch("https://example.test/index.json") }.exceptionOrNull()

        assertTrue(error.toString(), error is IOException)
    }

    @Test
    fun `component market manifest decodes components`() = runBlocking {
        val repository = MarketIndexRepository(
            fetchText = {
                """
                {
                  "indexId": "components",
                  "generatedAt": "2026-05-15T00:00:00Z",
                  "components": [
                    {
                      "id": "engine.chromium.android",
                      "name": "Chromium",
                      "type": "engine_chromium",
                      "version": "1.0.0",
                      "downloadUrl": "https://example.test/chromium.zip"
                    }
                  ]
                }
                """.trimIndent()
            },
            downloadBytes = { ByteArray(0) },
        )

        val payload = repository.fetchComponentIndex("https://example.test/components.json")

        assertEquals("components", payload.indexId)
        assertEquals(1, payload.components.size)
        assertEquals("engine.chromium.android", payload.components.single().id)
    }

    @Test
    fun `remote market resources reject local and non-https urls before fetching`() = runBlocking {
        val repository = MarketIndexRepository(fetchText = { error("fetch should not run") })

        listOf(
            "file:///data/user/0/com.x500x.cursimple/plugin.zip",
            "http://example.test/plugins.json",
        ).forEach { url ->
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { repository.fetch(url) }
            }
        }
    }
}
