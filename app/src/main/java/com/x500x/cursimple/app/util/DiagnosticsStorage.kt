package com.x500x.cursimple.app.util

import android.util.Log
import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import java.io.File
import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Shared file writer for app, reminder and plugin logs. Keep disk I/O off their caller threads. */
internal object DiagnosticsStorage {
    private const val MAX_RECORD_CHARS = 12_000
    private const val MAX_BATCH_SIZE = 64
    private val journals = mutableMapOf<File, DiagnosticJournal>()
    private val pendingTrim = AtomicReference<File?>()
    // Startup events may arrive before the saved setting. Never trim until it is known.
    @Volatile
    private var autoCleanup: Boolean? = null

    private val dropped = AtomicInteger()
    private val worker = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(256),
        { task -> Thread(task, "cursimple-diagnostics").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy(),
    )
    private class LogWrite(private val file: File, private val entry: String, val priority: Int) : Runnable {
        override fun run() {
            val entries = arrayListOf(entry)
            while (entries.size < MAX_BATCH_SIZE) {
                val next = worker.queue.peek() as? LogWrite ?: break
                if (next.file != file || !worker.queue.remove(next)) break
                entries.add(next.entry)
            }
            val count = dropped.getAndSet(0)
            if (count > 0) entries[0] = "# Diagnostics dropped $count records\n${entries[0]}"
            runCatching { journal(file).append(entries, autoCleanup) }
                .onFailure { dropped.addAndGet(count + entries.size) }
            if (pendingTrim.get() != null) trimIfRequested()
        }
    }

    fun enqueue(file: File, priority: Int, tag: String, message: String, throwable: String?) {
        val entry = buildString {
            append(Instant.now()).append(' ').append(level(priority)).append('/')
            append(DiagnosticRedaction.text(tag).take(80)).append(": ")
            appendLine(DiagnosticRedaction.text(message).take(MAX_RECORD_CHARS))
            if (!throwable.isNullOrBlank()) appendLine(DiagnosticRedaction.text(throwable).take(MAX_RECORD_CHARS).trimEnd())
        }
        val write = LogWrite(file, entry, priority)
        try {
            worker.execute(write)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            val low = if (priority >= Log.WARN) worker.queue.firstOrNull { it is LogWrite && it.priority < Log.WARN } else null
            if (low != null && worker.queue.remove(low)) {
                dropped.incrementAndGet()
                runCatching { worker.execute(write) }
                    .onFailure { dropped.incrementAndGet() }
            } else dropped.incrementAndGet()
        }
    }

    fun configureAutoCleanup(cacheDir: File, enabled: Boolean) {
        autoCleanup = enabled
        pendingTrim.set(cacheDir.takeIf { enabled })
        if (enabled) {
            worker.prestartCoreThread()
            worker.queue.offer(::trimIfRequested)
        }
    }

    private fun trimIfRequested() {
        val cacheDir = pendingTrim.getAndSet(null) ?: return
        runCatching { trim(cacheDir) }.onFailure { Log.w("Diagnostics", "Log cleanup failed: ${it.javaClass.simpleName}") }
    }

    private fun files(cacheDir: File) = listOf(
        AppDiagnosticsFileSink.appDiagnosticsFile(cacheDir),
        PluginFileLogSink.pluginDiagnosticsFile(cacheDir),
    )

    fun trim(cacheDir: File) {
        files(cacheDir).forEach { file ->
            if (autoCleanup == true && file.parentFile?.isDirectory == true) journal(file).trim()
        }
    }

    fun closeJournals(cacheDir: File) {
        files(cacheDir).forEach { journals.remove(it)?.close() }
    }

    fun recent(file: File, maxChars: Int): List<String> = afterPendingWrites {
        if (DiagnosticJournal.databaseFile(file).isFile) {
            journal(file).recent(maxChars)
        } else {
            DiagnosticJournal.recentEntries(maxChars) { accept ->
                for (entry in DiagnosticJournal.legacyEntries(file).asReversed()) if (!accept(entry)) break
            }
        }
    }

    fun <T> afterPendingWrites(action: () -> T): T {
        val task = java.util.concurrent.FutureTask(java.util.concurrent.Callable<T> { action() })
        // Export and clear are user operations and may wait for a slot on an I/O thread.
        worker.prestartCoreThread()
        check(worker.queue.offer(task, 5, TimeUnit.SECONDS)) { "Diagnostics writer is busy" }
        return try { task.get(10, TimeUnit.SECONDS) } finally { task.cancel(false) }
    }

    private fun journal(file: File): DiagnosticJournal {
        if (!DiagnosticJournal.databaseFile(file).isFile) journals.remove(file)?.close()
        return journals.getOrPut(file) { DiagnosticJournal(file) }
    }

    private fun level(priority: Int): String = when (priority) {
        Log.VERBOSE -> "V"
        Log.DEBUG -> "D"
        Log.INFO -> "I"
        Log.WARN -> "W"
        Log.ERROR -> "E"
        Log.ASSERT -> "A"
        else -> priority.toString()
    }
}
