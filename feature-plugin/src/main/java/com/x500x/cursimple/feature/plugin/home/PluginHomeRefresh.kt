package com.x500x.cursimple.feature.plugin.home

import android.content.Context
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.plugin.storage.PluginFileStore
import com.x500x.cursimple.feature.plugin.extension.ExtensionRunMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Runs an opted-in home script, storing its opaque snapshot even when the UI leaves. */
object PluginHomeRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private data class Pending(
        val job: Deferred<JsonObject>,
        /** Null is a full refresh. */
        val sections: Set<String>?,
    )
    private val pending = mutableMapOf<String, Pending>()
    private const val STATE = "state"
    private const val ATTEMPT = "homeRefreshAttempt"
    private const val INTERVAL_MS = 60 * 60_000L

    internal fun owner(record: InstalledPluginRecord) = record.pluginId.substringBefore(":local")

    internal fun isRefreshing(record: InstalledPluginRecord): Boolean =
        synchronized(lock) { pending[owner(record)]?.job?.isCompleted == false }

    internal fun start(
        context: Context,
        record: InstalledPluginRecord,
        manifest: PluginManifest,
        script: String,
        language: String,
        action: JsonObject,
        periodic: Boolean = false,
        joinOnly: Boolean = false,
        automatic: Boolean = false,
        isCurrent: suspend () -> Boolean = { File(record.storagePath).isDirectory },
        run: suspend (JsonObject, JsonObject?) -> PluginHomeRun = { request, state ->
            runPluginPageScript(context, manifest, script, ExtensionRunMode.Sync, request, language, initialState = state)
        },
    ): Deferred<JsonObject> = synchronized(lock) {
        require(manifest.home?.backgroundRefresh == true)
        val owner = owner(record)
        val sections = (action["sectionIds"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }?.toSet()
        val active = pending[owner]?.takeUnless { it.job.isCompleted }
        val coversRequested = active == null || active.sections == null ||
            sections != null && active.sections.containsAll(sections)
        if (active != null && (periodic || automatic || joinOnly || coversRequested)) return@synchronized active.job
        if (joinOnly) return@synchronized CompletableDeferred(JsonObject(emptyMap()))
        val appContext = context.applicationContext
        val job = scope.async {
            // A manual query for a different section must not be lost behind an automatic batch.
            if (active != null) {
                try {
                    active.job.await()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A failed prior query does not prevent an explicit retry.
                }
            }
            val storage = PluginPageStorage(appContext, owner)
            if (!isCurrent()) return@async JsonObject(emptyMap())
            val previous = storage.get(STATE) ?: return@async JsonObject(emptyMap())
            val now = System.currentTimeMillis()
            val last = storage.get(ATTEMPT)?.toLongOrNull() ?: 0L
            if (periodic || automatic) {
                if (periodic && last == 0L) return@async JsonObject(emptyMap())
                if (last < 0 || now - last < INTERVAL_MS) return@async JsonObject(emptyMap())
            }
            // A successful single-section read must not postpone the rest of the periodic batch.
            if (sections == null || periodic || automatic || last <= 0L) {
                storage.set(ATTEMPT, now.toString())
            }
            val input = JsonObject(action + ("homeRefresh" to JsonPrimitive("read")))
            val output = try {
                val result = run(input, null).result
                if (!isCurrent()) return@async JsonObject(emptyMap())
                // Run the merge on a local, network-disabled origin so cached accounts never reach the portal.
                val merge = buildJsonObject {
                    put("homeRefresh", "merge")
                    put("snapshot", result)
                }
                run(merge, buildJsonObject { put(STATE, previous) })
            } catch (failure: PluginPageRunException) {
                throw PluginPageCodeException(pluginHomeRunError(failure), failure.message.orEmpty())
            }
            if (!isCurrent()) return@async JsonObject(emptyMap())
            val next = (output.state[STATE] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: previous
            if (!storage.replaceIfUnchanged(STATE, previous, next)) throw PluginPageCodeException("account_changed")
            if ((output.result["pause"] as? JsonPrimitive)?.booleanOrNull == true) storage.set(ATTEMPT, "-1")
            output.result
        }
        pending[owner] = Pending(job, sections)
        job.invokeOnCompletion {
            synchronized(lock) { if (pending[owner]?.job === job) pending.remove(owner) }
        }
        job
    }

    /** Starts a fresh background read right after a timetable login succeeds for an existing snapshot. */
    suspend fun refreshAfterLogin(
        context: Context,
        record: InstalledPluginRecord,
        language: String,
        isCurrent: suspend () -> Boolean,
    ) {
        val appContext = context.applicationContext
        try {
            withContext(Dispatchers.IO) {
                val store = PluginFileStore(appContext)
                val manifest = store.loadManifest(record)
                val home = manifest.home?.takeIf { it.backgroundRefresh } ?: return@withContext
                val storage = PluginPageStorage(appContext, owner(record))
                if (storage.get(STATE) == null) return@withContext
                start(appContext, record, manifest, store.readText(record, home.entry), language,
                    JsonObject(emptyMap()), isCurrent = isCurrent).await()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Best-effort prefetch; opening the plugin home retries or keeps the last readable snapshot.
        }
    }

    /** Called by the existing network-constrained worker for currently enabled installations. */
    suspend fun refreshDue(
        context: Context,
        record: InstalledPluginRecord,
        language: String,
        isCurrent: suspend () -> Boolean,
    ) {
        val appContext = context.applicationContext
        try {
            withContext(Dispatchers.IO) {
                val store = PluginFileStore(appContext)
                val manifest = store.loadManifest(record)
                val home = manifest.home?.takeIf { it.backgroundRefresh } ?: return@withContext
                val storage = PluginPageStorage(appContext, owner(record))
                val last = storage.get(ATTEMPT)?.toLongOrNull() ?: return@withContext
                if (last < 0 || System.currentTimeMillis() - last < INTERVAL_MS) return@withContext
                start(appContext, record, manifest, store.readText(record, home.entry), language,
                    JsonObject(emptyMap()), periodic = true, isCurrent = isCurrent).await()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The attempt time throttles future runs; the last readable snapshot is preserved.
        }
    }
}
