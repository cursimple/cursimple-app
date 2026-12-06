package com.x500x.cursimple.feature.plugin

import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.Locale

private val HOST_PATTERN = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

/**
 * Origin rules for a host allowlist: each host, and its subdomains, over https only.
 * Invalid entries are dropped rather than widened.
 */
internal fun hostOriginRules(hosts: Collection<String>): Set<String> =
    hosts.asSequence()
        .map { it.trim().trimEnd('.').lowercase(Locale.ROOT) }
        .filter { HOST_PATTERN.matches(it) }
        .flatMap { sequenceOf("https://$it", "https://*.$it") }
        .toSet()

/**
 * Expose a message channel to the top frame of origins matching [originRules] only.
 * Unlike addJavascriptInterface, this never reaches cross-origin iframes. Returns false
 * when the WebView lacks the feature or the rules are rejected, so callers fail closed.
 * [onMessage] runs on the main thread.
 */
internal fun WebView.installMainFrameMessageBridge(
    name: String,
    originRules: Set<String>,
    onMessage: (message: String, reply: JavaScriptReplyProxy) -> Unit,
): Boolean {
    if (originRules.isEmpty()) return false
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return false
    // Re-adding a name is not documented as safe, so drop any previous listener first.
    runCatching { WebViewCompat.removeWebMessageListener(this, name) }
    return runCatching {
        WebViewCompat.addWebMessageListener(this, name, originRules) { _, message, _, isMainFrame, reply ->
            if (isMainFrame) onMessage(message.data.orEmpty(), reply)
        }
        true
    }.getOrDefault(false)
}

internal fun WebView.removeMainFrameMessageBridge(name: String) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
    runCatching { WebViewCompat.removeWebMessageListener(this, name) }
}
