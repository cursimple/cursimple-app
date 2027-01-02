package com.x500x.cursimple.core.plugin.logging

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong

/** Only copy the ring when a reader needs it. A burst can invalidate the viewer once per frame. */
class PluginLogBuffer(private val capacity: Int = DEFAULT_CAPACITY) {
    private val lock = Any()
    private val entries = ArrayDeque<PluginLogEntry>(capacity)
    private val nextSequence = AtomicLong(0L)
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    fun add(entry: PluginLogEntry) {
        synchronized(lock) {
            if (entries.size >= capacity) {
                entries.removeFirst()
            }
            entries.addLast(entry)
            _revision.value++
        }
    }

    fun nextSequence(): Long = nextSequence.incrementAndGet()

    fun snapshot(): List<PluginLogEntry> = synchronized(lock) { entries.toTypedArray().asList() }

    fun recentForPlugin(pluginId: String, limit: Int): List<PluginLogEntry> = synchronized(lock) {
        require(limit >= 0)
        val result = ArrayList<PluginLogEntry>(minOf(limit, entries.size))
        val iterator = entries.descendingIterator()
        while (result.size < limit && iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.pluginId == pluginId) result.add(entry)
        }
        result.reverse()
        result
    }

    fun clear() {
        synchronized(lock) {
            if (entries.isEmpty()) return
            entries.clear()
            _revision.value++
        }
    }

    companion object {
        const val DEFAULT_CAPACITY = 2000
        val instance: PluginLogBuffer by lazy { PluginLogBuffer() }
    }
}
