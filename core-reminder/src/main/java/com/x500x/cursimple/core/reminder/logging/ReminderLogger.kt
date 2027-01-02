package com.x500x.cursimple.core.reminder.logging

import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import android.util.Log
import java.io.PrintWriter
import java.io.StringWriter

interface ReminderLogSink {
    fun write(priority: Int, tag: String, message: String, throwableText: String?)
}

object ReminderLogger {
    private const val TAG = "ReminderDiagnostics"

    @Volatile
    private var sink: ReminderLogSink? = null

    fun setSink(sink: ReminderLogSink?) {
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
