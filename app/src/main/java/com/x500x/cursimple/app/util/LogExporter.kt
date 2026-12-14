package com.x500x.cursimple.app.util

import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringWriter
import java.io.Writer
import java.io.BufferedReader
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import com.x500x.cursimple.R

object LogExporter {
    private val exportFiles = Mutex()

    /**
     * Export current-process logcat to cache/logs and return a share Intent; null on failure.
     */
    suspend fun exportRecentLogs(context: Context): Intent? = withContext(Dispatchers.IO) {
        val file = exportFiles.withLock { collectLogs(context) } ?: return@withContext null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.log_export_share_subject, file.name))
            clipData = ClipData.newUri(context.contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun clearLogs(context: Context): Boolean = withContext(Dispatchers.IO) {
        exportFiles.withLock {
            runCatching {
                DiagnosticsStorage.afterPendingWrites {
                    DiagnosticsStorage.closeJournals(context.cacheDir)
                    clearLogFiles(context.cacheDir)
                }
            }.getOrDefault(false)
        }
    }

    suspend fun clearExpiredLogs(context: Context): Boolean = withContext(Dispatchers.IO) {
        AppDiagnosticsLogger.info("log.cleanup.periodic.start")
        val cleared = exportFiles.withLock {
            runCatching {
                DiagnosticsStorage.afterPendingWrites {
                    if (!LogCleanupScheduler.isEnabled(context)) return@afterPendingWrites true
                    DiagnosticsStorage.trim(context.cacheDir)
                    cleanupExpiredExports(context.cacheDir)
                }
            }.getOrDefault(false)
        }
        AppDiagnosticsLogger.info("log.cleanup.periodic.finish", mapOf("succeeded" to cleared))
        cleared
    }

    private fun collectLogs(context: Context): File? = runCatching {
        AppDiagnosticsLogger.info("log.export.start")
        val dir = File(context.cacheDir, "logs").apply { mkdirs() }
        val timestamp = java.time.Instant.now().toString()
        val pid = Process.myPid().toString()
        val target = File.createTempFile("app-log-", ".txt", dir)
        try {
            target.bufferedWriter().use { writer ->
                writer.appendLine("# CurSimple log dump")
                writer.appendLine("# pid=$pid time=$timestamp")
                writer.appendLine("# device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                writer.appendLine("# android=${android.os.Build.VERSION.RELEASE} (sdk=${android.os.Build.VERSION.SDK_INT})")
                writer.appendLine("# app=${context.packageName} version=${com.x500x.cursimple.BuildConfig.VERSION_NAME} (${com.x500x.cursimple.BuildConfig.VERSION_CODE})")
                writer.appendLine("# notice_diagnostics=receipt-v2")
                writer.appendLine("# includes app and plugin diagnostics")
                writer.appendLine("# Scope: app process and app-owned notification records; SystemUI logs are not included.")
                appendNoticeTests(writer, context)
                appendAppDiagnostics(writer, AppDiagnosticsFileSink.appDiagnosticsFile(context))
                appendPluginDiagnostics(writer, PluginFileLogSink.pluginDiagnosticsFile(context))
                writer.appendLine()
                writer.appendLine("# ----")
                writer.appendLine("# Logcat")
                appendLogcat(writer, pid)
            }
        } catch (failure: Exception) {
            target.delete()
            throw failure
        }
        AppDiagnosticsLogger.info("log.export.finish", mapOf("bytes" to target.length()))
        target
    }.onFailure {
        AppDiagnosticsLogger.error("log.export.failure", error = it)
    }.getOrNull()

    internal fun logcatCommand(pid: String): List<String> {
        return listOf(
            "logcat",
            "-d",
            "--pid=$pid",
            "-v",
            "time",
            "-t",
            "3000",
        )
    }

    private fun appendLogcat(writer: Writer, pid: String) {
        val process = try {
            ProcessBuilder(logcatCommand(pid)).redirectErrorStream(true).start()
        } catch (_: java.io.IOException) {
            writer.appendLine("# Logcat is unavailable on this device.")
            return
        }
        val readOutput = FutureTask {
            val output = StringWriter()
            process.inputStream.bufferedReader().use { copySafeLines(it, output, MAX_SECTION_CHARS) }
            output.toString()
        }
        try {
            Thread(readOutput, "cursimple-logcat-export").apply {
                isDaemon = true
                start()
            }
            writer.append(readOutput.get(4, TimeUnit.SECONDS))
        } catch (_: TimeoutException) {
            writer.appendLine("# Logcat collection timed out.")
        } catch (_: ExecutionException) {
            writer.appendLine("# Logcat is unavailable on this device.")
        } finally {
            readOutput.cancel(true)
            process.destroy()
        }
    }

    internal fun appendNoticeTests(writer: Writer, context: Context) {
        writer.appendLine()
        writer.appendLine("# Notification display snapshot at ${System.currentTimeMillis()}")
        com.x500x.cursimple.app.notice.NoticeDisplayTarget.entries.forEach { target ->
            runCatching { writer.appendLine(DiagnosticRedaction.text(com.x500x.cursimple.app.notice.NoticeDisplayTests.report(context, target))) }
                .onFailure { writer.appendLine("# $target snapshot unavailable: ${it.javaClass.simpleName}") }
            writer.appendLine()
        }
    }

    internal fun appendAppDiagnostics(writer: Writer, appLogFile: File) {
        appendDiagnosticsSection(
            writer = writer,
            title = "App diagnostics",
            missingMessage = "No app-owned diagnostics log is available.",
            logFile = appLogFile,
        )
    }

    internal fun appendPluginDiagnostics(writer: Writer, pluginLogFile: File) {
        appendDiagnosticsSection(
            writer = writer,
            title = "Plugin diagnostics",
            missingMessage = "No app-owned plugin diagnostics log is available.",
            logFile = pluginLogFile,
        )
    }

    private fun appendDiagnosticsSection(
        writer: Writer,
        title: String,
        missingMessage: String,
        logFile: File,
    ) {
        writer.appendLine()
        writer.appendLine("# ----")
        writer.appendLine("# $title")
        val entries = runCatching { DiagnosticsStorage.recent(logFile, MAX_DIAGNOSTIC_CHARS) }.getOrElse {
            writer.appendLine("# App-owned diagnostics temporarily unavailable.")
            return
        }
        if (entries.isEmpty()) {
            writer.appendLine("# $missingMessage")
            return
        }
        entries.forEach { writer.append(DiagnosticRedaction.text(it)) }
    }

    private fun copySafeLines(reader: BufferedReader, writer: Writer, limit: Int) {
        var remaining = limit
        while (remaining > 0) {
            val line = reader.readLine() ?: return
            writer.appendLine(DiagnosticRedaction.text(line).take(remaining))
            remaining -= line.length + 1
        }
        writer.appendLine("# Section length limit reached.")
    }

    internal fun clearLogFiles(cacheDir: File): Boolean = runCatching {
        val exportedLogsDir = File(cacheDir, "logs")
        val appLogsDir = File(cacheDir, AppDiagnosticsFileSink.LOG_DIR_NAME)
        val pluginLogsDir = File(cacheDir, PluginFileLogSink.LOG_DIR_NAME)
        val exportedLogsCleared = !exportedLogsDir.exists() || exportedLogsDir.deleteRecursively()
        val appLogsCleared = !appLogsDir.exists() || appLogsDir.deleteRecursively()
        val pluginLogsCleared = !pluginLogsDir.exists() || pluginLogsDir.deleteRecursively()
        exportedLogsCleared && appLogsCleared && pluginLogsCleared
    }.getOrDefault(false)

    internal fun cleanupExpiredExports(
        cacheDir: File,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean = runCatching {
        val exports = File(cacheDir, "logs")
        if (!exports.exists()) return@runCatching true
        val files = exports.listFiles() ?: return@runCatching false
        var success = true
        files.forEach { file ->
            if (file.isFile && nowMillis - file.lastModified() >= EXPORT_RETENTION_MILLIS && !file.delete()) {
                success = false
            }
        }
        success
    }.getOrDefault(false)

    private val EXPORT_RETENTION_MILLIS = TimeUnit.DAYS.toMillis(3)
    private const val MAX_DIAGNOSTIC_CHARS = 4 * 1024 * 1024
    private const val MAX_SECTION_CHARS = 768 * 1024
}
