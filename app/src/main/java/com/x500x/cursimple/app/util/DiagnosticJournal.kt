package com.x500x.cursimple.app.util

import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction
import com.x500x.cursimple.core.kernel.logging.DiagnosticRedaction
import java.io.Closeable
import java.io.File

internal class DiagnosticJournal(logFile: File) : Closeable {
    private val database: SQLiteDatabase

    init {
        val file = databaseFile(logFile)
        file.parentFile?.mkdirs()
        database = SQLiteDatabase.openDatabase(
            file.path,
            null,
            SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
        )
        try {
            if (database.version == 0) {
                database.execSQL("PRAGMA auto_vacuum=FULL")
                database.transaction {
                    execSQL("CREATE TABLE records (id INTEGER PRIMARY KEY, entry TEXT NOT NULL)")
                    insert(legacyEntries(logFile).map(DiagnosticRedaction::text))
                    version = 1
                }
                legacyFiles(logFile).forEach { it.delete() }
            }
        } catch (error: Throwable) {
            database.close()
            throw error
        }
    }

    fun append(entries: List<String>, autoCleanup: Boolean?) {
        database.transaction {
            insert(entries)
            if (autoCleanup == true) trim()
        }
    }

    private fun insert(entries: List<String>) {
        if (entries.isEmpty()) return
        database.compileStatement("INSERT INTO records (entry) VALUES (?)").use { statement ->
            entries.forEach { entry ->
                statement.bindString(1, entry)
                statement.executeInsert()
            }
        }
    }

    fun trim() {
        database.execSQL("DELETE FROM records WHERE id <= (SELECT MAX(id) FROM records) - $MAX_ENTRIES")
    }

    fun recent(maxChars: Int): List<String> = recentEntries(maxChars) { accept ->
        // SQLiteCursor counts the full result on first access. Stop paging at the export limit.
        var through = Long.MAX_VALUE
        while (true) {
            database.rawQuery(
                "SELECT id, entry FROM records WHERE id <= ? ORDER BY id DESC LIMIT $PAGE_SIZE",
                arrayOf(through.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    if (!accept(cursor.getString(1))) return@recentEntries
                    if (cursor.position == PAGE_SIZE - 1) through = cursor.getLong(0) - 1
                }
                if (cursor.count < PAGE_SIZE) return@recentEntries
            }
        }
    }

    override fun close() = database.close()

    companion object {
        const val MAX_ENTRIES = 10_000
        private const val PAGE_SIZE = 256
        private val header = Regex("""^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}(?:\.\d+)?Z? (?:[VDIWEA]|\d+)/""")

        fun databaseFile(logFile: File): File = logFile.resolveSibling("${logFile.name}.db")

        private fun legacyFiles(logFile: File) = listOf(logFile.resolveSibling("${logFile.name}.1"), logFile)

        fun legacyEntries(logFile: File): List<String> = buildList {
            legacyFiles(logFile).filter(File::isFile).forEach { source ->
                val entry = StringBuilder()
                source.forEachLine { line ->
                    if (entry.isNotEmpty() && header.containsMatchIn(line)) {
                        add(entry.toString())
                        entry.clear()
                    }
                    entry.appendLine(line)
                }
                if (entry.isNotEmpty()) add(entry.toString())
            }
        }

        fun recentEntries(maxChars: Int, readNewestFirst: ((String) -> Boolean) -> Unit): List<String> {
            val entries = ArrayList<String>()
            var remaining = maxChars
            readNewestFirst { entry ->
                if (entry.length > remaining) {
                    entries.add("# Earlier diagnostics omitted due to the export size limit.\n")
                    false
                } else {
                    entries.add(entry)
                    remaining -= entry.length
                    true
                }
            }
            entries.reverse()
            return entries
        }
    }
}
