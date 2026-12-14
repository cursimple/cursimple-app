package com.x500x.cursimple.core.data

import java.lang.ref.WeakReference
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json

internal val storeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
internal val compactStoreJson = Json { ignoreUnknownKeys = true }

internal class SnapshotDecoder<T : Any>(private val json: Json, private val serializer: DeserializationStrategy<T>) {
    private var source: WeakReference<String>? = null
    private var value: WeakReference<T>? = null

    @Synchronized
    fun decode(raw: String): T {
        if (source?.get() == raw) value?.get()?.let { return it }
        val decoded = json.decodeFromString(serializer, raw)
        source = WeakReference(raw)
        value = WeakReference(decoded)
        return decoded
    }

    fun decodeOrNull(raw: String?): T? = raw?.let { runCatching { decode(it) }.getOrNull() }
}
