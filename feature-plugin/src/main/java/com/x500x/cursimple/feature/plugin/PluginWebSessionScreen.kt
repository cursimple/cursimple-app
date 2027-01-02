package com.x500x.cursimple.feature.plugin

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.plugin.logging.PluginLogger
import com.x500x.cursimple.core.plugin.manifest.PluginNetworkCaptureSpec
import com.x500x.cursimple.core.plugin.web.WebCapturedPacket
import com.x500x.cursimple.core.plugin.web.WebNetworkPacket
import com.x500x.cursimple.core.plugin.web.WebSessionCaptureSpec
import com.x500x.cursimple.core.plugin.web.WebSessionPacket
import com.x500x.cursimple.core.plugin.school.SchoolPortalCatalog
import com.x500x.cursimple.core.plugin.web.WebSessionRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.util.Locale
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.CheckCircle

private const val MAX_CAPTURE_SELECTOR_COUNT = 64
private const val MAX_CAPTURE_SELECTOR_LENGTH = 2048
private const val MAX_CAPTURE_SELECTOR_SCRIPT_LENGTH = 262144
private const val MAX_CAPTURED_FIELD_LENGTH = 4096
private const val MAX_STORAGE_ENTRY_COUNT = 256
private const val MAX_STORAGE_VALUE_LENGTH = 8192
private const val MAX_HTML_CAPTURE_CHARS = 524288
private const val MAX_ENTRY_SCRIPT_CHARS = 1048576
private const val MAX_NETWORK_BODY_BYTES = 262144
private const val MAX_PLUGIN_USER_AGENT_LENGTH = 512

/** How long a manual "Upload schedule" may keep capturing before it reports failure. */
private const val MANUAL_UPLOAD_WAIT_MS = 20_000L
private const val DEFAULT_COMPLETION_STABLE_DELAY_MS = 1200L
private const val MAX_COMPLETION_STABLE_DELAY_MS = 10000L
private const val MAX_OBSERVED_SCOPES = 64

private enum class UploadStage(
    @param:StringRes val labelRes: Int,
    val step: Int,
    val progress: Float,
) {
    Capturing(R.string.plugin_web_stage_capturing, 1, 0.33f),
    Packing(R.string.plugin_web_stage_packing, 2, 0.66f),
    Writing(R.string.plugin_web_stage_writing, 3, 0.9f),
}

private data class WebSessionCompletionCandidate(
    val packet: WebSessionPacket,
    val packets: Map<String, WebCapturedPacket>,
    val navigationVersion: Long,
    val createdAtMs: Long,
    val requiresUserConfirmation: Boolean,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PluginWebSessionScreen(
    request: WebSessionRequest,
    onFinish: (WebSessionPacket) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // General school imports explain the timetable-page step instead of the plugin wording.
    val isGeneralImport = request.pluginId == SchoolPortalCatalog.PLUGIN_ID
    val genericUploadFailedMessage = stringResource(R.string.plugin_web_generic_upload_failed)
    val currentUrl = remember(request.token) { mutableStateOf(request.startUrl) }
    val webViewState = remember(request.token) { mutableStateOf<WebView?>(null) }
    val isFinishing = remember(request.token) { mutableStateOf(false) }
    val isCapturing = remember(request.token) { mutableStateOf(false) }
    val blockedUrl = remember(request.token) { mutableStateOf<String?>(null) }
    val pageError = remember(request.token) { mutableStateOf<String?>(null) }
    // Why a general import found nothing; kept until the next upload so it cannot vanish on navigation.
    val generalImportFailure = remember(request.token) { mutableStateOf<String?>(null) }
    val pageTitle = remember(request.token) { mutableStateOf("") }
    val loadProgress = remember(request.token) { mutableStateOf(0) }
    val popupUrl = remember(request.token) { mutableStateOf<String?>(null) }
    val popupWebViewState = remember(request.token) { mutableStateOf<WebView?>(null) }
    val consoleError = remember(request.token) { mutableStateOf<String?>(null) }
    val pluginUserAgent = remember(request.token) { mutableStateOf(request.userAgent.orEmpty()) }
    val capturedPackets = remember(request.token) { mutableStateOf<Map<String, WebCapturedPacket>>(emptyMap()) }
    val networkPacketStore = remember(request.token) {
        WebNetworkPacketStore(
            captures = request.networkCaptures,
            allowedHosts = request.allowedHosts,
        )
    }
    val uploadStage = remember(request.token) { mutableStateOf<UploadStage?>(null) }
    val manualUploadRequested = remember(request.token) { mutableStateOf(false) }
    val credentialStore = remember { WebLoginCredentialStore(context) }
    val sessionReset = remember { PluginWebSessionReset(context) }
    val resetScope = androidx.compose.runtime.rememberCoroutineScope()
    val pendingCredential = remember(request.token) { mutableStateOf<WebLoginCredential?>(null) }
    val showSwitchAccountConfirm = remember(request.token) { mutableStateOf(false) }
    val switchingAccount = remember(request.token) { mutableStateOf(false) }
    val browserGeneration = remember(request.token) { mutableStateOf(0L) }
    val captureGeneration = remember(request.token) { mutableStateOf(0L) }
    val autoNavigatedUrls = remember(request.token) { mutableStateOf<Set<String>>(emptySet()) }
    val pendingCompletion = remember(request.token) {
        mutableStateOf<WebSessionCompletionCandidate?>(null)
    }

    fun knownScopeUrls(): List<String> =
        (networkPacketStore.visitedScopes() + request.startUrl + request.networkCaptures.flatMap { spec ->
            captureScopeUrls(
                hosts = listOfNotNull(spec.urlHost).ifEmpty { request.allowedHosts },
                pathParts = listOfNotNull(spec.urlPathContains),
            )
        }).toList()

    // Never hand the plugin packets captured under the previous account.
    fun forgetCapturedData() {
        captureGeneration.value += 1
        networkPacketStore.reset()
        capturedPackets.value = emptyMap()
        pendingCompletion.value = null
        isCapturing.value = false
        autoNavigatedUrls.value = emptySet()
    }

    val loginAssist = remember(request.token) {
        WebLoginAssist(
            pluginId = request.pluginId,
            allowedHosts = request.allowedHosts,
            store = credentialStore,
            onCaptured = { pendingCredential.value = it },
            onAccountChanged = { loginHost ->
                // A different account is signing in: drop the old account's sessions on every other
                // allowed host (app sessions and SSO tickets) while keeping the login page's own.
                forgetCapturedData()
                resetScope.launch {
                    sessionReset.reset(
                        pluginId = request.pluginId,
                        allowedHosts = request.allowedHosts,
                        extraScopeUrls = knownScopeUrls(),
                        keepHosts = setOf(loginHost),
                    )
                }
            },
        )
    }
    val pageNavigationVersion = remember(request.token) { mutableStateOf(0L) }
    val webViewInitFailed = remember(request.token) { mutableStateOf(false) }
    val requiredPacketCount = remember(request) { requiredCapturePacketCount(request) }
    val tickNow = remember(request.token) { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(request.token) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tickNow.value = System.currentTimeMillis()
        }
    }
    val pageReadyAtMs = remember(request.token) { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(pageNavigationVersion.value, request.token) {
        pageReadyAtMs.value = 0L
    }
    androidx.compose.runtime.LaunchedEffect(loadProgress.value, request.token) {
        if (loadProgress.value >= 100 && pageReadyAtMs.value == 0L) {
            pageReadyAtMs.value = System.currentTimeMillis()
        }
    }
    val status = androidx.compose.runtime.remember(request.token) {
        androidx.compose.runtime.derivedStateOf {
            val packets = capturedPackets.value
            val latestPacket = packets.values.maxByOrNull { it.timestamp }
            val activeUploadStage = uploadStage.value
            val failure = pluginWebFailureStatus(generalImportFailure.value, pageError.value)
            when {
                activeUploadStage != null ->
                    PluginWebStatus.Uploading(activeUploadStage.labelRes, activeUploadStage.step)
                failure != null -> failure
                blockedUrl.value != null -> PluginWebStatus.Blocked(blockedUrl.value)
                popupUrl.value != null -> PluginWebStatus.Popup(popupUrl.value)
                pendingCompletion.value != null -> PluginWebStatus.PendingCompletion
                consoleError.value != null -> PluginWebStatus.ConsoleError(consoleError.value)
                requiredPacketCount > 0 -> PluginWebStatus.Packets(
                    captured = packets.count { it.value.id in requiredCapturePacketIds(request) },
                    required = requiredPacketCount,
                    cookies = latestPacket?.cookies?.size ?: 0,
                    localStorage = latestPacket?.localStorageSnapshot?.size ?: 0,
                    sessionStorage = latestPacket?.sessionStorageSnapshot?.size ?: 0,
                )
                packets.isNotEmpty() -> PluginWebStatus.WaitingData
                loadProgress.value in 1..99 -> PluginWebStatus.Loading(loadProgress.value)
                pageTitle.value.isNotBlank() -> PluginWebStatus.Opened(pageTitle.value)
                currentUrl.value.isNotBlank() -> PluginWebStatus.Visiting(currentUrl.value)
                else -> PluginWebStatus.WaitingPage
            }
        }
    }
    val statusText = pluginWebStatusText(status.value)

    fun isForegroundWebView(view: WebView?): Boolean {
        val popupWebView = popupWebViewState.value
        return if (popupWebView != null) {
            view === popupWebView
        } else {
            view === webViewState.value
        }
    }

    fun foregroundWebView(): WebView? = popupWebViewState.value ?: webViewState.value

    fun markNavigationChanged() {
        pageNavigationVersion.value += 1
        pendingCompletion.value = null
    }

    fun handleNavigation(view: WebView?, target: String): Boolean {
        if (target.isBlank() || isInternalWebViewUrl(target)) {
            return false
        }
        if (!isForegroundWebView(view)) {
            return false
        }
        if (!isAllowedHost(target, request.allowedHosts)) {
            markNavigationChanged()
            currentUrl.value = target
            blockedUrl.value = target
            popupUrl.value = null
            PluginLogger.warn(
                "plugin.web_session.navigation.blocked",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(target),
                    "allowedHostCount" to request.allowedHosts.size,
                ),
            )
            return true
        }
        markNavigationChanged()
        currentUrl.value = target
        blockedUrl.value = null
        popupUrl.value = null
        pageError.value = null
        consoleError.value = null
        return false
    }

    fun finishWithPacket(packet: WebSessionPacket, packets: Map<String, WebCapturedPacket>) {
        if (isFinishing.value || switchingAccount.value) {
            return
        }
        pendingCompletion.value = null
        isFinishing.value = true
        uploadStage.value = UploadStage.Packing
        sessionReset.rememberScopes(request.pluginId, knownScopeUrls())
        val finalPacket = aggregateWebSessionPacket(
            request = request,
            latestPacket = packet,
            packets = packets,
            networkPackets = networkPacketStore.snapshot(),
        )
        uploadStage.value = UploadStage.Writing
        PluginLogger.info(
            "plugin.web_session.capture.complete",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "finalUrl" to PluginLogger.sanitizeUrl(finalPacket.finalUrl),
                "capturedPacketCount" to finalPacket.capturedPackets.size,
                "requiredPacketCount" to requiredCapturePacketCount(request),
            ),
        )
        onFinish(finalPacket)
    }

    fun requestStableCompletion(
        packet: WebSessionPacket,
        packets: Map<String, WebCapturedPacket>,
        requiresUserConfirmation: Boolean,
    ) {
        if (isFinishing.value) {
            return
        }
        pendingCompletion.value = WebSessionCompletionCandidate(
            packet = packet,
            packets = packets,
            navigationVersion = pageNavigationVersion.value,
            createdAtMs = System.currentTimeMillis(),
            requiresUserConfirmation = requiresUserConfirmation,
        )
    }

    fun handleCapturedSnapshot(packet: WebSessionPacket, forceFinish: Boolean) {
        val newPackets = readyCaptureSpecs(request, packet)
            .filterNot { capturedPackets.value.containsKey(it.id) }
            .associate { spec -> spec.id to packet.toCapturedPacket(spec.id) }
        val updatedPackets = capturedPackets.value + newPackets
        if (newPackets.isNotEmpty()) {
            capturedPackets.value = updatedPackets
            PluginLogger.info(
                "plugin.web_session.capture.packet_ready",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "packetIds" to newPackets.keys.joinToString(","),
                    "capturedPacketCount" to updatedPackets.size,
                    "requiredPacketCount" to requiredCapturePacketCount(request),
                ),
            )
        }
        if (forceFinish || manualUploadRequested.value) {
            if (request.autoCompleteOnScheduleDraft && request.entryScript.isNotBlank() && packet.scheduleDraftJson.isNullOrBlank()) return
            // General import: a manual upload with no timetable on the page fails at once.
            // The upload button always arrives here with forceFinish = true, so that flag must not bypass this gate.
            if (isGeneralImport && packet.scheduleDraftJson.isNullOrBlank()) {
                manualUploadRequested.value = false
                uploadStage.value = null
                generalImportFailure.value = generalImportFailureText(context, packet.scheduleRunError)
                return
            }
            manualUploadRequested.value = false
            finishWithPacket(packet, updatedPackets)
        } else if (request.autoCompleteOnScheduleDraft && !packet.scheduleDraftJson.isNullOrBlank()) {
            requestStableCompletion(
                packet = packet,
                packets = updatedPackets,
                requiresUserConfirmation = false,
            )
        } else if (hasAllRequiredCapturePackets(request, updatedPackets)) {
            requestStableCompletion(
                packet = packet,
                packets = updatedPackets,
                requiresUserConfirmation = true,
            )
        }
    }

    fun probeWebSession(view: WebView?, target: String, forceFinish: Boolean = false) {
        val webView = view ?: return
        // General imports read the page only when the user taps upload; the 800ms poll must not scrape.
        if (request.pluginId == SchoolPortalCatalog.PLUGIN_ID && !forceFinish && !manualUploadRequested.value) return
        val canAutoCompleteDraft = request.autoCompleteOnScheduleDraft && request.entryScript.isNotBlank()
        val hasCaptureSpecs = effectiveCaptureSpecs(request).isNotEmpty()
        if (!forceFinish && !hasCaptureSpecs && !canAutoCompleteDraft) {
            return
        }
        if (!forceFinish && pendingCompletion.value != null) {
            return
        }
        if (!forceFinish && hasAllRequiredCapturePackets(request, capturedPackets.value)) {
            return
        }
        if (isFinishing.value || switchingAccount.value || isCapturing.value || !isForegroundWebView(webView)) {
            return
        }
        isCapturing.value = true
        val generation = captureGeneration.value
        PluginLogger.info(
            "plugin.web_session.capture.probe",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "url" to PluginLogger.sanitizeUrl(target),
                "capturedPacketCount" to capturedPackets.value.size,
                "requiredPacketCount" to requiredCapturePacketCount(request),
            ),
        )
        fun capture() = captureWebSessionPacket(
            webView = webView,
            request = request,
            currentUrl = target,
        ) { packet ->
            if (generation != captureGeneration.value || switchingAccount.value || !isForegroundWebView(webView)) {
                return@captureWebSessionPacket
            }
            isCapturing.value = false
            handleCapturedSnapshot(packet, forceFinish)
        }
        if (request.retryIncompleteAfterMs != null && !forceFinish) {
            injectPluginRuntime(webView, request, target, networkPacketStore.snapshot()) {
                if (generation == captureGeneration.value && !switchingAccount.value && isForegroundWebView(webView)) capture()
            }
        } else capture()
    }

    fun handleAutoNavigation(view: WebView?, target: String): Boolean {
        val webView = view ?: return false
        val nextUrl = autoNavigateTargetForRequest(request, target, autoNavigatedUrls.value) ?: return false
        autoNavigatedUrls.value = autoNavigatedUrls.value + nextUrl
        PluginLogger.info(
            "plugin.web_session.auto_navigate",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "fromUrl" to PluginLogger.sanitizeUrl(target),
                "toUrl" to PluginLogger.sanitizeUrl(nextUrl),
            ),
        )
        webView.loadUrl(nextUrl)
        return true
    }

    fun uploadCurrentSession() {
        val webView = foregroundWebView() ?: return
        if (isFinishing.value || switchingAccount.value) {
            return
        }
        manualUploadRequested.value = true
        generalImportFailure.value = null
        pendingCompletion.value = null
        uploadStage.value = UploadStage.Capturing
        PluginLogger.info(
            "plugin.web_session.manual_complete.start",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "finalUrl" to PluginLogger.sanitizeUrl(currentUrl.value),
            ),
        )
        val target = webView.url?.toString()?.takeIf(String::isNotBlank) ?: currentUrl.value
        injectPluginRuntime(
            webView = webView,
            request = request,
            currentUrl = target,
            networkPackets = networkPacketStore.snapshot(),
            force = true,
        ) {
            probeWebSession(webView, target, forceFinish = true)
        }
    }

    LaunchedEffect(request.token, pendingCompletion.value, pageNavigationVersion.value) {
        val candidate = pendingCompletion.value ?: return@LaunchedEffect
        val stableDelay = request.completionStableDelayMs.normalizedCompletionStableDelayMs()
        val elapsed = System.currentTimeMillis() - candidate.createdAtMs
        if (elapsed < stableDelay) {
            delay(stableDelay - elapsed)
        }
        val currentCandidate = pendingCompletion.value ?: return@LaunchedEffect
        if (currentCandidate !== candidate) {
            return@LaunchedEffect
        }
        if (currentCandidate.navigationVersion != pageNavigationVersion.value) {
            return@LaunchedEffect
        }
        val webView = foregroundWebView()
        val activeUrl = webView?.url?.toString()?.takeIf(String::isNotBlank) ?: currentUrl.value
        if (!isCompletionPageStable(currentCandidate.packet.finalUrl, activeUrl)) {
            pendingCompletion.value = null
            return@LaunchedEffect
        }
        PluginLogger.info(
            "plugin.web_session.completion.stable",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "finalUrl" to PluginLogger.sanitizeUrl(currentCandidate.packet.finalUrl),
                "activeUrl" to PluginLogger.sanitizeUrl(activeUrl),
                "stableDelayMs" to stableDelay,
                "requiresUserConfirmation" to currentCandidate.requiresUserConfirmation,
            ),
        )
        if (!currentCandidate.requiresUserConfirmation) {
            finishWithPacket(currentCandidate.packet, currentCandidate.packets)
        }
    }

    LaunchedEffect(request.token) {
        while (true) {
            // Poll faster than one second so a committed draft reaches the host without a visible lag.
            delay(300)
            val webView = foregroundWebView() ?: continue
            val target = webView.url?.toString()?.takeIf(String::isNotBlank) ?: currentUrl.value
            // Gateway hash routes can change after login without a page-load callback.
            if (!isInternalWebViewUrl(target)) currentUrl.value = target
            probeWebSession(webView, target)
        }
    }

    DisposableEffect(request.token) {
        onDispose {
            sessionReset.rememberScopes(request.pluginId, knownScopeUrls())
        }
    }

    val urlLowerForOverlay = currentUrl.value.lowercase()
    // Match the /eams prefix without a trailing slash to include versioned portal paths.
    val onScrapeablePage = urlLowerForOverlay.contains("/eams") &&
        !urlLowerForOverlay.contains("login")
    // The "capturing" overlay is the plugin's /eams heuristic; general imports never show it.
    val browsingForCapture = !isGeneralImport && onScrapeablePage &&
        pageReadyAtMs.value > 0L &&
        pageError.value == null &&
        blockedUrl.value == null &&
        consoleError.value == null &&
        (tickNow.value - pageReadyAtMs.value) >= 300L
    // Keep progress visible through capture, parsing and timetable persistence.
    val uploading = uploadStage.value != null || isFinishing.value
    val hintUrl = popupWebViewState.value?.url ?: currentUrl.value
    val portalGuidance = if (pageError.value == null && blockedUrl.value == null && !switchingAccount.value) {
        schoolPortalGuidance(request, hintUrl)
    } else null
    val hintStartedAt = remember(request.token, hintUrl, browserGeneration.value) { System.currentTimeMillis() }
    val showManualHint = shouldShowManualUploadHint(request, hintUrl, hintStartedAt, tickNow.value,
        busy = uploading || pendingCompletion.value != null || switchingAccount.value)
    // Resolved at composition level so a locale change is picked up; the effect body is not
    // recomposed and cannot read resources itself.
    val manualUploadNotReadyMessage = stringResource(
        if (isGeneralImport) R.string.plugin_web_generic_upload_failed else R.string.plugin_web_manual_upload_not_ready,
    )
    LaunchedEffect(manualUploadRequested.value) {
        if (manualUploadRequested.value) {
            // A manual upload reads what is already on screen; if it cannot finish in this window, fail and let the user retry.
            delay(minOf(request.limits.timeoutMs, MANUAL_UPLOAD_WAIT_MS).coerceAtLeast(5_000))
            if (manualUploadRequested.value && !isFinishing.value) {
                manualUploadRequested.value = false
                uploadStage.value = null
                if (isGeneralImport) {
                    generalImportFailure.value = genericUploadFailedMessage
                } else {
                    pageError.value = manualUploadNotReadyMessage
                }
            }
        }
    }
    val waitingStable = pendingCompletion.value?.requiresUserConfirmation == false
    val rawShowWorkingOverlay = uploading || waitingStable || (browsingForCapture && !showManualHint)
    val showWorkingOverlay = remember(request.token) { mutableStateOf(false) }
    val lastWorkingOverlayChangeMs = remember(request.token) { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(rawShowWorkingOverlay) {
        val now = System.currentTimeMillis()
        if (rawShowWorkingOverlay) {
            showWorkingOverlay.value = true
            lastWorkingOverlayChangeMs.value = now
        } else {
            val elapsed = now - lastWorkingOverlayChangeMs.value
            if (elapsed < 2000L) {
                kotlinx.coroutines.delay(2000L - elapsed)
            }
            if (!rawShowWorkingOverlay) {
                showWorkingOverlay.value = false
                lastWorkingOverlayChangeMs.value = System.currentTimeMillis()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(request.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            AppOutlinedButton(
                onClick = { showSwitchAccountConfirm.value = true },
                enabled = !isFinishing.value && !switchingAccount.value,
            ) { Text(stringResource(R.string.plugin_web_switch_account)) }
        }
        val uploadInProgress = uploadStage.value != null || isFinishing.value || switchingAccount.value
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        ) {
            val compact = maxWidth < 360.dp
            val buttonGap = if (compact) 4.dp else 6.dp
            val buttonPadding = PaddingValues(horizontal = if (compact) 2.dp else 8.dp)
            val buttonTextStyle = if (compact) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.labelMedium
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(buttonGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val buttonModifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = 0.dp)
                    .height(if (compact) 36.dp else 40.dp)
                Button(
                    onClick = onCancel,
                    // Capturing can stall on the school side; the user must always be able to back out.
                    enabled = !isFinishing.value && !switchingAccount.value,
                    modifier = buttonModifier,
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        stringResource(R.string.plugin_action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        style = buttonTextStyle,
                    )
                }
                AppOutlinedButton(
                    onClick = {
                        val popup = popupWebViewState.value
                        if (popup != null) {
                            val list = popup.copyBackForwardList()
                            val current = list.currentIndex
                            var target = -1
                            for (i in current - 1 downTo 0) {
                                val url = list.getItemAtIndex(i)?.url.orEmpty()
                                if (url.isNotBlank() && !isInternalWebViewUrl(url)) {
                                    target = i
                                    break
                                }
                            }
                            if (target >= 0) {
                                popup.goBackOrForward(target - current)
                            } else {
                                popupWebViewState.value = null
                                popup.destroy()
                            }
                            return@AppOutlinedButton
                        }
                        val webView = webViewState.value ?: return@AppOutlinedButton
                        val list = webView.copyBackForwardList()
                        val current = list.currentIndex
                        var target = -1
                        for (i in current - 1 downTo 0) {
                            val url = list.getItemAtIndex(i)?.url.orEmpty()
                            if (url.isNotBlank() && !isInternalWebViewUrl(url)) {
                                target = i
                                break
                            }
                        }
                        if (target >= 0) {
                            webView.goBackOrForward(target - current)
                        } else {
                            webView.loadUrl(request.startUrl)
                        }
                    },
                    enabled = !uploadInProgress,
                    modifier = buttonModifier,
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        stringResource(R.string.plugin_web_action_back),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        style = buttonTextStyle,
                    )
                }
                AppOutlinedButton(
                    onClick = {
                        foregroundWebView()?.reload()
                    },
                    enabled = !uploadInProgress,
                    modifier = buttonModifier,
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        stringResource(R.string.plugin_web_action_reload),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        style = buttonTextStyle,
                    )
                }
                Button(
                    onClick = ::uploadCurrentSession,
                    enabled = !isFinishing.value,
                    modifier = buttonModifier,
                    contentPadding = buttonPadding,
                ) {
                    Text(
                        if (uploadInProgress) {
                            stringResource(R.string.plugin_web_action_uploading)
                        } else {
                            stringResource(R.string.plugin_web_action_upload)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        style = buttonTextStyle,
                    )
                }
            }
        }
        if (portalGuidance != null) {
            Text(
                text = stringResource(portalGuidance),
                modifier = Modifier.fillMaxWidth().testTag("school-portal-guidance"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        } else if (showManualHint) {
            Text(
                stringResource(if (isGeneralImport) R.string.school_portal_hint else R.string.plugin_web_manual_upload_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("manual-upload-hint"))
        } else if (effectiveCaptureSpecs(request).isNotEmpty()) {
            Text(
                text = stringResource(R.string.plugin_web_capture_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val activeUploadStage = uploadStage.value
        if (activeUploadStage != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        R.string.plugin_web_progress_stage,
                        stringResource(activeUploadStage.labelRes),
                        activeUploadStage.step,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val progressTarget = when {
            activeUploadStage != null -> activeUploadStage.progress
            requiredPacketCount > 0 -> {
                val captured = capturedPackets.value.count { it.value.id in requiredCapturePacketIds(request) }
                (captured.toFloat() / requiredPacketCount).coerceIn(0f, 1f)
            }
            loadProgress.value in 1..99 -> loadProgress.value / 100f
            else -> null
        }
        val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
            targetValue = progressTarget ?: 0f,
            label = "web-session-progress",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
        ) {
            if (progressTarget != null && !showWorkingOverlay.value) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val showFullStatus = status.value.showsFullMessage()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 24.dp),
        ) {
            if (!showWorkingOverlay.value || showFullStatus) {
                Text(
                    text = statusText,
                    modifier = Modifier.align(Alignment.CenterStart).testTag("web-session-status"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (showFullStatus) Int.MAX_VALUE else 1,
                    overflow = if (showFullStatus) TextOverflow.Clip else TextOverflow.Ellipsis,
                    softWrap = showFullStatus,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 2.dp),
        ) {
            if (!switchingAccount.value) key(browserGeneration.value) { PluginWebViewHost(
                request = request,
                webViewState = webViewState,
                popupWebViewState = popupWebViewState,
                webViewInitFailed = webViewInitFailed,
                currentUrl = currentUrl,
                blockedUrl = blockedUrl,
                pageError = pageError,
                pageTitle = pageTitle,
                loadProgress = loadProgress,
                popupUrl = popupUrl,
                consoleError = consoleError,
                pluginUserAgent = pluginUserAgent,
                isForegroundWebView = ::isForegroundWebView,
                handleNavigation = ::handleNavigation,
                handleAutoNavigation = ::handleAutoNavigation,
                networkPacketStore = networkPacketStore,
                loginAssist = loginAssist,
                onPageNavigation = ::markNavigationChanged,
                probeWebSession = { view, target -> probeWebSession(view, target) },
                modifier = Modifier.fillMaxSize(),
            ) }
            if (switchingAccount.value) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else if (showWorkingOverlay.value) {
                PluginWorkingOverlay(stageLabel = uploadStage.value?.let { stringResource(it.labelRes) })
            }
        }
    }

    if (showSwitchAccountConfirm.value) {
        AppAlertDialog(
            onDismissRequest = { showSwitchAccountConfirm.value = false },
            tone = AppDialogTone.Warning,
            icon = { Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.plugin_web_switch_account)) },
            text = { Text(stringResource(R.string.plugin_web_switch_account_message)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    showSwitchAccountConfirm.value = false
                    switchingAccount.value = true
                    foregroundWebView()?.apply {
                        stopLoading()
                        clearCache(true)
                    }
                    forgetCapturedData()
                    pendingCredential.value = null
                    uploadStage.value = null
                    manualUploadRequested.value = false
                    autoNavigatedUrls.value = emptySet()
                    markNavigationChanged()
                    loginAssist.suppressAutofill = true
                    resetScope.launch {
                        try {
                            sessionReset.reset(request.pluginId, request.allowedHosts, request.logoutUrls, knownScopeUrls())
                            credentialStore.forgetAccounts(request.pluginId)
                            currentUrl.value = request.startUrl
                            pageTitle.value = ""
                            loadProgress.value = 0
                            pageError.value = null
                            consoleError.value = null
                            blockedUrl.value = null
                            popupUrl.value = null
                            webViewInitFailed.value = false
                        } finally {
                            browserGeneration.value += 1
                            switchingAccount.value = false
                        }
                    }
                }) { Text(stringResource(R.string.plugin_web_switch_account)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { showSwitchAccountConfirm.value = false }) {
                    Text(stringResource(R.string.plugin_action_cancel))
                }
            },
        )
    }

    pendingCompletion.value?.takeIf { it.requiresUserConfirmation }?.let { candidate ->
        AppAlertDialog(
            onDismissRequest = { pendingCompletion.value = null },
            icon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.plugin_web_ready_dialog_title)) },
            text = { Text(stringResource(R.string.plugin_web_ready_dialog_message)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    pendingCompletion.value = null
                    finishWithPacket(candidate.packet, candidate.packets)
                }) { Text(stringResource(R.string.plugin_web_ready_dialog_confirm)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingCompletion.value = null }) {
                    Text(stringResource(R.string.plugin_web_ready_dialog_dismiss))
                }
            },
        )
    }

    pendingCredential.value?.let { credential ->
        SaveLoginCredentialDialog(
            credential = credential,
            isUpdate = remember(credential) {
                credentialStore.find(request.pluginId, credential.host)?.username == credential.username
            },
            onSave = {
                pendingCredential.value = null
                credentialStore.save(request.pluginId, credential)
            },
            onNever = {
                pendingCredential.value = null
                credentialStore.setNeverSave(request.pluginId, credential.host)
            },
            onDismiss = { pendingCredential.value = null },
        )
    }
}

@Composable
internal fun SaveLoginCredentialDialog(
    credential: WebLoginCredential,
    isUpdate: Boolean,
    onSave: () -> Unit,
    onNever: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = {
            Text(
                stringResource(
                    if (isUpdate) R.string.plugin_web_login_update_title else R.string.plugin_web_login_save_title,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.plugin_web_login_save_message, credential.host))
                Text(
                    text = stringResource(R.string.plugin_web_login_save_account, credential.username),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onSave) { Text(stringResource(R.string.plugin_web_login_save_confirm)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppDialogSecondaryButton(onClick = onNever) {
                    Text(stringResource(R.string.plugin_web_login_save_never))
                }
                AppDialogSecondaryButton(onClick = onDismiss) {
                    Text(stringResource(R.string.plugin_web_login_save_dismiss))
                }
            }
        },
    )
}

@Composable
internal fun PluginWorkingOverlay(stageLabel: String? = null, title: String? = null) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0x66000000)),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    strokeWidth = 4.dp,
                )
                Text(
                    text = title ?: stringResource(R.string.plugin_web_overlay_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stageLabel ?: stringResource(R.string.plugin_web_overlay_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PluginWebViewHost(
    request: WebSessionRequest,
    webViewState: androidx.compose.runtime.MutableState<WebView?>,
    popupWebViewState: androidx.compose.runtime.MutableState<WebView?>,
    webViewInitFailed: androidx.compose.runtime.MutableState<Boolean>,
    currentUrl: androidx.compose.runtime.MutableState<String>,
    blockedUrl: androidx.compose.runtime.MutableState<String?>,
    pageError: androidx.compose.runtime.MutableState<String?>,
    pageTitle: androidx.compose.runtime.MutableState<String>,
    loadProgress: androidx.compose.runtime.MutableState<Int>,
    popupUrl: androidx.compose.runtime.MutableState<String?>,
    consoleError: androidx.compose.runtime.MutableState<String?>,
    pluginUserAgent: androidx.compose.runtime.MutableState<String>,
    isForegroundWebView: (WebView?) -> Boolean,
    handleNavigation: (WebView?, String) -> Boolean,
    handleAutoNavigation: (WebView?, String) -> Boolean,
    networkPacketStore: WebNetworkPacketStore,
    loginAssist: WebLoginAssist,
    onPageNavigation: () -> Unit,
    probeWebSession: (WebView?, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val webViewHostState = remember(request.token) { mutableStateOf<FrameLayout?>(null) }

    LaunchedEffect(request.token, webViewHostState.value) {
        val host = webViewHostState.value ?: return@LaunchedEffect
        if (webViewState.value != null || webViewInitFailed.value) {
            return@LaunchedEffect
        }
        delay(16)
        if (webViewState.value != null || webViewInitFailed.value) {
            return@LaunchedEffect
        }
        var createdWebView: WebView? = null
        val webView = runCatching {
            WebView(host.context).also { createdWebView = it }.apply {
                configurePluginWebView(
                    request = request,
                    isForegroundWebView = isForegroundWebView,
                    popupWebViewState = popupWebViewState,
                    currentUrl = currentUrl,
                    blockedUrl = blockedUrl,
                    pageError = pageError,
                    pageTitle = pageTitle,
                    loadProgress = loadProgress,
                    popupUrl = popupUrl,
                    consoleError = consoleError,
                    pluginUserAgent = pluginUserAgent,
                    onPopupWebViewCreated = { popupWebView ->
                        popupWebViewState.value = popupWebView
                    },
                    onPopupWebViewClosed = { popupWebView ->
                        if (popupWebViewState.value === popupWebView) {
                            popupWebViewState.value = null
                            popupUrl.value = null
                            currentUrl.value = webViewState.value?.url?.toString().orEmpty()
                            blockedUrl.value = null
                            pageTitle.value = ""
                            loadProgress.value = 0
                            pageError.value = null
                            consoleError.value = null
                        }
                    },
                    probeWebSession = probeWebSession,
                    handleNavigation = handleNavigation,
                    handleAutoNavigation = handleAutoNavigation,
                    networkPacketStore = networkPacketStore,
                    loginAssist = loginAssist,
                    onPageNavigation = onPageNavigation,
                )
            }
        }.getOrElse { error ->
            createdWebView?.destroy()
            webViewInitFailed.value = true
            pageError.value = host.context.getString(R.string.plugin_web_error_webview_init)
            PluginLogger.error(
                "plugin.web_session.webview.init.failure",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "source" to "main",
                    "errorClass" to error::class.java.name,
                    "errorMessage" to error.message.orEmpty(),
                ),
                error,
            )
            return@LaunchedEffect
        }
        host.removeAllViews()
        host.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        webViewState.value = webView
        webView.loadUrl(request.startUrl)
    }

    DisposableEffect(request.token) {
        onDispose {
            val host = webViewHostState.value
            webViewState.value?.stopLoading()
            webViewState.value?.destroy()
            webViewState.value = null
            popupWebViewState.value = null
            host?.removeAllViews()
            webViewHostState.value = null
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { context ->
                FrameLayout(context).also { webViewHostState.value = it }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (webViewState.value == null && !webViewInitFailed.value) {
            Text(
                text = stringResource(R.string.plugin_web_preparing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        popupWebViewState.value?.let { popupWebView ->
            DisposableEffect(popupWebView) {
                onDispose { popupWebView.destroy() }
            }
            AndroidView(
                factory = { popupWebView },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun WebView.configurePluginWebView(
    request: WebSessionRequest,
    isForegroundWebView: (WebView?) -> Boolean,
    popupWebViewState: androidx.compose.runtime.MutableState<WebView?>,
    currentUrl: androidx.compose.runtime.MutableState<String>,
    blockedUrl: androidx.compose.runtime.MutableState<String?>,
    pageError: androidx.compose.runtime.MutableState<String?>,
    pageTitle: androidx.compose.runtime.MutableState<String>,
    loadProgress: androidx.compose.runtime.MutableState<Int>,
    popupUrl: androidx.compose.runtime.MutableState<String?>,
    consoleError: androidx.compose.runtime.MutableState<String?>,
    pluginUserAgent: androidx.compose.runtime.MutableState<String>,
    onPopupWebViewCreated: (WebView) -> Unit,
    onPopupWebViewClosed: (WebView) -> Unit,
    probeWebSession: (WebView?, String) -> Unit,
    handleNavigation: (WebView?, String) -> Boolean,
    handleAutoNavigation: (WebView?, String) -> Boolean,
    networkPacketStore: WebNetworkPacketStore,
    loginAssist: WebLoginAssist,
    onPageNavigation: () -> Unit,
) {
    applyPluginBrowserSettings(pluginUserAgent.value)
    // Apply allowlisted legacy compatibility; see LegacySiteCompat.
    val legacySiteCompat = LegacySiteCompat(
        context = context.applicationContext,
        allowedHosts = request.allowedHosts,
        userAgent = { pluginUserAgent.value },
    )
    legacySiteCompat.install(this)
    loginAssist.install(this)
    // Replaces addJavascriptInterface: only the plugin's own hosts reach the bridge, main frame only.
    val pluginBridge = PluginWebSessionBridge(
        request = request,
        webView = this,
        pluginUserAgent = pluginUserAgent,
    )
    installMainFrameMessageBridge(PLUGIN_BRIDGE_NAME, hostOriginRules(request.allowedHosts)) { raw, _ ->
        pluginBridge.handle(raw)
    }
    val hostWebView = this
    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            if (isForegroundWebView(view)) {
                loadProgress.value = newProgress
            }
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (isForegroundWebView(view)) {
                pageTitle.value = title.orEmpty()
            }
        }

        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            val message = consoleMessage?.message().orEmpty()
            if (
                isForegroundWebView(hostWebView) &&
                consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR &&
                shouldSurfaceConsoleError(message)
            ) {
                consoleError.value = message
                PluginLogger.warn(
                    "plugin.web_session.console_error",
                    mapOf(
                        "pluginId" to request.pluginId,
                        "sessionId" to request.sessionId,
                        "messageLength" to message.length,
                        "messageHash" to PluginLogger.sha256(message),
                    ),
                )
            }
            return false
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
        ): Boolean {
            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
            var createdWebView: WebView? = null
            val popupWebView = runCatching {
                WebView(hostWebView.context).also { createdWebView = it }.apply {
                    configurePluginWebView(
                        request = request,
                        isForegroundWebView = isForegroundWebView,
                        popupWebViewState = popupWebViewState,
                        currentUrl = currentUrl,
                        blockedUrl = blockedUrl,
                        pageError = pageError,
                        pageTitle = pageTitle,
                        loadProgress = loadProgress,
                        popupUrl = popupUrl,
                        consoleError = consoleError,
                        pluginUserAgent = pluginUserAgent,
                        onPopupWebViewCreated = onPopupWebViewCreated,
                        onPopupWebViewClosed = onPopupWebViewClosed,
                        probeWebSession = probeWebSession,
                        handleNavigation = handleNavigation,
                        handleAutoNavigation = handleAutoNavigation,
                        networkPacketStore = networkPacketStore,
                        loginAssist = loginAssist,
                        onPageNavigation = onPageNavigation,
                    )
                }
            }.getOrElse { error ->
                createdWebView?.destroy()
                pageError.value = hostWebView.context.getString(R.string.plugin_web_error_popup_init)
                PluginLogger.error(
                    "plugin.web_session.webview.init.failure",
                    mapOf(
                        "pluginId" to request.pluginId,
                        "sessionId" to request.sessionId,
                        "source" to "popup",
                        "errorClass" to error::class.java.name,
                        "errorMessage" to error.message.orEmpty(),
                    ),
                    error,
                )
                return false
            }
            popupUrl.value = hostWebView.context.getString(R.string.plugin_web_popup_opened)
            PluginLogger.info(
                "plugin.web_session.popup.opened",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "currentUrl" to PluginLogger.sanitizeUrl(currentUrl.value),
                ),
            )
            onPopupWebViewCreated(popupWebView)
            transport.webView = popupWebView
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView?) {
            if (window != null && window === popupWebViewState.value) {
                onPopupWebViewClosed(window)
                PluginLogger.info(
                    "plugin.web_session.popup.closed",
                    mapOf(
                        "pluginId" to request.pluginId,
                        "sessionId" to request.sessionId,
                        "currentUrl" to PluginLogger.sanitizeUrl(currentUrl.value),
                    ),
                )
            }
        }
    }
    webViewClient = object : WebViewClient() {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
            return handleNavigation(view, url.orEmpty())
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            webRequest: WebResourceRequest?,
        ): Boolean {
            return handleNavigation(view, webRequest?.url?.toString().orEmpty())
        }

        override fun shouldInterceptRequest(
            view: WebView?,
            webRequest: WebResourceRequest?,
        ): WebResourceResponse? {
            if (webRequest == null) {
                return null
            }
            networkPacketStore.observe(webRequest.url?.toString().orEmpty())
            if (webRequest.isForMainFrame) {
                return legacySiteCompat.interceptDocument(webRequest)
                    ?: super.shouldInterceptRequest(view, webRequest)
            }
            // Declared capture rules take priority; iframe navigation still needs the cluster header fallback.
            return networkPacketStore.capture(webRequest)
                ?: legacySiteCompat.interceptDocument(webRequest)
                ?: super.shouldInterceptRequest(view, webRequest)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            if (!isForegroundWebView(view)) {
                return
            }
            onPageNavigation()
            val target = url.orEmpty()
            currentUrl.value = target
            popupUrl.value = null
            loadProgress.value = 0
            pageError.value = null
            consoleError.value = null
            view?.scrollTo(0, 0)
            PluginLogger.info(
                "plugin.web_session.page_started",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(target),
                ),
            )
        }

        override fun onReceivedError(
            view: WebView?,
            webRequest: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            if (!isForegroundWebView(view) || webRequest?.isForMainFrame != true) {
                return
            }
            currentUrl.value = webRequest.url?.toString().orEmpty()
            pageError.value = "${error?.errorCode ?: 0}: ${error?.description?.toString().orEmpty()}"
            PluginLogger.error(
                "plugin.web_session.page_error",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(currentUrl.value),
                    "errorCode" to (error?.errorCode ?: 0),
                    "errorDescription" to error?.description?.toString().orEmpty(),
                ),
            )
        }

        override fun onReceivedHttpError(
            view: WebView?,
            webRequest: WebResourceRequest?,
            errorResponse: WebResourceResponse?,
        ) {
            if (!isForegroundWebView(view) || webRequest?.isForMainFrame != true) {
                return
            }
            currentUrl.value = webRequest.url?.toString().orEmpty()
            pageError.value = "HTTP ${errorResponse?.statusCode ?: 0}: ${errorResponse?.reasonPhrase.orEmpty()}"
            PluginLogger.error(
                "plugin.web_session.http_error",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(currentUrl.value),
                    "statusCode" to (errorResponse?.statusCode ?: 0),
                    "reasonPhrase" to errorResponse?.reasonPhrase.orEmpty(),
                ),
            )
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            view?.let { loginAssist.onPageFinished(it, url) }
            if (!isForegroundWebView(view)) {
                return
            }
            val target = url.orEmpty()
            currentUrl.value = target
            view?.scrollTo(0, 0)
            loadProgress.value = 100
            PluginLogger.info(
                "plugin.web_session.page_finished",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(target),
                ),
            )
            if (handleAutoNavigation(view, target)) {
                return
            }
            val webView = view ?: return
            // General imports never read the page on its own; the user taps upload when the timetable is open.
            if (request.pluginId == SchoolPortalCatalog.PLUGIN_ID) return
            injectPluginRuntime(
                webView = webView,
                request = request,
                currentUrl = target,
                networkPackets = networkPacketStore.snapshot(),
            ) {
                probeWebSession(webView, target)
            }
        }
    }
}

internal fun WebView.applyPluginBrowserSettings(userAgent: String) {
    hardenLocalAccess()
    settings.javaScriptEnabled = true
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.domStorageEnabled = true
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.setSupportZoom(true)
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.setSupportMultipleWindows(true)
    settings.loadsImagesAutomatically = true
    settings.blockNetworkImage = false
    settings.cacheMode = WebSettings.LOAD_NO_CACHE
    settings.defaultTextEncodingName = "UTF-8"
    settings.textZoom = 100
    settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
    settings.mixedContentMode = pluginMixedContentMode()
    userAgent.takeIf(String::isNotBlank)?.let { settings.userAgentString = it }
    isVerticalScrollBarEnabled = true
    isHorizontalScrollBarEnabled = true
    scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
    overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

internal fun pluginMixedContentMode(): Int = WebSettings.MIXED_CONTENT_NEVER_ALLOW

/** Provide a nonempty reason phrase matching the status, never blanket OK. */
internal fun httpReasonPhrase(statusCode: Int): String = when (statusCode) {
    200 -> "OK"
    201 -> "Created"
    204 -> "No Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    304 -> "Not Modified"
    400 -> "Bad Request"
    401 -> "Unauthorized"
    403 -> "Forbidden"
    404 -> "Not Found"
    408 -> "Request Timeout"
    429 -> "Too Many Requests"
    500 -> "Internal Server Error"
    502 -> "Bad Gateway"
    503 -> "Service Unavailable"
    504 -> "Gateway Timeout"
    else -> "Status $statusCode"
}

private const val PLUGIN_BRIDGE_NAME = "CurSimplePluginBridge"

private class PluginWebSessionBridge(
    private val request: WebSessionRequest,
    private val webView: WebView,
    private val pluginUserAgent: androidx.compose.runtime.MutableState<String>,
) {
    /**
     * Handles one message from the plugin page. Each message is a JSON object with an `op`:
     * `setUserAgent` (id, value) is acknowledged through the page's ACK callback, and
     * `logEvent` (level, event, fields) goes to the plugin log.
     */
    fun handle(raw: String) {
        val message = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (message.optString("op")) {
            "setUserAgent" -> setUserAgent(message.optString("id").take(80), message.optString("value"))
            "logEvent" -> logEvent(
                message.optString("level"),
                message.optString("event"),
                message.optString("fields"),
            )
        }
    }

    private fun setUserAgent(operationId: String, value: String) {
        val nextUserAgent = normalizePluginUserAgent(value)
        if (nextUserAgent == null) {
            acknowledgeUserAgent(operationId, ok = false, message = "User-Agent 无效")
            return
        }
        pluginUserAgent.value = nextUserAgent
        webView.settings.userAgentString = nextUserAgent
        acknowledgeUserAgent(operationId, ok = true, message = "")
        PluginLogger.scope(
            traceId = request.traceId.takeIf(String::isNotBlank),
            pluginId = request.pluginId,
            sessionId = request.sessionId,
        ).info(
            "plugin.web_session.user_agent.set",
            mapOf("userAgentHash" to PluginLogger.sha256(nextUserAgent)),
        )
    }

    private fun acknowledgeUserAgent(operationId: String, ok: Boolean, message: String) {
        webView.evaluateJavascript(
            "window.__CURSIMPLE_PLUGIN_USER_AGENT_ACK && " +
                "window.__CURSIMPLE_PLUGIN_USER_AGENT_ACK(${operationId.toJsStringLiteral()}, $ok, ${message.toJsStringLiteral()});",
            null,
        )
    }

    private fun logEvent(level: String?, event: String?, fieldsJson: String?) {
        val name = event.orEmpty().take(120)
        if (name.isBlank()) return
        val parsedLevel = when (level.orEmpty().lowercase()) {
            "warn", "warning" -> com.x500x.cursimple.core.plugin.logging.PluginLogLevel.WARN
            "error", "err" -> com.x500x.cursimple.core.plugin.logging.PluginLogLevel.ERROR
            "debug", "trace" -> com.x500x.cursimple.core.plugin.logging.PluginLogLevel.DEBUG
            else -> com.x500x.cursimple.core.plugin.logging.PluginLogLevel.INFO
        }
        val fields = LinkedHashMap<String, Any?>()
        fields["traceId"] = request.traceId.takeIf(String::isNotBlank)
        fields["pluginId"] = request.pluginId
        fields["sessionId"] = request.sessionId
        runCatching {
            val obj = org.json.JSONObject(fieldsJson.orEmpty().ifBlank { "{}" })
            val keys = obj.keys()
            var count = 0
            while (keys.hasNext() && count < 32) {
                val key = keys.next().take(64)
                if (key.isBlank()) continue
                val raw = obj.opt(key)
                val value = when (raw) {
                    null, org.json.JSONObject.NULL -> null
                    is Boolean, is Number -> raw
                    else -> raw.toString().take(512)
                }
                if (value != null) {
                    fields[key] = value
                    count += 1
                }
            }
        }
        com.x500x.cursimple.core.plugin.logging.PluginLogger.event(
            parsedLevel,
            com.x500x.cursimple.core.plugin.logging.PluginLogSource.PluginJs,
            name,
            fields,
        )
    }
}

private fun captureWebSessionPacket(
    webView: WebView,
    request: WebSessionRequest,
    currentUrl: String,
    onCaptured: (WebSessionPacket) -> Unit,
) {
    val fallbackPacket = emptyWebSessionPacket(request, currentUrl)
    val startedAt = System.currentTimeMillis()
    val rawCaptureSelectors = rawCaptureSelectorsForRequest(request)
    val captureSelectors = rawCaptureSelectors.boundedCaptureSelectors()
    PluginLogger.info(
        "plugin.web_session.capture.start",
        mapOf(
            "pluginId" to request.pluginId,
            "sessionId" to request.sessionId,
            "url" to PluginLogger.sanitizeUrl(currentUrl),
            "captureSelectorCount" to captureSelectors.size,
            "captureSelectorDroppedCount" to (rawCaptureSelectors.size - captureSelectors.size),
            "capturePacketCount" to effectiveCaptureSpecs(request).size,
        ),
    )
    val cookies = if (request.extractCookies) {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.flush()
            collectCookies(cookieManager, request.allowedHosts, currentUrl)
        }.getOrDefault(emptyMap())
    } else {
        emptyMap()
    }
    val selectorScript = captureSelectors.toCaptureSelectorArrayScript()
    val script = """
        (() => {
            const shouldCaptureLocalStorage = ${request.extractLocalStorage};
            const shouldCaptureSessionStorage = ${request.extractSessionStorage};
            const shouldCaptureHtml = ${request.extractHtmlDigest};
            const MAX_STORAGE_ENTRY_COUNT = $MAX_STORAGE_ENTRY_COUNT;
            const MAX_STORAGE_VALUE_LENGTH = $MAX_STORAGE_VALUE_LENGTH;
            const MAX_CAPTURED_FIELD_LENGTH = $MAX_CAPTURED_FIELD_LENGTH;
            const MAX_HTML_CAPTURE_CHARS = $MAX_HTML_CAPTURE_CHARS;
            const MAX_OUTPUT_BYTES = ${request.limits.maxOutputBytes};
            const truncate = (value, limit) => {
              const text = (value ?? "") + "";
              return text.length > limit ? text.slice(0, limit) : text;
            };
            const byteLength = (value) => {
              const text = (value ?? "") + "";
              try {
                return new TextEncoder().encode(text).length;
              } catch (error) {
                return text.length;
              }
            };
            const readStorage = (name) => {
              const snapshot = {};
              try {
                const storage = window[name];
                const limit = Math.min(storage.length, MAX_STORAGE_ENTRY_COUNT);
                for (let i = 0; i < limit; i++) {
                  const key = storage.key(i);
                  if (key) {
                    snapshot[key] = truncate(storage.getItem(key), MAX_STORAGE_VALUE_LENGTH);
                  }
                }
              } catch (error) {}
              return snapshot;
            };
            const selectors = $selectorScript;
            const fields = {};
            try {
              selectors.forEach((selector) => {
                try {
                  const node = document.querySelector(selector);
                  if (node) {
                    fields[selector] = truncate((node.value || node.textContent || "").trim(), MAX_CAPTURED_FIELD_LENGTH);
                  }
                } catch (error) {}
              });
            } catch (error) {}
            let html = "";
            try {
              if (shouldCaptureHtml) {
                html = truncate(document.documentElement ? (document.documentElement.outerHTML || "") : "", MAX_HTML_CAPTURE_CHARS);
              }
            } catch (error) {}
            try {
              return JSON.stringify({
                html,
                localStorageSnapshot: shouldCaptureLocalStorage ? readStorage("localStorage") : {},
                sessionStorageSnapshot: shouldCaptureSessionStorage ? readStorage("sessionStorage") : {},
                capturedFields: fields,
                scheduleRunError: window.__CURSIMPLE_PLUGIN_RUN_ERROR || "",
                scheduleDraftJson: (() => {
                  const draft = window.__CURSIMPLE_SCHEDULE_DRAFT_JSON;
                  if (!draft) return "";
                  const text = draft + "";
                  return byteLength(text) <= MAX_OUTPUT_BYTES ? text : "";
                })()
              });
            } catch (error) {
              return "{}";
            }
        })();
    """.trimIndent()
    runCatching {
        webView.evaluateJavascript(script) { raw ->
            val packet = runCatching {
                val payload = decodeJavascriptPayload(raw)
                WebSessionPacket(
                    finalUrl = currentUrl,
                    cookies = cookies,
                    localStorageSnapshot = if (request.extractLocalStorage) {
                        payload.optJSONObject("localStorageSnapshot").toStringMap()
                    } else {
                        emptyMap()
                    },
                    sessionStorageSnapshot = if (request.extractSessionStorage) {
                        payload.optJSONObject("sessionStorageSnapshot").toStringMap()
                    } else {
                        emptyMap()
                    },
                    htmlDigest = if (request.extractHtmlDigest) {
                        sha256(payload.optString("html", ""))
                    } else {
                        ""
                    },
                    capturedFields = payload.optJSONObject("capturedFields").toStringMap(),
                    scheduleDraftJson = payload.optNullableString("scheduleDraftJson"),
                    scheduleRunError = payload.optNullableString("scheduleRunError"),
                    timestamp = OffsetDateTime.now().toString(),
                )
            }.getOrDefault(fallbackPacket)
            PluginLogger.info(
                if (packet == fallbackPacket) "plugin.web_session.capture.fallback" else "plugin.web_session.capture.success",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "finalUrl" to PluginLogger.sanitizeUrl(packet.finalUrl),
                    "cookieCount" to packet.cookies.size,
                    "localStorageCount" to packet.localStorageSnapshot.size,
                    "sessionStorageCount" to packet.sessionStorageSnapshot.size,
                    "capturedFieldCount" to packet.capturedFields.size,
                    "htmlDigest" to packet.htmlDigest,
                    "elapsedMs" to (System.currentTimeMillis() - startedAt),
                ),
            )
            runCatching { onCaptured(packet) }
        }
    }.onFailure {
        PluginLogger.error(
            "plugin.web_session.capture.failure",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "finalUrl" to PluginLogger.sanitizeUrl(currentUrl),
                "elapsedMs" to (System.currentTimeMillis() - startedAt),
            ),
            it,
        )
        runCatching { onCaptured(fallbackPacket) }
    }
}

private fun emptyWebSessionPacket(
    request: WebSessionRequest,
    currentUrl: String,
): WebSessionPacket {
    return WebSessionPacket(
        finalUrl = currentUrl,
        cookies = emptyMap(),
        localStorageSnapshot = emptyMap(),
        sessionStorageSnapshot = emptyMap(),
        // Leave failed capture digests absent; hashing empty text falsely confirms an empty page.
        htmlDigest = "",
        capturedFields = captureSelectorsForRequest(request).associateWith { "" },
        capturedPackets = emptyMap(),
        scheduleDraftJson = null,
        timestamp = OffsetDateTime.now().toString(),
    )
}

class WebNetworkPacketStore(
    private val captures: List<PluginNetworkCaptureSpec>,
    private val allowedHosts: List<String>,
) {
    private val packetsByCaptureId = linkedMapOf<String, MutableList<WebNetworkPacket>>()
    private val visitedScopes = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var generation = 0L

    /** Note cookie path scopes of allowlisted requests so an account reset can reach them later. */
    fun observe(url: String) {
        if (visitedScopes.size >= MAX_OBSERVED_SCOPES || !isAllowedHost(url, allowedHosts)) return
        cookieScopeOf(url)?.let(visitedScopes::add)
    }

    fun visitedScopes(): Set<String> = visitedScopes.toSet()

    /** Drop packets captured before an account switch so they never reach the plugin. */
    @Synchronized
    fun reset() {
        generation += 1
        packetsByCaptureId.clear()
    }

    fun capture(request: WebResourceRequest): WebResourceResponse? {
        val startedGeneration = synchronized(this) { generation }
        if (captures.isEmpty()) {
            return null
        }
        val url = request.url?.toString().orEmpty()
        if (url.isBlank() || !isAllowedHost(url, allowedHosts)) {
            return null
        }
        val method = request.method.orEmpty().ifBlank { "GET" }.uppercase(Locale.ROOT)
        if (method !in setOf("GET", "HEAD")) {
            return null
        }
        val spec = captures.firstOrNull { it.matchesNetworkRequest(url, method) } ?: return null
        val response = runCatching {
            java.net.URL(url).openConnection() as java.net.HttpURLConnection
        }.getOrNull() ?: return null
        return runCatching<WebResourceResponse?> {
            response.applyNetworkCaptureTimeouts()
            response.instanceFollowRedirects = false
            response.useCaches = false
            response.requestMethod = method
            request.requestHeaders.forEach { (key, value) ->
                if (!key.equals("host", ignoreCase = true)) {
                    response.setRequestProperty(key, value)
                }
            }
            response.connect()
            val statusCode = response.responseCode
            val reason = response.responseMessage.orEmpty()
            val mimeType = response.contentType?.substringBefore(";")?.trim().orEmpty()
            val encoding = response.contentEncoding ?: "utf-8"
            val stream = if (statusCode >= 400) response.errorStream else response.inputStream
            // Return null after read failure rather than recording an empty response.
            val rawBody: ByteArray? = if (stream == null) {
                ByteArray(0)
            } else {
                runCatching { stream.use { it.readAtMostBytes(MAX_INTERCEPTED_BODY_BYTES.toLong()) } }
                    .getOrNull()
            }
            if (rawBody == null) {
                response.disconnect()
                return@runCatching null
            }
            val boundedBody = rawBody.takeBytes(spec.safeMaxBodyBytes())
            val responseHeaders = response.headerFields.orEmpty().mapNotNull { (key, values) ->
                key?.let { it to values.joinToString("; ") }
            }.toMap()
            val packet = WebNetworkPacket(
                captureId = spec.id,
                url = url,
                method = method,
                requestHeaders = request.requestHeaders.filterAllowedHeaders(spec.requestHeaders),
                statusCode = statusCode,
                reasonPhrase = reason,
                mimeType = mimeType,
                responseHeaders = responseHeaders.filterAllowedHeaders(spec.responseHeaders),
                responseBody = if (spec.shouldCaptureBody(mimeType)) {
                    String(boundedBody, Charsets.UTF_8)
                } else {
                    null
                },
                timestamp = OffsetDateTime.now().toString(),
            )
            record(spec, packet, startedGeneration)
            val webResponse = WebResourceResponse(
                mimeType.ifBlank { "application/octet-stream" },
                encoding,
                statusCode,
                reason.ifBlank { httpReasonPhrase(statusCode) },
                responseHeaders,
                ByteArrayInputStream(rawBody),
            )
            response.disconnect()
            webResponse
        }.getOrElse {
            response.disconnect()
            null
        }
    }

    @Synchronized
    fun snapshot(): Map<String, List<WebNetworkPacket>> {
        return packetsByCaptureId.mapValues { it.value.toList() }
    }

    @Synchronized
    private fun record(spec: PluginNetworkCaptureSpec, packet: WebNetworkPacket, startedGeneration: Long) {
        if (startedGeneration != generation) return
        val maxPackets = spec.maxPackets.coerceIn(1, 32)
        val packets = packetsByCaptureId.getOrPut(spec.id) { mutableListOf() }
        packets += packet
        while (packets.size > maxPackets) {
            packets.removeAt(0)
        }
    }
}

fun PluginNetworkCaptureSpec.matchesNetworkRequest(url: String, method: String): Boolean {
    if (id.isBlank()) {
        return false
    }
    val expectedMethod = this.method?.trim().orEmpty()
    if (expectedMethod.isNotBlank() && !expectedMethod.equals(method, ignoreCase = true)) {
        return false
    }
    val urlContainsValue = urlContains?.trim().orEmpty()
    if (urlContainsValue.isNotBlank() && !url.contains(urlContainsValue, ignoreCase = true)) {
        return false
    }
    val host = urlHost?.trim().orEmpty()
    if (host.isNotBlank() && !urlHostMatches(url, host)) {
        return false
    }
    val path = urlPathContains?.trim().orEmpty()
    if (path.isNotBlank() && !urlPathContains(url, path)) {
        return false
    }
    return true
}

fun PluginNetworkCaptureSpec.safeMaxBodyBytes(): Int {
    return maxBodyBytes.coerceIn(0, MAX_NETWORK_BODY_BYTES)
}

fun PluginNetworkCaptureSpec.shouldCaptureBody(mimeType: String): Boolean {
    if (!captureResponseBody || safeMaxBodyBytes() <= 0) {
        return false
    }
    val normalized = mimeType.lowercase(Locale.ROOT)
    return responseBodyMimeTypes
        .map { it.lowercase(Locale.ROOT).trim() }
        .filter(String::isNotBlank)
        .any { allowed -> normalized == allowed || normalized.startsWith("$allowed;") }
}

private fun Map<String, String>.filterAllowedHeaders(allowedHeaders: List<String>): Map<String, String> {
    val allowed = allowedHeaders
        .map { it.lowercase(Locale.ROOT).trim() }
        .filter(String::isNotBlank)
        .toSet()
    if (allowed.isEmpty()) {
        return emptyMap()
    }
    return filterKeys { it.lowercase(Locale.ROOT) in allowed }
}

private fun ByteArray.takeBytes(limit: Int): ByteArray {
    if (limit <= 0) {
        return ByteArray(0)
    }
    return if (size <= limit) this else copyOf(limit)
}

private fun injectPluginRuntime(
    webView: WebView,
    request: WebSessionRequest,
    currentUrl: String,
    networkPackets: Map<String, List<WebNetworkPacket>>,
    force: Boolean = false,
    onComplete: () -> Unit,
) {
    if (request.entryScript.isBlank() || currentUrl.isBlank() || !isAllowedHost(currentUrl, request.allowedHosts)) {
        onComplete()
        return
    }
    val runtimeScript = runCatching {
        buildPluginRuntimeScript(request, currentUrl, networkPackets, force)
    }.getOrElse { error ->
        PluginLogger.error(
            "plugin.web_session.runtime_script.build_failure",
            mapOf(
                "pluginId" to request.pluginId,
                "sessionId" to request.sessionId,
                "url" to PluginLogger.sanitizeUrl(currentUrl),
            ),
            error,
        )
        onComplete()
        return
    }
    webView.evaluateJavascript(runtimeScript) { raw ->
        val payload = decodeJavascriptPayload(raw)
        if (!payload.optBoolean("ok", false)) {
            PluginLogger.warn(
                "plugin.web_session.runtime_script.failure",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(currentUrl),
                    "error" to payload.optString("error"),
                ),
            )
        } else {
            PluginLogger.info(
                "plugin.web_session.runtime_script.complete",
                mapOf(
                    "pluginId" to request.pluginId,
                    "sessionId" to request.sessionId,
                    "url" to PluginLogger.sanitizeUrl(currentUrl),
                    "skipped" to payload.optBoolean("skipped", false),
                    "started" to payload.optBoolean("started", false),
                    "committed" to payload.optBoolean("committed", false),
                ),
            )
        }
        onComplete()
    }
}

internal fun buildPluginRuntimeScript(
    request: WebSessionRequest,
    currentUrl: String,
    networkPackets: Map<String, List<WebNetworkPacket>> = emptyMap(),
    force: Boolean = false,
): String {
    require(request.entryScript.length <= MAX_ENTRY_SCRIPT_CHARS) { "插件入口脚本超过注入长度限制" }
    val normalizedEntry = normalizePluginEntryScriptForWebView(request.entryScript)
    val entryLiteral = normalizedEntry.toJsStringLiteral()
    val tokenLiteral = request.token.toJsStringLiteral()
    val sessionLiteral = request.sessionId.toJsStringLiteral()
    val currentUrlLiteral = currentUrl.toJsStringLiteral()
    val termIdLiteral = request.termId.toJsStringLiteral()
    val timingSlotsLiteral = Json.encodeToString(request.timingSlots).toJsStringLiteral()
    val permissionLiteral = request.permissions.map { it.id }.toJsStringArrayLiteral()
    val allowedHostsLiteral = request.allowedHosts.toJsStringArrayLiteral()
    val networkPacketLiteral = networkPackets.toNetworkPacketJsonLiteral()
    val networkCaptureLiteral = request.networkCaptures.toNetworkCaptureJsonLiteral()
    val networkCaptureIdsLiteral = request.networkCaptures.map { it.id }.toJsStringArrayLiteral()
    val maxOutputBytes = request.limits.maxOutputBytes
    return """
        (() => {
          const pluginSource = $entryLiteral;
          const token = $tokenLiteral;
          const sessionId = $sessionLiteral;
          const currentUrl = $currentUrlLiteral;
          const termId = $termIdLiteral;
          const timingSlots = JSON.parse($timingSlotsLiteral);
          const permissions = new Set($permissionLiteral);
          const allowedHosts = $allowedHostsLiteral.map((host) => (host || "").toLowerCase());
          const networkCaptureIds = new Set($networkCaptureIdsLiteral);
          const networkCaptures = $networkCaptureLiteral;
          const networkPackets = $networkPacketLiteral;
          const forceRun = $force;
          const retryIncompleteAfterMs = ${request.retryIncompleteAfterMs?.coerceIn(1_000, 60_000) ?: 0};
          const maxOutputBytes = $maxOutputBytes;
          const runKey = sessionId + "@" + currentUrl;
          window.__CURSIMPLE_PLUGIN_RUN_KEYS = window.__CURSIMPLE_PLUGIN_RUN_KEYS || {};
          window.__CURSIMPLE_PLUGIN_RUNNING_KEYS = window.__CURSIMPLE_PLUGIN_RUNNING_KEYS || {};
          window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS = window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS || {};
          window.__CURSIMPLE_PLUGIN_RETRY_AT = window.__CURSIMPLE_PLUGIN_RETRY_AT || {};
          window.__CURSIMPLE_PLUGIN_HOLD_KEYS = window.__CURSIMPLE_PLUGIN_HOLD_KEYS || {};
          const byteLength = (value) => {
            const text = (value ?? "") + "";
            try {
              return new TextEncoder().encode(text).length;
            } catch (error) {
              return text.length;
            }
          };
          const ensurePermission = (permission) => {
            if (!permissions.has(permission)) {
              throw new Error("插件未声明权限: " + permission);
            }
          };
          const ensureAllowedUrl = (value) => {
            const url = new URL(value, window.location.href);
            const host = (url.hostname || "").toLowerCase();
            const allowed = allowedHosts.some((item) => host === item || host.endsWith("." + item));
            if (!allowed) {
              throw new Error("URL 不在 allowedHosts 中: " + host);
            }
            return url;
          };
          const normalizeHeaderMap = (headers) => {
            const output = {};
            try {
              if (!headers) return output;
              if (headers instanceof Headers) {
                headers.forEach((value, key) => output[(key || "").toLowerCase()] = (value ?? "") + "");
                return output;
              }
              if (Array.isArray(headers)) {
                headers.forEach((entry) => {
                  if (Array.isArray(entry) && entry.length >= 2) {
                    output[((entry[0] ?? "") + "").toLowerCase()] = (entry[1] ?? "") + "";
                  }
                });
                return output;
              }
              Object.keys(headers).forEach((key) => output[(key || "").toLowerCase()] = (headers[key] ?? "") + "");
            } catch (error) {}
            return output;
          };
          const filterHeaders = (headers, allowedNames) => {
            const allowed = new Set((allowedNames || []).map((item) => (item || "").toLowerCase()));
            if (!allowed.size) return {};
            const normalized = normalizeHeaderMap(headers);
            const output = {};
            Object.keys(normalized).forEach((key) => {
              if (allowed.has(key)) output[key] = normalized[key];
            });
            return output;
          };
          const parseRawHeaders = (raw) => {
            const output = {};
            ((raw || "") + "").split(/\r?\n/).forEach((line) => {
              const index = line.indexOf(":");
              if (index > 0) {
                const key = line.slice(0, index).trim().toLowerCase();
                const value = line.slice(index + 1).trim();
                if (key) output[key] = value;
              }
            });
            return output;
          };
          const urlPathContains = (url, expected) => {
            try { return (new URL(url, window.location.href).pathname || "").toLowerCase().includes((expected || "").toLowerCase()); }
            catch (error) { return false; }
          };
          const hostMatches = (url, expected) => {
            try {
              const host = (new URL(url, window.location.href).hostname || "").toLowerCase();
              const target = (expected || "").toLowerCase();
              return !!target && (host === target || host.endsWith("." + target));
            } catch (error) {
              return false;
            }
          };
          const findNetworkCapture = (url, method) => {
            return networkCaptures.find((spec) => {
              if (!spec || !spec.id) return false;
              if (spec.method && spec.method.toLowerCase() !== (method || "").toLowerCase()) return false;
              if (spec.urlContains && !((url || "").toLowerCase().includes(spec.urlContains.toLowerCase()))) return false;
              if (spec.urlHost && !hostMatches(url, spec.urlHost)) return false;
              if (spec.urlPathContains && !urlPathContains(url, spec.urlPathContains)) return false;
              return true;
            }) || null;
          };
          const bodyAllowedForSpec = (spec, mimeType) => {
            if (!spec || !spec.captureResponseBody || spec.maxBodyBytes <= 0) return false;
            const normalized = (mimeType || "").split(";")[0].trim().toLowerCase();
            return (spec.responseBodyMimeTypes || [])
              .map((item) => (item || "").toLowerCase().trim())
              .filter(Boolean)
              .some((item) => normalized === item);
          };
          const pushNetworkPacket = (spec, packet) => {
            if (!spec || !packet) return;
            window.__CURSIMPLE_NETWORK_PACKETS = window.__CURSIMPLE_NETWORK_PACKETS || {};
            const id = spec.id;
            const list = window.__CURSIMPLE_NETWORK_PACKETS[id] || [];
            list.push(packet);
            const maxPackets = Math.max(1, Math.min(spec.maxPackets || 8, 32));
            while (list.length > maxPackets) list.shift();
            window.__CURSIMPLE_NETWORK_PACKETS[id] = list;
          };
          const installNetworkHooks = () => {
            if (!permissions.has("web.capture_packet") || !networkCaptures.length || window.__CURSIMPLE_NETWORK_HOOKS_INSTALLED) {
              return;
            }
            window.__CURSIMPLE_NETWORK_HOOKS_INSTALLED = true;
            const originalFetch = window.fetch;
            if (typeof originalFetch === "function") {
              window.fetch = async function(input, init) {
                const method = ((init && init.method) || (input && input.method) || "GET") + "";
                const url = ((typeof input === "string" || input instanceof URL) ? input.toString() : (input && input.url)) || window.location.href;
                const spec = findNetworkCapture(url, method);
                const requestHeaders = filterHeaders((init && init.headers) || (input && input.headers), spec ? spec.requestHeaders : []);
                const requestBody = spec && spec.captureRequestBody && init && init.body && typeof init.body === "string"
                  ? init.body.slice(0, spec.maxBodyBytes || 0)
                  : null;
                const response = await originalFetch.apply(this, arguments);
                if (spec) {
                  const clone = response.clone();
                  const mimeType = clone.headers.get("content-type") || "";
                  let responseBody = null;
                  if (bodyAllowedForSpec(spec, mimeType)) {
                    try {
                      responseBody = (await clone.text()).slice(0, spec.maxBodyBytes || 0);
                    } catch (error) {}
                  }
                  pushNetworkPacket(spec, {
                    captureId: spec.id,
                    url,
                    method: method.toUpperCase(),
                    requestHeaders,
                    requestBody,
                    statusCode: response.status,
                    reasonPhrase: response.statusText || "",
                    mimeType: mimeType.split(";")[0].trim(),
                    responseHeaders: filterHeaders(response.headers, spec.responseHeaders),
                    responseBody,
                    timestamp: new Date().toISOString()
                  });
                }
                return response;
              };
            }
            const OriginalXHR = window.XMLHttpRequest;
            if (typeof OriginalXHR === "function") {
              window.XMLHttpRequest = function() {
                const xhr = new OriginalXHR();
                let xhrMethod = "GET";
                let xhrUrl = "";
                const xhrRequestHeaders = {};
                const originalOpen = xhr.open;
                const originalSetRequestHeader = xhr.setRequestHeader;
                const originalSend = xhr.send;
                xhr.open = function(method, url) {
                  xhrMethod = ((method || "GET") + "").toUpperCase();
                  xhrUrl = (url || window.location.href) + "";
                  return originalOpen.apply(xhr, arguments);
                };
                xhr.setRequestHeader = function(name, value) {
                  xhrRequestHeaders[((name || "") + "").toLowerCase()] = (value ?? "") + "";
                  return originalSetRequestHeader.apply(xhr, arguments);
                };
                xhr.send = function(body) {
                  const absoluteUrl = (() => {
                    try { return new URL(xhrUrl, window.location.href).href; }
                    catch (error) { return xhrUrl || window.location.href; }
                  })();
                  const spec = findNetworkCapture(absoluteUrl, xhrMethod);
                  if (spec) {
                    const requestBody = spec.captureRequestBody && typeof body === "string"
                      ? body.slice(0, spec.maxBodyBytes || 0)
                      : null;
                    xhr.addEventListener("loadend", () => {
                      const mimeType = xhr.getResponseHeader("content-type") || "";
                      let responseBody = null;
                      if (bodyAllowedForSpec(spec, mimeType)) {
                        try {
                          if (!xhr.responseType || xhr.responseType === "text") {
                            responseBody = ((xhr.responseText || "") + "").slice(0, spec.maxBodyBytes || 0);
                          }
                        } catch (error) {}
                      }
                      pushNetworkPacket(spec, {
                        captureId: spec.id,
                        url: absoluteUrl,
                        method: xhrMethod,
                        requestHeaders: filterHeaders(xhrRequestHeaders, spec.requestHeaders),
                        requestBody,
                        statusCode: xhr.status,
                        reasonPhrase: xhr.statusText || "",
                        mimeType: mimeType.split(";")[0].trim(),
                        responseHeaders: filterHeaders(parseRawHeaders(xhr.getAllResponseHeaders()), spec.responseHeaders),
                        responseBody,
                        timestamp: new Date().toISOString()
                      });
                    });
                  }
                  return originalSend.apply(xhr, arguments);
                };
                return xhr;
              };
            }
          };
          installNetworkHooks();
          const scheduleCourses = [];
          const scheduleApi = {
            addCourse(course) {
              ensurePermission("schedule.write");
              if (!course || typeof course !== "object") {
                throw new Error("课程必须是对象");
              }
              scheduleCourses.push(course);
              return course;
            },
            commit(input) {
              ensurePermission("schedule.write");
              const source = input && typeof input === "object" ? input : {};
              const courses = Array.isArray(source.courses) ? source.courses : scheduleCourses;
              const draft = {
                termId: source.termId || termId || "",
                courses,
                updatedAt: source.updatedAt || new Date().toISOString(),
                termStartDate: typeof source.termStartDate === "string" ? source.termStartDate : null
              };
              const json = JSON.stringify(draft);
              if (byteLength(json) > maxOutputBytes) {
                throw new Error("课程草稿超过输出大小限制");
              }
              window.__CURSIMPLE_SCHEDULE_DRAFT_JSON = json;
              return draft;
            }
          };
        const webApi = {
            open(url) {
              ensurePermission("web.navigate");
              const next = ensureAllowedUrl(url);
              window.location.href = next.href;
              return new Promise(() => {});
            },
            fill(selector, value) {
              ensurePermission("web.inject_script");
              const node = document.querySelector(selector);
              if (!node) return false;
              node.value = value ?? "";
              node.dispatchEvent(new Event("input", { bubbles: true }));
              node.dispatchEvent(new Event("change", { bubbles: true }));
              return true;
            },
            click(selector) {
              ensurePermission("web.inject_script");
              const node = document.querySelector(selector);
              if (!node) return false;
              node.click();
              return true;
            },
            text(selector) {
              ensurePermission("web.read_dom");
              const node = document.querySelector(selector);
              return node ? (node.textContent || "").trim() : "";
            },
            query(selector, mapper) {
              ensurePermission("web.read_dom");
              const node = document.querySelector(selector);
              if (!node) return null;
              return typeof mapper === "function" ? mapper(node) : node;
            },
            queryAll(selector, mapper) {
              ensurePermission("web.read_dom");
              const nodes = Array.from(document.querySelectorAll(selector));
              return typeof mapper === "function" ? nodes.map((node) => mapper(node)) : nodes;
            },
            cookies() {
              ensurePermission("web.read_cookies");
              return document.cookie || "";
            },
            setUserAgent(userAgent) {
              if (!window.CurSimplePluginBridge || typeof window.CurSimplePluginBridge.postMessage !== "function") {
                throw new Error("当前运行时不支持设置 User-Agent");
              }
              const operationId = "ua-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2);
              window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS = window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS || {};
              window.__CURSIMPLE_PLUGIN_USER_AGENT_ACK = function(id, ok, message) {
                const waiter = window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS && window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS[id];
                if (!waiter) return;
                delete window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS[id];
                if (ok) waiter.resolve(true);
                else waiter.reject(new Error(message || "User-Agent 无效"));
              };
              return new Promise((resolve, reject) => {
                // The host answers asynchronously through the ACK above; a lost answer must not hang the caller.
                const timer = setTimeout(() => {
                  if (!window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS[operationId]) return;
                  delete window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS[operationId];
                  reject(new Error("User-Agent 设置超时"));
                }, 5000);
                window.__CURSIMPLE_PLUGIN_USER_AGENT_WAITERS[operationId] = {
                  resolve: (value) => { clearTimeout(timer); resolve(value); },
                  reject: (error) => { clearTimeout(timer); reject(error); },
                };
                window.CurSimplePluginBridge.postMessage(JSON.stringify({
                  op: "setUserAgent",
                  id: operationId,
                  value: (userAgent ?? "") + "",
                }));
              });
            },
            packets(id) {
              ensurePermission("web.capture_packet");
              if (!networkCaptureIds.has(id)) {
                throw new Error("插件未声明数据包: " + id);
              }
              const livePackets = (window.__CURSIMPLE_NETWORK_PACKETS && window.__CURSIMPLE_NETWORK_PACKETS[id]) || null;
              const packets = livePackets || networkPackets[id];
              return Array.isArray(packets) ? packets.slice() : [];
            },
            packet(id) {
              const packets = webApi.packets(id);
              return packets.length > 0 ? packets[packets.length - 1] : null;
            }
          };
          const ctx = {
            token,
            term: { id: termId || "", slotTimes: timingSlots },
            // true only when the user explicitly triggered this run, such as pressing upload.
            manual: forceRun,
            permissions: Array.from(permissions),
            allowedHosts,
            web: webApi,
            schedule: scheduleApi,
            network: {
              fetch(url, options) {
                ensurePermission("network.fetch");
                const next = ensureAllowedUrl(url);
                return fetch(next.href, options || {});
              }
            },
            log: {
              info(...args) { console.log("[CurSimple plugin]", ...args); },
              warn(...args) { console.warn("[CurSimple plugin]", ...args); },
              error(...args) { console.error("[CurSimple plugin]", ...args); },
              event(name, fields) {
                if (!name || typeof name !== "string") return;
                const level = (fields && fields.level) || "info";
                const cleanFields = {};
                if (fields && typeof fields === "object") {
                  for (const key of Object.keys(fields)) {
                    if (key === "level") continue;
                    if (cleanFields.__count__ === undefined) cleanFields.__count__ = 0;
                    if (cleanFields.__count__ >= 32) break;
                    const value = fields[key];
                    if (value == null) continue;
                    if (typeof value === "boolean" || typeof value === "number" || typeof value === "string") {
                      cleanFields[key] = value;
                      cleanFields.__count__ += 1;
                    } else {
                      try { cleanFields[key] = JSON.stringify(value).slice(0, 512); cleanFields.__count__ += 1; } catch (e) {}
                    }
                  }
                  delete cleanFields.__count__;
                }
                try {
                  if (window.CurSimplePluginBridge && typeof window.CurSimplePluginBridge.postMessage === "function") {
                    window.CurSimplePluginBridge.postMessage(JSON.stringify({
                      op: "logEvent",
                      level: level,
                      event: name,
                      fields: JSON.stringify(cleanFields),
                    }));
                    return;
                  }
                } catch (e) {}
                console.log("[CurSimple plugin]", name, cleanFields);
              }
            }
          };
          try {
            if (!forceRun && window.__CURSIMPLE_PLUGIN_HOLD_KEYS[runKey]) {
              return JSON.stringify({ok:true,skipped:true,held:true,committed:!!window.__CURSIMPLE_SCHEDULE_DRAFT_JSON});
            }
            if (retryIncompleteAfterMs > 0 && (window.__CURSIMPLE_PLUGIN_RUNNING_KEYS[runKey] ||
                window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS[sessionId] ||
                (!forceRun && Date.now() < (window.__CURSIMPLE_PLUGIN_RETRY_AT[runKey] || 0)))) {
              return JSON.stringify({ok:true,skipped:true,committed:!!window.__CURSIMPLE_SCHEDULE_DRAFT_JSON});
            }
            if (!forceRun && window.__CURSIMPLE_PLUGIN_RUN_KEYS[runKey]) {
              return JSON.stringify({
                ok: true,
                skipped: true,
                committed: !!window.__CURSIMPLE_SCHEDULE_DRAFT_JSON
              });
            }
            window.__CURSIMPLE_PLUGIN_RUN_KEYS[runKey] = true;
            if (retryIncompleteAfterMs > 0) {
              window.__CURSIMPLE_PLUGIN_RUNNING_KEYS[runKey] = true;
              window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS[sessionId] = true;
            }
            if (forceRun && retryIncompleteAfterMs > 0) delete window.__CURSIMPLE_SCHEDULE_DRAFT_JSON;
            // A manual run releases any hold the plugin asked for.
            if (forceRun) delete window.__CURSIMPLE_PLUGIN_HOLD_KEYS[runKey];
            if (forceRun) delete window.__CURSIMPLE_PLUGIN_RUN_ERROR;
            window.__CURSIMPLE_PLUGIN_RUNTIME_ERROR = "";
            const runFactory = new Function(pluginSource + "\n; return (typeof run === 'function' ? run : null);");
            const run = runFactory();
            if (typeof run !== "function") {
              throw new Error("插件入口缺少 run(ctx)");
            }
            Promise.resolve(run(ctx))
              .then((result) => {
                if (result && typeof result === "object" && Array.isArray(result.courses)) {
                  scheduleApi.commit(result);
                }
                if (result && typeof result === "object" && result.error) {
                  window.__CURSIMPLE_PLUGIN_RUN_ERROR = JSON.stringify({ error: String(result.error), count: Number(result.count) || 0 });
                }
                // The plugin reports it cannot finish unattended; stop retrying until the user uploads.
                if (result && typeof result === "object" && result.hold === true) {
                  window.__CURSIMPLE_PLUGIN_HOLD_KEYS[runKey] = true;
                }
              })
              .catch((error) => {
                window.__CURSIMPLE_PLUGIN_RUNTIME_ERROR = (error && error.message) ? error.message : String(error);
              })
              .finally(() => {
                if (retryIncompleteAfterMs > 0) {
                  delete window.__CURSIMPLE_PLUGIN_RUNNING_KEYS[runKey];
                  delete window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS[sessionId];
                  if (!window.__CURSIMPLE_SCHEDULE_DRAFT_JSON) {
                    delete window.__CURSIMPLE_PLUGIN_RUN_KEYS[runKey];
                    if (!window.__CURSIMPLE_PLUGIN_HOLD_KEYS[runKey]) {
                      window.__CURSIMPLE_PLUGIN_RETRY_AT[runKey] = Date.now() + retryIncompleteAfterMs;
                    }
                  }
                }
              });
            return JSON.stringify({ ok: true, started: true, committed: !!window.__CURSIMPLE_SCHEDULE_DRAFT_JSON });
          } catch (error) {
            if (retryIncompleteAfterMs > 0) {
              delete window.__CURSIMPLE_PLUGIN_RUNNING_KEYS[runKey];
              delete window.__CURSIMPLE_PLUGIN_RUNNING_SESSIONS[sessionId];
              delete window.__CURSIMPLE_PLUGIN_RUN_KEYS[runKey];
              window.__CURSIMPLE_PLUGIN_RETRY_AT[runKey] = Date.now() + retryIncompleteAfterMs;
            }
            return JSON.stringify({ ok: false, error: (error && error.message) ? error.message : String(error) });
          }
        })();
    """.trimIndent()
}

internal fun normalizePluginEntryScriptForWebView(source: String): String {
    return source
        .replace(Regex("""\bexport\s+default\s+async\s+function\s+run\s*\(""")) {
            "async function run("
        }
        .replace(Regex("""\bexport\s+default\s+function\s+run\s*\(""")) {
            "function run("
        }
        .replace(Regex("""\bexport\s+default\s+async\s+function\s*\(""")) {
            "async function run("
        }
        .replace(Regex("""\bexport\s+default\s+function\s*\(""")) {
            "function run("
        }
        .replace(Regex("""\bexport\s+async\s+function\s+run\s*\(""")) {
            "async function run("
        }
        .replace(Regex("""\bexport\s+function\s+run\s*\(""")) {
            "function run("
        }
        .replace(Regex("""(?m)^\s*export\s*\{\s*run\s*\}\s*;?\s*$"""), "")
}

private fun collectCookies(
    cookieManager: CookieManager,
    allowedHosts: List<String>,
    currentUrl: String,
): Map<String, String> {
    val cookieSources = buildList {
        if (currentUrl.isNotBlank()) {
            add(currentUrl)
        }
        allowedHosts.forEach { add("https://$it/") }
    }.distinct()
    val cookies = linkedMapOf<String, String>()
    cookieSources.forEach { source ->
        cookieManager.getCookie(source)
            .orEmpty()
            .split(";")
            .mapNotNull { token ->
                val pair = token.trim().split("=", limit = 2)
                if (pair.size == 2) {
                    pair[0] to pair[1]
                } else {
                    null
                }
            }.forEach { (key, value) ->
                cookies[key] = value
            }
    }
    return cookies
}

fun effectiveCaptureSpecs(request: WebSessionRequest): List<WebSessionCaptureSpec> {
    if (request.capturePackets.isNotEmpty()) {
        return request.capturePackets
    }
    val legacyCompletion = request.completionUrlContains?.takeIf(String::isNotBlank)
    if (legacyCompletion == null && request.captureSelectors.isEmpty()) {
        return emptyList()
    }
    return listOf(
        WebSessionCaptureSpec(
            id = request.sessionId,
            required = true,
            urlContains = legacyCompletion,
            captureSelectors = request.captureSelectors,
        ),
    )
}

fun captureSelectorsForRequest(request: WebSessionRequest): List<String> {
    return rawCaptureSelectorsForRequest(request).boundedCaptureSelectors()
}

fun requiredCapturePacketIds(request: WebSessionRequest): Set<String> {
    return effectiveCaptureSpecs(request)
        .filter(WebSessionCaptureSpec::required)
        .map(WebSessionCaptureSpec::id)
        .toSet()
}

fun requiredCapturePacketCount(request: WebSessionRequest): Int {
    return requiredCapturePacketIds(request).size
}

fun readyCaptureSpecs(request: WebSessionRequest, packet: WebSessionPacket): List<WebSessionCaptureSpec> {
    return effectiveCaptureSpecs(request).filter { spec -> isCaptureSpecReady(spec, packet) }
}

fun hasAllRequiredCapturePackets(
    request: WebSessionRequest,
    packets: Map<String, WebCapturedPacket>,
): Boolean {
    val requiredIds = requiredCapturePacketIds(request)
    return requiredIds.isNotEmpty() && packets.keys.containsAll(requiredIds)
}

fun isCaptureSpecReady(spec: WebSessionCaptureSpec, packet: WebSessionPacket): Boolean {
    if (spec.id.isBlank()) {
        return false
    }
    val urlContains = spec.urlContains
    val urlHost = spec.urlHost
    val urlPathContains = spec.urlPathContains
    if (!urlContains.isNullOrBlank() && !packet.finalUrl.contains(urlContains, ignoreCase = true)) {
        return false
    }
    if (!urlHost.isNullOrBlank() && !urlHostMatches(packet.finalUrl, urlHost)) {
        return false
    }
    if (!urlPathContains.isNullOrBlank() && !urlPathContains(packet.finalUrl, urlPathContains)) {
        return false
    }
    if (packet.cookies.size < spec.minCookieCount) {
        return false
    }
    if (packet.localStorageSnapshot.size < spec.minLocalStorageCount) {
        return false
    }
    if (packet.sessionStorageSnapshot.size < spec.minSessionStorageCount) {
        return false
    }
    if (!spec.requiredCookies.all(packet.cookies::containsKey)) {
        return false
    }
    if (!spec.requiredLocalStorageKeys.all(packet.localStorageSnapshot::containsKey)) {
        return false
    }
    if (!spec.requiredSessionStorageKeys.all(packet.sessionStorageSnapshot::containsKey)) {
        return false
    }
    val requiredSelectors = spec.requiredSelectors.ifEmpty { spec.captureSelectors }
        .filter(String::isNotBlank)
        .distinct()
    val boundedSelectors = requiredSelectors.boundedCaptureSelectors()
    if (boundedSelectors.size != requiredSelectors.size) {
        return false
    }
    return boundedSelectors.all { selector -> !packet.capturedFields[selector].isNullOrBlank() }
}

fun aggregateWebSessionPacket(
    request: WebSessionRequest,
    latestPacket: WebSessionPacket,
    packets: Map<String, WebCapturedPacket>,
    networkPackets: Map<String, List<WebNetworkPacket>> = emptyMap(),
): WebSessionPacket {
    val orderedPackets = effectiveCaptureSpecs(request)
        .mapNotNull { spec -> packets[spec.id]?.let { spec.id to it } }
        .toMap() + packets.filterKeys { id -> effectiveCaptureSpecs(request).none { it.id == id } }
    val mergedCookies = linkedMapOf<String, String>()
    val mergedLocalStorage = linkedMapOf<String, String>()
    val mergedSessionStorage = linkedMapOf<String, String>()
    val mergedFields = linkedMapOf<String, String>()
    orderedPackets.values.forEach { packet ->
        mergedCookies.putAll(packet.cookies)
        mergedLocalStorage.putAll(packet.localStorageSnapshot)
        mergedSessionStorage.putAll(packet.sessionStorageSnapshot)
        packet.capturedFields.forEach { (key, value) ->
            mergedFields[key] = value
            mergedFields["${packet.id}.$key"] = value
        }
    }
    mergedCookies.putAll(latestPacket.cookies)
    mergedLocalStorage.putAll(latestPacket.localStorageSnapshot)
    mergedSessionStorage.putAll(latestPacket.sessionStorageSnapshot)
    latestPacket.capturedFields.forEach { (key, value) -> mergedFields[key] = value }
    return latestPacket.copy(
        cookies = mergedCookies,
        localStorageSnapshot = mergedLocalStorage,
        sessionStorageSnapshot = mergedSessionStorage,
        capturedFields = mergedFields,
        capturedPackets = orderedPackets,
        networkPackets = networkPackets,
    )
}

fun WebSessionPacket.toCapturedPacket(packetId: String): WebCapturedPacket {
    return WebCapturedPacket(
        id = packetId,
        finalUrl = finalUrl,
        cookies = cookies,
        localStorageSnapshot = localStorageSnapshot,
        sessionStorageSnapshot = sessionStorageSnapshot,
        htmlDigest = htmlDigest,
        capturedFields = capturedFields,
        timestamp = timestamp,
    )
}

private fun urlHostMatches(url: String, expectedHost: String): Boolean {
    val actualHost = runCatching { java.net.URL(url).host.lowercase() }.getOrNull() ?: return false
    val expected = expectedHost.lowercase()
    return actualHost == expected || actualHost.endsWith(".$expected")
}

private fun urlPathContains(url: String, expectedPathPart: String): Boolean {
    val path = runCatching { java.net.URL(url).path }.getOrDefault("")
    return path.contains(expectedPathPart, ignoreCase = true)
}

fun isAllowedHost(url: String, allowedHosts: List<String>): Boolean {
    return runCatching { java.net.URL(url).host.lowercase() }.getOrNull()?.let { host ->
        allowedHosts.any { allowed ->
            val normalizedAllowed = allowed.trim().lowercase()
            host == normalizedAllowed || host.endsWith(".$normalizedAllowed")
        }
    } ?: false
}

fun autoNavigateTargetForRequest(
    request: WebSessionRequest,
    currentUrl: String,
    alreadyNavigatedUrls: Set<String>,
): String? {
    val trigger = request.autoNavigateOnUrlContains?.trim().orEmpty()
    val target = request.autoNavigateToUrl?.trim().orEmpty()
    if (trigger.isBlank() || target.isBlank()) {
        return null
    }
    val matchesTrigger = if (trigger.startsWith("http", ignoreCase = true)) {
        currentUrl.contains(trigger, ignoreCase = true)
    } else {
        urlPathContains(currentUrl, trigger)
    }
    if (!matchesTrigger) {
        return null
    }
    if (currentUrl.equals(target, ignoreCase = true)) {
        return null
    }
    if (alreadyNavigatedUrls.any { it.equals(target, ignoreCase = true) }) {
        return null
    }
    if (!isAllowedHost(target, request.allowedHosts)) {
        return null
    }
    return target
}

fun Long.normalizedCompletionStableDelayMs(): Long {
    return coerceIn(0L, MAX_COMPLETION_STABLE_DELAY_MS)
        .takeIf { it > 0L }
        ?: DEFAULT_COMPLETION_STABLE_DELAY_MS
}

fun isCompletionPageStable(capturedUrl: String, activeUrl: String): Boolean {
    if (capturedUrl.isBlank() || activeUrl.isBlank()) {
        return false
    }
    val captured = runCatching { java.net.URI(capturedUrl).normalize() }.getOrNull() ?: return false
    val active = runCatching { java.net.URI(activeUrl).normalize() }.getOrNull() ?: return false
    val capturedHost = captured.host.orEmpty()
    val activeHost = active.host.orEmpty()
    return captured.scheme.equals(active.scheme, ignoreCase = true) &&
        capturedHost.equals(activeHost, ignoreCase = true) &&
        effectiveUriPort(captured) == effectiveUriPort(active) &&
        captured.rawPath.orEmpty() == active.rawPath.orEmpty()
}

private fun effectiveUriPort(uri: java.net.URI): Int {
    if (uri.port >= 0) {
        return uri.port
    }
    return when (uri.scheme?.lowercase(Locale.ROOT)) {
        "http" -> 80
        "https" -> 443
        else -> -1
    }
}

private fun isInternalWebViewUrl(url: String): Boolean {
    return url.startsWith("about:", ignoreCase = true) ||
        url.startsWith("javascript:", ignoreCase = true) ||
        url.startsWith("data:", ignoreCase = true) ||
        url.startsWith("blob:", ignoreCase = true)
}

fun shouldSurfaceConsoleError(message: String?): Boolean {
    val normalized = message.orEmpty().trim()
    if (normalized.isBlank()) {
        return false
    }
    val knownEamsNoise = listOf(
        "beangle is not defined",
        "jQuery is not defined",
        "bg is not defined",
        "uncaught (in promise) undefined",
        "uncaught (in promise) null",
    )
    return knownEamsNoise.none { normalized.contains(it, ignoreCase = true) }
}

fun normalizePluginUserAgent(value: String?): String? {
    val normalized = value.orEmpty()
        .replace(Regex("[\\r\\n\\t\\u0000-\\u001F\\u007F]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return normalized
        .takeIf { it.isNotBlank() }
        ?.takeIf { it.length <= MAX_PLUGIN_USER_AGENT_LENGTH }
}

private fun rawCaptureSelectorsForRequest(request: WebSessionRequest): List<String> {
    return (
        request.captureSelectors +
            effectiveCaptureSpecs(request).flatMap { spec -> spec.captureSelectors + spec.requiredSelectors }
        )
        .filter(String::isNotBlank)
        .distinct()
}

private fun List<String>.boundedCaptureSelectors(): List<String> {
    return asSequence()
        .filter { it.isNotBlank() && it.length <= MAX_CAPTURE_SELECTOR_LENGTH }
        .distinct()
        .take(MAX_CAPTURE_SELECTOR_COUNT)
        .toList()
}

internal fun List<String>.toCaptureSelectorArrayScript(): String {
    val boundedSelectors = boundedCaptureSelectors()
    if (boundedSelectors.isEmpty()) {
        return "[]"
    }
    val builder = StringBuilder()
    builder.append('[')
    var hasSelector = false
    for (selector in boundedSelectors) {
        val checkpoint = builder.length
        if (hasSelector) {
            builder.append(',')
        }
        if (!builder.appendQuotedJsString(selector, MAX_CAPTURE_SELECTOR_LENGTH)) {
            builder.setLength(checkpoint)
            continue
        }
        if (builder.length > MAX_CAPTURE_SELECTOR_SCRIPT_LENGTH) {
            builder.setLength(checkpoint)
            break
        }
        hasSelector = true
    }
    builder.append(']')
    return builder.toString()
}

private fun List<String>.toJsStringArrayLiteral(): String {
    return joinToString(prefix = "[", postfix = "]") { it.toJsStringLiteral() }
}

private fun Map<String, List<WebNetworkPacket>>.toNetworkPacketJsonLiteral(): String {
    return buildString {
        append('{')
        this@toNetworkPacketJsonLiteral.entries.forEachIndexed { index, entry ->
            if (index > 0) append(',')
            append(entry.key.toJsStringLiteral())
            append(':')
            append('[')
            entry.value.forEachIndexed { packetIndex, packet ->
                if (packetIndex > 0) append(',')
                append(packet.toJsonLiteral())
            }
            append(']')
        }
        append('}')
    }
}

private fun List<PluginNetworkCaptureSpec>.toNetworkCaptureJsonLiteral(): String {
    return buildString {
        append('[')
        this@toNetworkCaptureJsonLiteral.forEachIndexed { index, spec ->
            if (index > 0) append(',')
            append(spec.toJsonLiteral())
        }
        append(']')
    }
}

private fun PluginNetworkCaptureSpec.toJsonLiteral(): String {
    return buildString {
        append('{')
        appendJsonField("id", id)
        append(',')
        append("\"required\":").append(required)
        method?.let {
            append(',')
            appendJsonField("method", it)
        }
        urlContains?.let {
            append(',')
            appendJsonField("urlContains", it)
        }
        urlHost?.let {
            append(',')
            appendJsonField("urlHost", it)
        }
        urlPathContains?.let {
            append(',')
            appendJsonField("urlPathContains", it)
        }
        append(',')
        appendJsonArrayField("requestHeaders", requestHeaders)
        append(',')
        appendJsonArrayField("responseHeaders", responseHeaders)
        append(',')
        append("\"captureRequestBody\":").append(captureRequestBody)
        append(',')
        append("\"captureResponseBody\":").append(captureResponseBody)
        append(',')
        appendJsonArrayField("responseBodyMimeTypes", responseBodyMimeTypes)
        append(',')
        append("\"maxBodyBytes\":").append(safeMaxBodyBytes())
        append(',')
        append("\"maxPackets\":").append(maxPackets.coerceIn(1, 32))
        append('}')
    }
}

private fun WebNetworkPacket.toJsonLiteral(): String {
    return buildString {
        append('{')
        appendJsonField("captureId", captureId)
        append(',')
        appendJsonField("url", url)
        append(',')
        appendJsonField("method", method)
        append(',')
        appendJsonObjectField("requestHeaders", requestHeaders)
        requestBody?.let {
            append(',')
            appendJsonField("requestBody", it)
        }
        statusCode?.let {
            append(',')
            append("\"statusCode\":").append(it)
        }
        reasonPhrase?.let {
            append(',')
            appendJsonField("reasonPhrase", it)
        }
        mimeType?.let {
            append(',')
            appendJsonField("mimeType", it)
        }
        append(',')
        appendJsonObjectField("responseHeaders", responseHeaders)
        responseBody?.let {
            append(',')
            appendJsonField("responseBody", it)
        }
        append(',')
        appendJsonField("timestamp", timestamp)
        append('}')
    }
}

private fun StringBuilder.appendJsonField(name: String, value: String) {
    append(name.toJsStringLiteral())
    append(':')
    append(value.toJsStringLiteral())
}

private fun StringBuilder.appendJsonObjectField(name: String, values: Map<String, String>) {
    append(name.toJsStringLiteral())
    append(':')
    append('{')
    values.entries.forEachIndexed { index, entry ->
        if (index > 0) append(',')
        append(entry.key.toJsStringLiteral())
        append(':')
        append(entry.value.toJsStringLiteral())
    }
    append('}')
}

private fun StringBuilder.appendJsonArrayField(name: String, values: List<String>) {
    append(name.toJsStringLiteral())
    append(':')
    append('[')
    values.forEachIndexed { index, value ->
        if (index > 0) append(',')
        append(value.toJsStringLiteral())
    }
    append(']')
}

private fun String.toJsStringLiteral(maxLength: Int = Int.MAX_VALUE): String {
    val builder = StringBuilder()
    require(builder.appendQuotedJsString(this, maxLength)) { "字符串无法编码为 JS 字符串" }
    return builder.toString()
}

private fun StringBuilder.appendQuotedJsString(value: String, maxLength: Int): Boolean {
    if (value.length > maxLength) {
        return false
    }
    append('"')
    value.forEach { char ->
        when (char) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\u2028' -> append("\\u2028")
            '\u2029' -> append("\\u2029")
            else -> append(char)
        }
    }
    append('"')
    return true
}

private fun sha256(value: String): String {
    return MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

fun decodeJavascriptPayload(raw: String?): JSONObject {
    return runCatching { JSONObject(normalizeJavascriptPayload(raw)) }
        .getOrDefault(JSONObject())
}

fun normalizeJavascriptPayload(raw: String?): String {
    val candidate = raw.orEmpty().trim()
    if (candidate.isBlank() || candidate == "null") {
        return "{}"
    }
    val normalized = if (candidate.startsWith("\"") && candidate.endsWith("\"")) {
        candidate
            .removePrefix("\"")
            .removeSuffix("\"")
            .replace("\\\\", "\\")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
    } else {
        candidate
    }
    return normalized.trim()
        .takeIf { it.startsWith("{") && it.endsWith("}") }
        ?: "{}"
}

private fun JSONObject?.toStringMap(): Map<String, String> {
    if (this == null) {
        return emptyMap()
    }
    val result = linkedMapOf<String, String>()
    val iterator = keys()
    while (iterator.hasNext()) {
        val key = iterator.next()
        result[key] = optString(key, "")
    }
    return result
}

fun JSONObject.optNullableString(name: String): String? {
    if (!has(name) || isNull(name)) {
        return null
    }
    return normalizeNullablePayloadString(optString(name))
}

fun normalizeNullablePayloadString(raw: String?): String? {
    val value = raw.orEmpty().trim()
    return value.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
}

/** Turns the parser's reason into the message shown on the session page. */
private fun generalImportFailureText(context: android.content.Context, runError: String?): String {
    val json = runCatching { org.json.JSONObject(runError.orEmpty()) }.getOrNull()
    return when (json?.optString("error")) {
        "no_table" -> context.getString(R.string.plugin_web_generic_fail_no_table)
        "no_courses" -> context.getString(R.string.plugin_web_generic_fail_no_courses)
        "incomplete" -> context.getString(R.string.plugin_web_generic_fail_incomplete, json.optInt("count"))
        else -> context.getString(R.string.plugin_web_generic_upload_failed)
    }
}
