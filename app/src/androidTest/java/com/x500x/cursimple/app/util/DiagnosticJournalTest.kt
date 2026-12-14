package com.x500x.cursimple.app.util

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringWriter
import java.util.UUID

class DiagnosticJournalTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "diagnostics-test-${UUID.randomUUID()}")
    private val appLog = AppDiagnosticsFileSink.appDiagnosticsFile(root)
    private val pluginLog = PluginFileLogSink.pluginDiagnosticsFile(root)

    @After fun cleanUp() {
        DiagnosticsStorage.afterPendingWrites { DiagnosticsStorage.closeJournals(root) }
        DiagnosticsStorage.configureAutoCleanup(context.cacheDir, LogCleanupScheduler.isEnabled(context))
        root.deleteRecursively()
    }

    @Test fun retentionSurvivesReopeningAndKeepsOnlyTheLatestWholeEvents() {
        val limit = DiagnosticJournal.MAX_ENTRIES
        fun event(index: Int) = "event $index\nException\n\tat frame $index\n"
        DiagnosticJournal(appLog).use { journal ->
            journal.append(List(limit, ::event), autoCleanup = true)
            assertEquals(event(0), journal.recent(Int.MAX_VALUE).first())
            journal.append(listOf(event(limit)), autoCleanup = true)
            val retained = journal.recent(Int.MAX_VALUE)
            assertEquals(limit, retained.size)
            assertEquals(event(1), retained.first())
            assertEquals(event(limit), retained.last())
            repeat(500) { batch ->
                journal.append(List(64) { event(limit + 1 + batch * 64 + it) }, autoCleanup = true)
            }
        }
        DiagnosticJournal(appLog).use { journal ->
            assertEquals(List(limit) { event(32_001 + it) }, journal.recent(Int.MAX_VALUE))
        }
    }

    @Test fun disablingDoesNotStopLoggingAndReenablingTrimsBothStreamsWithoutAnotherWrite() {
        val limit = DiagnosticJournal.MAX_ENTRIES
        DiagnosticsStorage.configureAutoCleanup(root, false)
        listOf(appLog, pluginLog).forEach { file ->
            DiagnosticJournal(file).use { journal ->
                journal.append(List(limit + 3) { "entry $it\n" }, autoCleanup = false)
            }
        }
        AppDiagnosticsFileSink(appLog).write(4, "Reminder", "reminder.latest", null)
        PluginFileLogSink(pluginLog).write(6, "Plugin", "plugin.latest", "error\n\tat frame")
        DiagnosticsStorage.afterPendingWrites { DiagnosticsStorage.closeJournals(root) }
        DiagnosticsStorage.configureAutoCleanup(root, false)
        listOf(appLog, pluginLog).forEach { file ->
            val records = DiagnosticsStorage.recent(file, Int.MAX_VALUE)
            assertEquals(limit + 4, records.size)
            assertEquals("entry 0\n", records.first())
        }
        DiagnosticsStorage.configureAutoCleanup(root, true)
        val app = DiagnosticsStorage.recent(appLog, Int.MAX_VALUE)
        val plugins = DiagnosticsStorage.recent(pluginLog, Int.MAX_VALUE)
        assertEquals(limit, app.size)
        assertEquals(limit, plugins.size)
        assertEquals("entry 4\n", app.first())
        assertEquals("entry 4\n", plugins.first())
        assertTrue(app.last().contains("reminder.latest"))
        assertTrue(plugins.last().endsWith("plugin.latest\nerror\n\tat frame\n"))
    }

    @Test fun queuedBurstsKeepTheNewestEventsAndDoNotSplitOrLeakExceptionDetails() {
        val sink = AppDiagnosticsFileSink(appLog)
        val limit = DiagnosticJournal.MAX_ENTRIES
        DiagnosticsStorage.configureAutoCleanup(root, true)
        for (start in 0 until limit + 128 step 128) {
            for (index in start until minOf(start + 128, limit + 128)) {
                sink.write(5, "Test", "sample:$index", "error token=fixture-$index\n\tat frame $index")
            }
            DiagnosticsStorage.afterPendingWrites { Unit }
        }
        val entries = DiagnosticsStorage.recent(appLog, Int.MAX_VALUE)
        assertEquals(limit, entries.size)
        entries.forEachIndexed { index, entry ->
            val expected = index + 128
            assertTrue(entry.endsWith("sample:$expected\nerror token=[redacted]\n\tat frame $expected\n"))
        }
    }

    @Test fun oldFilesMigrateOnceAndCanBeManuallyClearedWithAutoCleanupOff() {
        val isolated = object : ContextWrapper(context) {
            override fun getCacheDir() = root
        }
        DiagnosticsStorage.configureAutoCleanup(root, false)
        appLog.parentFile!!.mkdirs()
        appLog.resolveSibling("${appLog.name}.1").writeText("previous\n")
        appLog.writeText("older\n")
        val sink = AppDiagnosticsFileSink(appLog)
        sink.write(4, "Test", "current", null)
        DiagnosticsStorage.afterPendingWrites { DiagnosticsStorage.closeJournals(root) }
        sink.write(4, "Test", "latest", null)
        val entries = DiagnosticsStorage.recent(appLog, Int.MAX_VALUE)
        assertEquals(4, entries.size)
        assertEquals(listOf("previous\n", "older\n"), entries.take(2))
        val output = StringWriter()
        LogExporter.appendAppDiagnostics(output, appLog)
        assertTrue(output.toString().contains("latest"))
        assertTrue(runBlocking { LogExporter.clearLogs(isolated) })
        assertFalse(appLog.parentFile!!.exists())
        sink.write(4, "Test", "after clear", null)
        assertTrue(DiagnosticsStorage.recent(appLog, Int.MAX_VALUE).single().contains("after clear"))
    }
}
