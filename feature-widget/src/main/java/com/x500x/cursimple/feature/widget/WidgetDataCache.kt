package com.x500x.cursimple.feature.widget

internal const val WIDGET_SHARED_CACHE_KEY = 0

/** A launcher can request several list adapters after all their headers were rendered. */
internal class WidgetDataCache<T : Any>(
    private val ttlNanos: Long = DEFAULT_TTL_NANOS,
    private val capacity: Int = 1,
) {
    private class Entry<T>(val atNanos: Long, val value: T)
    private val entries = LinkedHashMap<Int, Entry<T>>(capacity)

    @Synchronized
    fun get(key: Int, nowNanos: Long): T? {
        val current = entries[key] ?: return null
        if (nowNanos - current.atNanos in 0 until ttlNanos) return current.value
        entries.remove(key)
        return null
    }

    @Synchronized
    fun put(key: Int, nowNanos: Long, value: T) {
        entries.remove(key)
        entries[key] = Entry(nowNanos, value)
        if (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized
    fun clear() = entries.clear()

    companion object {
        const val DEFAULT_TTL_NANOS: Long = 5_000_000_000L
    }
}
