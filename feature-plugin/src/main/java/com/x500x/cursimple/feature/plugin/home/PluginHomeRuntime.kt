package com.x500x.cursimple.feature.plugin.home

import android.content.Context
import com.x500x.cursimple.core.plugin.manifest.PluginManifest
import com.x500x.cursimple.core.plugin.manifest.PluginPermission
import com.x500x.cursimple.feature.plugin.extension.ExtensionFailureKind
import com.x500x.cursimple.feature.plugin.extension.ExtensionRunMode
import com.x500x.cursimple.feature.plugin.extension.ExtensionRunRequest
import com.x500x.cursimple.feature.plugin.extension.ExtensionRunResult
import com.x500x.cursimple.feature.plugin.extension.ExtensionRuntime
import com.x500x.cursimple.feature.plugin.extension.ExtensionUrls
import java.net.URI
import kotlinx.serialization.json.*

/** A page-script run the runtime could not complete. [kind] says which kind of failure it was. */
internal class PluginPageRunException(val kind: ExtensionFailureKind, message: String) : IllegalStateException(message)

internal data class PluginHomeRun(val result: JsonObject, val state: Map<String, JsonElement>)

internal fun pluginHomeRunError(error: PluginPageRunException): String = when (error.kind) {
    ExtensionFailureKind.Unreachable -> "unreachable"
    ExtensionFailureKind.Timeout -> "timeout"
    ExtensionFailureKind.Script -> "script"
}

/**
 * Runs one function of the plugin's page script ([mode]) with the page's [action], and returns what it returns.
 * [capturedPage] is the sign-in page the user saved, when the plugin asked for it; the host does not parse it.
 */
internal suspend fun runPluginPageScript(
    context: Context,
    manifest: PluginManifest,
    script: String,
    mode: ExtensionRunMode,
    action: JsonObject,
    language: String,
    capturedPage: String? = null,
    initialState: JsonObject? = null,
): PluginHomeRun {
    val home = requireNotNull(manifest.home)
    require(PluginPermission.NetworkFetch in manifest.permissions && PluginPermission.StoragePlugin in manifest.permissions)
    require(ExtensionUrls.isAllowed(home.runUrl, manifest.allowedHosts))
    require(capturedPage == null || capturedPage.toByteArray().size <= 512 * 1024)
    val input = if (capturedPage == null) action else JsonObject(action + ("pageHtml" to JsonPrimitive(capturedPage)))
    val batchRead = action.stringField("homeRefresh") == "read" || "sectionIds" in action
    val login = runCatching { URI(home.loginUrl) }.getOrNull()
    val portal = URI(home.runUrl)
    val result = ExtensionRuntime(context).run(ExtensionRunRequest(
        pluginId = manifest.id,
        mode = mode,
        url = home.runUrl,
        entrySource = script,
        allowedHosts = manifest.allowedHosts,
        permissions = if (initialState == null) manifest.permissions.map { it.id }.toSet() else emptySet(),
        userAgent = manifest.userAgent,
        settings = buildJsonObject { put("language", language) },
        state = initialState ?: JsonObject(emptyMap()),
        action = input,
        isolated = capturedPage != null || initialState != null,
        waitForRunUrl = capturedPage == null && initialState == null,
        failOnBlockedRedirect = batchRead,
        loginRedirect = if (batchRead) { url ->
            val current = runCatching { URI(url) }.getOrNull()
            current != null && (
                login != null && current.host.equals(login.host, ignoreCase = true) && current.port == login.port ||
                    current.host.equals(portal.host, ignoreCase = true) && current.port == portal.port &&
                    LOGIN_PATH.containsMatchIn(current.path.orEmpty())
                )
        } else null,
        timeoutMs = when {
            initialState != null -> 8000
            action.stringField("homeRefresh") == "read" -> manifest.limits.timeoutMs.coerceIn(10_000, 38_000)
            else -> manifest.limits.timeoutMs.coerceIn(10_000, 90_000)
        },
        maxOutputBytes = if (initialState == null) manifest.limits.maxOutputBytes.coerceIn(64 * 1024, 4 * 1024 * 1024)
            else MAX_PAGE_REQUEST_CHARS,
    ))
    return when (result) {
        is ExtensionRunResult.Completed -> PluginHomeRun(result.result, result.state)
        is ExtensionRunResult.Failed -> throw PluginPageRunException(result.kind, result.message)
    }
}

private val LOGIN_PATH = Regex("""/(?:local)?login(?:\.action)?(?:;|$)|/(?:sso|cas)(?:/|$)""", RegexOption.IGNORE_CASE)
