package com.x500x.cursimple.feature.plugin

import androidx.test.platform.app.InstrumentationRegistry
import com.x500x.cursimple.feature.plugin.home.MAX_STORAGE_VALUE_CHARS
import com.x500x.cursimple.feature.plugin.home.PluginPageCodeException
import com.x500x.cursimple.feature.plugin.home.PluginPageStorage
import com.x500x.cursimple.feature.plugin.home.PluginHomeRefresh
import com.x500x.cursimple.feature.plugin.home.PluginHomeRun
import com.x500x.cursimple.core.plugin.install.InstalledPluginRecord
import com.x500x.cursimple.core.plugin.install.PluginInstallSource
import com.x500x.cursimple.core.plugin.manifest.PluginHomeSpec
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.plugin.manifest.PluginPermission
import com.x500x.cursimple.feature.plugin.extension.ExtensionRunMode
import com.x500x.cursimple.feature.plugin.home.runPluginPageScript
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class PluginPageStorageTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun refreshOutlivesThePageWaiterAndWritesToEncryptedStorage() = runBlocking {
        val id = "home-qa-${UUID.randomUUID()}"
        val record = InstalledPluginRecord(id, id, version = "1", versionCode = 1, storagePath = "",
            installedAt = "qa", source = PluginInstallSource.Local)
        val home = PluginHomeSpec("home.js", "home.html", "https://school.example.edu/home", "https://school.example.edu/login",
            backgroundRefresh = true)
        val manifest = PluginManifest(id, id, version = "1", versionCode = 1, entry = "main.js", home = home,
            allowedHosts = listOf("school.example.edu"),
            permissions = listOf(PluginPermission.NetworkFetch, PluginPermission.StoragePlugin))
        val storage = PluginPageStorage(context, id)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val empty = JsonObject(emptyMap())
        try {
            storage.set("state", "cached")
            val refresh = PluginHomeRefresh.start(context, record, manifest, "", "en", empty, isCurrent = { true }) { action, state ->
                when (action["homeRefresh"]) {
                    JsonPrimitive("read") -> {
                        assertNull(state)
                        started.complete(Unit)
                        release.await()
                        PluginHomeRun(empty, emptyMap())
                    }
                    else -> {
                        val saved = requireNotNull(state)
                        assertEquals(JsonPrimitive("cached"), saved["state"])
                        runPluginPageScript(context, manifest, """
                            export async function sync(ctx) {
                              if (ctx.state.get("state") !== "cached") throw new Error("Wrong snapshot");
                              if (location.host !== "cursimple-extension.invalid") throw new Error("Wrong origin");
                              ctx.state.set("state", "refreshed");
                              return {};
                            }
                        """.trimIndent(), ExtensionRunMode.Sync, action, "en", initialState = saved)
                    }
                }
            }
            withTimeout(5000) { started.await() }
            val pageWaiter = async { refresh.await() }
            pageWaiter.cancelAndJoin()
            assertEquals("cached", storage.get("state"))
            assertSame(refresh, PluginHomeRefresh.start(context, record, manifest, "", "en", empty, joinOnly = true))
            release.complete(Unit)
            withTimeout(12_000) { refresh.await() }
            assertEquals("refreshed", storage.get("state"))
            assertFalse(storage.replaceIfUnchanged("state", "cached", "stale"))
            assertEquals("refreshed", storage.get("state"))
        } finally {
            release.complete(Unit)
            storage.clear()
        }
    }

    @Test fun encryptedStoragePersistsAcrossInstancesAndIsolatesInstallations() {
        check(context.packageName == "com.x500x.cursimple.feature.plugin.test")
        val key = "page-qa-${UUID.randomUUID()}"
        val local = PluginPageStorage(context, "$key:local")
        val remote = PluginPageStorage(context, "$key:remote")
        try {
            local.set("state", "演示缓存 fixture-academic-result")
            assertEquals("演示缓存 fixture-academic-result", PluginPageStorage(context, "$key:local").get("state"))
            assertNull(remote.get("state"))
            val root = File(context.filesDir, "plugin-page-storage")
            assertTrue(root.listFiles().orEmpty().none { it.readBytes().toString(Charsets.UTF_8).contains("fixture-academic-result") })
            local.remove("state")
            assertNull(PluginPageStorage(context, "$key:local").get("state"))
        } finally {
            local.clear()
            remote.clear()
        }
    }

    @Test fun refusedOversizedWriteKeepsThePreviousCache() {
        val owner = "page-qa-${UUID.randomUUID()}"
        val storage = PluginPageStorage(context, owner)
        try {
            storage.set("state", "previous")
            assertThrows(PluginPageCodeException::class.java) {
                storage.set("state", "x".repeat(MAX_STORAGE_VALUE_CHARS + 1))
            }
            assertEquals("previous", PluginPageStorage(context, owner).get("state"))
        } finally {
            storage.clear()
        }
    }
}
