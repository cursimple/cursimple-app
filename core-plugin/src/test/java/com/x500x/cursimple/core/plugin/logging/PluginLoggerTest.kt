package com.x500x.cursimple.core.plugin.logging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginLoggerTest {
    @Test
    fun `sanitizeUrl redacts sensitive query values`() {
        val sanitized = PluginLogger.sanitizeUrl(
            "https://example.edu/login?ticket=abc&username=20260001&token=secret&password=pwd",
        )

        assertTrue(sanitized.contains("ticket=***"))
        assertTrue(sanitized.contains("username=20260001"))
        assertTrue(sanitized.contains("token=***"))
        assertTrue(sanitized.contains("password=***"))
        assertFalse(sanitized.contains("secret"))
        assertFalse(sanitized.contains("pwd"))
    }

    @Test
    fun `sanitizeUrl handles invalid url without throwing`() {
        val sanitized = PluginLogger.sanitizeUrl("not a url with token=secret")

        assertTrue(sanitized.contains("not a url"))
        assertFalse(sanitized.contains("secret"))
    }

    @Test
    fun `sha256 is stable`() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            PluginLogger.sha256("hello"),
        )
    }

    @Test
    fun `sink receives rendered log message`() {
        val entries = mutableListOf<SinkEntry>()
        PluginLogger.setSink(CollectingSink(entries))

        try {
            PluginLogger.info("plugin.test.event", mapOf("pluginId" to "demo", "password" to "secret"))
        } finally {
            PluginLogger.setSink(null)
        }

        assertEquals(1, entries.size)
        val msg = entries.single().message
        assertEquals("PluginDiagnostics", entries.single().tag)
        assertTrue(msg.contains("\"ev\":\"plugin.test.event\""))
        assertTrue(msg.contains("\"plg\":\"demo\""))
        assertTrue(msg.contains("\"password\":\"***\""))
        assertFalse(msg.contains("secret"))
    }

    @Test
    fun `sink receives throwable text`() {
        val entries = mutableListOf<SinkEntry>()
        PluginLogger.setSink(CollectingSink(entries))

        try {
            PluginLogger.error("plugin.test.failure", error = IllegalStateException("failed with token=abc"))
        } finally {
            PluginLogger.setSink(null)
        }

        assertEquals(1, entries.size)
        val msg = entries.single().message
        assertTrue(msg.contains("\"errorType\":\"IllegalStateException\""))
        assertTrue(msg.contains("\"errorMessage\":\"failed with token=***\""))
        assertFalse(msg.contains("token=abc"))
        assertTrue(entries.single().throwableText.orEmpty().contains("IllegalStateException"))
    }

    @Test
    fun `live entries and stored events both redact secret fields and preserve correlation`() {
        val entries = mutableListOf<SinkEntry>()
        PluginLogger.setSink(CollectingSink(entries))
        try {
            PluginLogger.scope(traceId = "trace-7", pluginId = "demo", sessionId = "run-2").info(
                "plugin.redaction",
                mapOf("secret" to "hidden-one", "signature" to "hidden-two", "access%5Ftoken" to "hidden-three",
                    "info" to "Bearer hidden-four", "count" to 12),
            )
        } finally {
            PluginLogger.setSink(null)
        }
        val entry = PluginLogBuffer.instance.recentForPlugin("demo", 1).single()
        assertEquals("trace-7", entry.traceId)
        assertEquals("run-2", entry.sessionId)
        assertEquals("12", entry.fields["count"])
        assertFalse(entry.toString().contains("hidden-"))
        assertFalse(entries.single().message.contains("hidden-"))
    }

    @Test
    fun `plugin reads pick the newest matches still in the ring without mutating prior snapshots`() {
        val buffer = PluginLogBuffer(4)
        fun add(id: String) {
            buffer.add(PluginLogEntry(buffer.nextSequence(), 1L, PluginLogLevel.INFO, "sync", PluginLogSource.Host,
                null, id, null, emptyMap(), null))
        }
        add("a")
        add("b")
        val earlier = buffer.snapshot()
        add("a")
        add("b")
        add("a")
        assertEquals(listOf(3L, 5L), buffer.recentForPlugin("a", 10).map { it.sequence })
        assertEquals(listOf(4L), buffer.recentForPlugin("b", 1).map { it.sequence })
        assertTrue(buffer.recentForPlugin("missing", 2).isEmpty())
        assertTrue(buffer.recentForPlugin("a", 0).isEmpty())
        buffer.clear()
        assertEquals(listOf(1L, 2L), earlier.map { it.sequence })
        assertTrue(buffer.snapshot().isEmpty())
        add("b")
        assertEquals(6L, buffer.snapshot().single().sequence)
    }

    @Test
    fun `clearing sink stops delivery`() {
        val entries = mutableListOf<SinkEntry>()
        PluginLogger.setSink(CollectingSink(entries))
        PluginLogger.setSink(null)

        PluginLogger.info("plugin.test.event")

        assertTrue(entries.isEmpty())
    }

    private data class SinkEntry(
        val priority: Int,
        val tag: String,
        val message: String,
        val throwableText: String?,
    )

    private class CollectingSink(
        private val entries: MutableList<SinkEntry>,
    ) : PluginLogSink {
        override fun write(priority: Int, tag: String, message: String, throwableText: String?) {
            entries += SinkEntry(priority, tag, message, throwableText)
        }
    }
}
