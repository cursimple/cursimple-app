package com.x500x.cursimple.app.util

import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class LogExporterTest {
    @Test
    fun `redaction keeps structured records readable`() {
        val record = """{"Cookie":"session=secret; sid=private","apiKey":"abc\"123","event":"sync finished"}"""
        val safe = Json.parseToJsonElement(DiagnosticRedaction.text(record)).jsonObject
        assertEquals("[redacted]", safe.getValue("Cookie").jsonPrimitive.content)
        assertEquals("[redacted]", safe.getValue("apiKey").jsonPrimitive.content)
        assertEquals("sync finished", safe.getValue("event").jsonPrimitive.content)
    }

    @Test
    fun `app and reminder fields are sorted single line and redact credentials before limiting length`() {
        val message = DiagnosticRedaction.message("alarm.test", mapOf(
            "title text" to "  room\t  A\n203", "token" to "confidential", "count" to 4, "unused" to null,
            "errorType" to "ignored", "trace" to "x".repeat(235) + " secret=hidden",
        ), IllegalStateException("Bearer\tprivate-value"))
        assertTrue(message.startsWith("alarm.test count=4 errorMessage=Bearer [redacted] errorType=IllegalStateException title_text=room A 203 token=[redacted] trace="))
        assertTrue(message.endsWith("...(truncated)"))
        assertFalse(message.contains("confidential") || message.contains("private-value"))
    }

    @Test
    fun `single credentials and data URIs are masked without requiring other delimiters`() {
        assertEquals("Basic [redacted]", DiagnosticRedaction.text("Basic\tabcDEF123"))
        assertEquals("[image or file data removed]", DiagnosticRedaction.text("DATA:image/png;base64,QUJDRA=="))
        assertEquals("[redacted]", DiagnosticRedaction.text("sk-" + "x".repeat(18)))
        assertEquals("ticket=[redacted]", DiagnosticRedaction.text("ticket=fixture"))
        assertEquals("https://portal.test/…", DiagnosticRedaction.text("https://portal.test/hidden"))
        assertEquals("schedule.notice_1", DiagnosticRedaction.text("schedule.notice_1"))
    }

    @Test
    fun `logcat command limits collection to recent lines in the current process`() {
        val command = LogExporter.logcatCommand("1234")

        assertEquals(listOf("logcat", "-d", "--pid=1234", "-v", "time", "-t", "3000"), command)
    }

    @Test
    fun `export includes rotated diagnostics and removes credentials from old files`() {
        val dir = Files.createTempDirectory("log-redaction-test").toFile()
        try {
            val log = AppDiagnosticsFileSink.appDiagnosticsFile(dir)
            log.parentFile?.mkdirs()
            log.resolveSibling("${log.name}.1").writeText("older event Authorization: Bearer synthetic-token\n")
            log.writeText("current event https://example.org/private/path?key=synthetic-key\n")
            val writer = StringWriter()
            LogExporter.appendAppDiagnostics(writer, log)
            val exported = writer.toString()
            assertTrue(exported.indexOf("older event") < exported.indexOf("current event"))
            assertFalse(exported.contains("synthetic-token"))
            assertFalse(exported.contains("synthetic-key"))
            assertFalse(exported.contains("private/path"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `legacy logs preserve whole events across rotations and timestamp formats`() {
        val dir = Files.createTempDirectory("log-rotation-test").toFile()
        try {
            val log = AppDiagnosticsFileSink.appDiagnosticsFile(dir)
            log.parentFile?.mkdirs()
            val older = "2026-05-05 11:02:03.456 E/App: first\nIllegalArgumentException\n\tat foo.bar\n"
            val recent = "2026-05-05T11:02:04.123456Z W/Reminder: second\nmore context\n"
            val last = "2026-05-05T11:02:05Z I/App: latest\n"
            log.resolveSibling("${log.name}.1").writeText(older)
            log.writeText(recent + last)
            assertEquals(listOf(older, recent, last), DiagnosticJournal.legacyEntries(log))
            val limited = DiagnosticsStorage.recent(log, last.length + recent.length)
            assertTrue(limited.first().startsWith("# Earlier diagnostics omitted"))
            assertEquals(listOf(recent, last), limited.drop(1))
            assertEquals(listOf(older, recent, last), DiagnosticsStorage.recent(log, Int.MAX_VALUE))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `appendAppDiagnostics includes app log contents`() {
        val dir = Files.createTempDirectory("app-log-export-test").toFile()
        val appLog = AppDiagnosticsFileSink.appDiagnosticsFile(dir)
        appLog.parentFile?.mkdirs()
        appLog.writeText("2026-05-05 I/AppDiagnostics: app.lifecycle.on_create\n")
        val writer = StringWriter()

        LogExporter.appendAppDiagnostics(writer, appLog)

        val exported = writer.toString()
        assertTrue(exported.contains("# App diagnostics"))
        assertTrue(exported.contains("app.lifecycle.on_create"))
    }

    @Test
    fun `appendPluginDiagnostics includes plugin log contents`() {
        val dir = Files.createTempDirectory("plugin-log-export-test").toFile()
        val pluginLog = PluginFileLogSink.pluginDiagnosticsFile(dir)
        pluginLog.parentFile?.mkdirs()
        pluginLog.writeText("2026-05-01 I/PluginDiagnostics: plugin.sync.start\n")
        val writer = StringWriter()

        LogExporter.appendPluginDiagnostics(writer, pluginLog)

        val exported = writer.toString()
        assertTrue(exported.contains("# Plugin diagnostics"))
        assertTrue(exported.contains("plugin.sync.start"))
    }

    @Test
    fun `appendPluginDiagnostics handles missing plugin log`() {
        val dir = Files.createTempDirectory("plugin-log-missing-test").toFile()
        val writer = StringWriter()

        LogExporter.appendPluginDiagnostics(writer, PluginFileLogSink.pluginDiagnosticsFile(dir))

        val exported = writer.toString()
        assertTrue(exported.contains("# Plugin diagnostics"))
        assertTrue(exported.contains("No app-owned plugin diagnostics log"))
    }

    @Test
    fun `clearLogFiles removes exported and plugin logs`() {
        val cacheDir = Files.createTempDirectory("plugin-log-clear-test").toFile()
        val exportedLog = cacheDir.resolve("logs/app-log.txt")
        val appLog = AppDiagnosticsFileSink.appDiagnosticsFile(cacheDir)
        val pluginLog = PluginFileLogSink.pluginDiagnosticsFile(cacheDir)
        exportedLog.parentFile?.mkdirs()
        appLog.parentFile?.mkdirs()
        pluginLog.parentFile?.mkdirs()
        exportedLog.writeText("logcat")
        appLog.writeText("app")
        pluginLog.writeText("plugin")

        assertTrue(LogExporter.clearLogFiles(cacheDir))

        assertFalse(exportedLog.exists())
        assertFalse(appLog.exists())
        assertFalse(pluginLog.exists())
    }

    @Test
    fun `only cached exports expire by age even when diagnostics are older than three days`() {
        val cacheDir = Files.createTempDirectory("log-expiry-test").toFile()
        val oldLog = cacheDir.resolve("logs/old.txt")
        val recentLog = cacheDir.resolve("logs/recent.txt")
        val oldPluginLog = PluginFileLogSink.pluginDiagnosticsFile(cacheDir)
        val now = 1_000_000_000L
        oldLog.parentFile?.mkdirs()
        oldPluginLog.parentFile?.mkdirs()
        oldLog.writeText("old")
        recentLog.writeText("recent")
        oldPluginLog.writeText("plugin")
        oldLog.setLastModified(now - TimeUnit.DAYS.toMillis(3))
        oldPluginLog.setLastModified(now - TimeUnit.DAYS.toMillis(4))
        recentLog.setLastModified(now - TimeUnit.DAYS.toMillis(2))

        assertTrue(LogExporter.cleanupExpiredExports(cacheDir, nowMillis = now))

        assertFalse(oldLog.exists())
        assertTrue(oldPluginLog.exists())
        assertTrue(recentLog.exists())
    }
}
