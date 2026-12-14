package com.x500x.cursimple.app.util

import android.content.Context
import com.x500x.cursimple.core.plugin.logging.PluginLogSink
import java.io.File

class PluginFileLogSink(
    private val file: File,
) : PluginLogSink {

    constructor(context: Context) : this(pluginDiagnosticsFile(context))

    override fun write(priority: Int, tag: String, message: String, throwableText: String?) {
        DiagnosticsStorage.enqueue(file, priority, tag, message, throwableText)
    }

    companion object {
        const val LOG_DIR_NAME = "plugin-logs"
        const val LOG_FILE_NAME = "plugin-diagnostics.log"

        fun pluginDiagnosticsFile(context: Context): File {
            return pluginDiagnosticsFile(context.cacheDir)
        }

        fun pluginDiagnosticsFile(cacheDir: File): File {
            return File(File(cacheDir, LOG_DIR_NAME), LOG_FILE_NAME)
        }
    }
}
