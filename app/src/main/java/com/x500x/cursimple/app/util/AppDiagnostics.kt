package com.x500x.cursimple.app.util

import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import android.content.Context
import android.util.Log
import com.x500x.cursimple.core.reminder.logging.ReminderLogSink
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

interface AppDiagnosticsSink {
    fun write(priority: Int, tag: String, message: String, throwableText: String?)
}

object AppDiagnosticsLogger {
    private const val TAG = "AppDiagnostics"

    @Volatile
    private var sink: AppDiagnosticsSink? = null

    fun setSink(sink: AppDiagnosticsSink?) {
        this.sink = sink
    }

    fun info(event: String, fields: Map<String, Any?> = emptyMap()) {
        log(Log.INFO, event, fields, null)
    }

    fun warn(event: String, fields: Map<String, Any?> = emptyMap(), error: Throwable? = null) {
        log(Log.WARN, event, fields, error)
    }

    fun error(event: String, fields: Map<String, Any?> = emptyMap(), error: Throwable? = null) {
        log(Log.ERROR, event, fields, error)
    }

    private fun log(priority: Int, event: String, fields: Map<String, Any?>, error: Throwable?) {
        val message = DiagnosticRedaction.message(event, fields, error)
        val throwableText = error?.toStackTraceText()?.let(DiagnosticRedaction::text)
        runCatching {
            Log.println(priority, TAG, message)
            if (!throwableText.isNullOrBlank()) {
                Log.println(priority, TAG, throwableText)
            }
        }
        sink?.let { currentSink ->
            runCatching {
                currentSink.write(priority, TAG, message, throwableText)
            }
        }
    }

    private fun Throwable.toStackTraceText(): String {
        val writer = StringWriter()
        printStackTrace(PrintWriter(writer))
        return writer.toString()
    }
}

class AppDiagnosticsFileSink(
    private val file: File,
) : AppDiagnosticsSink, ReminderLogSink {

    constructor(context: Context) : this(appDiagnosticsFile(context))

    override fun write(priority: Int, tag: String, message: String, throwableText: String?) {
        DiagnosticsStorage.enqueue(file, priority, tag, message, throwableText)
    }

    companion object {
        const val LOG_DIR_NAME = "app-logs"
        const val LOG_FILE_NAME = "app-diagnostics.log"

        fun appDiagnosticsFile(context: Context): File {
            return appDiagnosticsFile(context.cacheDir)
        }

        fun appDiagnosticsFile(cacheDir: File): File {
            return File(File(cacheDir, LOG_DIR_NAME), LOG_FILE_NAME)
        }
    }
}
