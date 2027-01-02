package com.x500x.cursimple.core.data

import java.util.IdentityHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.Json

internal val storeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
internal val compactStoreJson = Json { ignoreUnknownKeys = true }

/** Keep only the last catalog of this collector. A change to one term leaves other terms decoded. */
internal fun <T> Flow<Map<String, String?>>.decodeTermCatalog(decode: (String?) -> T): Flow<Map<String, T>> = flow {
    var previous: Map<String, String?> = emptyMap()
    var decoded: Map<String, T> = emptyMap()
    collect { sources ->
        val next = sources.mapValues { (id, raw) ->
            if (previous.containsKey(id) && previous[id] == raw) decoded.getValue(id) else decode(raw)
        }
        previous = sources
        decoded = next
        emit(next)
    }
}

internal class SnapshotDecoder<T : Any>(private val json: Json, private val serializer: DeserializationStrategy<T>) {
    fun decode(raw: String): T = SnapshotCache.decode(json, serializer, raw)

    fun decodeOrNull(raw: String?): T? = raw?.let { runCatching { decode(it) }.getOrNull() }
}

/**
 * One parsed value per Json instance and schema. A new repository still hits when the stored
 * text is the same object, or the same characters under a new object.
 */
private object SnapshotCache {
    private class Slot(var source: String? = null, var value: Any? = null)

    private val lock = Any()
    private val slots = IdentityHashMap<Json, HashMap<String, Slot>>()
    private val descriptorKeys = IdentityHashMap<SerialDescriptor, String>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> decode(json: Json, serializer: DeserializationStrategy<T>, raw: String): T {
        synchronized(lock) {
            val schema = descriptorKey(serializer.descriptor)
            val slot = slots.getOrPut(json) { HashMap() }.getOrPut(schema) { Slot() }
            if (slot.source === raw || slot.source == raw) {
                slot.source = raw
                (slot.value as? T)?.let { return it }
            }
            val decoded = json.decodeFromString(serializer, raw)
            slot.source = raw
            slot.value = decoded
            return decoded
        }
    }

    private fun descriptorKey(descriptor: SerialDescriptor): String {
        descriptorKeys[descriptor]?.let { return it }
        val key = buildString { writeDescriptor(descriptor, 0) }
        descriptorKeys[descriptor] = key
        return key
    }

    private fun StringBuilder.writeDescriptor(descriptor: SerialDescriptor, depth: Int) {
        append(descriptor.serialName)
        append('(')
        if (depth < 8) {
            for (index in 0 until descriptor.elementsCount) {
                if (index > 0) append(',')
                append(descriptor.getElementName(index))
                append(':')
                writeDescriptor(descriptor.getElementDescriptor(index), depth + 1)
            }
        }
        append(')')
    }
}

/** Holiday indexes stay with the parsed lists. The built-in switch is part of the key. */
internal class HolidaySettingsSlot<T : Any> {
    private var json: Json? = null
    private var builtIn: Boolean? = null
    private var entries: String? = null
    private var synced: String? = null
    private var value: T? = null

    fun get(
        json: Json,
        builtInEnabled: Boolean,
        entriesRaw: String?,
        syncedRaw: String?,
        parse: () -> T,
    ): T = synchronized(this) {
        if (this.json === json && builtIn == builtInEnabled && entries == entriesRaw && synced == syncedRaw) {
            value?.let {
                entries = entriesRaw
                synced = syncedRaw
                return it
            }
        }
        parse().also {
            this.json = json
            builtIn = builtInEnabled
            entries = entriesRaw
            synced = syncedRaw
            value = it
        }
    }
}
