package com.x500x.cursimple.app.ai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.AppDiagnosticsLogger
import com.x500x.cursimple.app.util.launchScheduleShare
import com.x500x.cursimple.core.kernel.model.courseConflictOrNull
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.typedClock
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.schedule.schedulePeriodText
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@Composable
internal fun AiScheduleConversationScreen(
    config: AiImportConfig,
    client: AiScheduleImportClient,
    termContext: String,
    timetables: AiTimetables? = null,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    settings: AiSettings? = null,
    visible: Boolean = true,
    previewContext: AiSchedulePreviewContext = AiSchedulePreviewContext(),
    mcpToolExecutor: AiMcpToolExecutor? = null,
    today: LocalDate = LocalDate.now(),
    chats: AiChatSessions = remember { AiChatSessions() },
    recognize: (suspend (PreparedAiScheduleImage?, AiImportConfig, List<AiScheduleTurn>, String, String, Boolean) -> AiScheduleTurn)? = null,
) {
    val scope = rememberCoroutineScope()
    if (chats.loading) {
        if (visible) AiChatHistoryLoading(chats, onDismiss)
        return
    }
    val session = chats.active
    val tools = rememberAiChatTools(mcpToolExecutor, previewContext, timetables, session, visible && !chats.showingHistory)
    key(session.id) {
        session.Conversation(chats, scope, config, client, termContext, timetables, onOpenSettings, onDismiss,
            settings, visible, previewContext, tools, today, recognize)
    }
    if (visible && chats.showingHistory) AiChatHistory(chats)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatSession.Conversation(
    chats: AiChatSessions,
    scope: CoroutineScope,
    config: AiImportConfig,
    client: AiScheduleImportClient,
    termContext: String,
    timetables: AiTimetables?,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    settings: AiSettings?,
    visible: Boolean,
    previewContext: AiSchedulePreviewContext,
    tools: AiMcpToolExecutor?,
    today: LocalDate,
    recognize: (suspend (PreparedAiScheduleImage?, AiImportConfig, List<AiScheduleTurn>, String, String, Boolean) -> AiScheduleTurn)?,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val messageFocus = remember { FocusRequester() }
    val attachment = displayedImage(attachmentKey)
    val preparing = loadingImage || attachmentKey != null && attachment == null
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var attachmentMenu by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<Bitmap?>(null) }
    val currentDraft = history.lastOrNull(AiScheduleTurn::updatesDraft)
    val visibleHistory = remember(history, pending?.replacingId) {
        pending?.replacingId?.let { id -> history.takeWhile { it.id != id } } ?: history
    }
    val questionTurn = history.lastOrNull()?.takeIf { it.question != null }
    val courses = currentDraft?.courses.orEmpty()
    val selected = courses.filter { it.id in selection }
    fun previewDraft() {
        if (selected.isEmpty()) {
            reviewing = true
            return
        }
        reviewing = false
        preview = AiChatPreviewRequest(selected, showingSelection = selected.size < courses.size,
            termId = draftTarget, newTerm = draftNewTerm, comparisonOnly = currentDraft?.comparisonOnly == true)
    }
    val defaultTerm = stringResource(R.string.ai_chat_default_term)
    val defaultPrompt = stringResource(R.string.ai_chat_default_prompt)
    val quickPrompts = listOf(
        stringResource(R.string.ai_chat_quick_extract),
        stringResource(R.string.ai_chat_quick_check),
        stringResource(R.string.ai_chat_quick_explain),
        stringResource(R.string.ai_all_timetables),
    )
    val channelStore = remember(context.applicationContext) { AiChatChannelStore(context.applicationContext) }
    var channelPreferences by remember { mutableStateOf(AiChatChannelPreferences()) }
    var channelsLoading by remember { mutableStateOf(true) }
    val activeChannel = channelPreferences.channels.firstOrNull { it.id == channelPreferences.activeId }
    val modelOverride = channelPreferences.defaultModel.takeIf {
        channelPreferences.defaultEndpoint == aiEndpointOrNull(config.apiUrl)?.toString()
    }
    val activeConfig = activeChannel?.config ?: config.copy(model = modelOverride ?: config.model)
    val configured = activeConfig.isComplete
    val canEdit = (configured || tools != null || settings != null) && request == null && !saving
    LaunchedEffect(channelStore) {
        try {
            channelPreferences = channelStore.read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = resources.getString(R.string.ai_chat_channels_failed)
        } finally {
            channelsLoading = false
        }
    }

    fun changeChannels(value: AiChatChannelPreferences) {
        channelsLoading = true
        scope.launch {
            try {
                channelStore.write(value)
                channelPreferences = value
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = resources.getString(R.string.ai_chat_channels_failed)
            } finally {
                channelsLoading = false
            }
        }
    }

    fun loadImage(uri: Uri, deleteCapture: Boolean = false) {
        loadingImage = true
        error = null
        notice = null
        scope.launch {
            try {
                attach(client.prepareImage(context, uri))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = context.aiImportErrorText(failure) ?: resources.getString(R.string.ai_error_open_image)
                AppDiagnosticsLogger.warn("ai.image.failed", mapOf("type" to failure.javaClass.simpleName))
            } finally {
                loadingImage = false
                if (deleteCapture) withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                }
            }
        }
    }

    fun loadDocument(uri: Uri) {
        loadingImage = true
        error = null
        notice = null
        scope.launch {
            try {
                attach(client.prepareDocument(context, uri))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = context.aiImportErrorText(failure) ?: resources.getString(R.string.ai_error_document_read)
                AppDiagnosticsLogger.warn("ai.document.failed", mapOf("type" to failure.javaClass.simpleName))
            } finally {
                loadingImage = false
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadImage(uri)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadDocument(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        cameraUri = null
        if (uri != null && saved) loadImage(uri, deleteCapture = true)
        else if (uri != null) scope.launch(Dispatchers.IO) { runCatching { context.contentResolver.delete(uri, null, null) } }
    }
    fun launchCamera() {
        try {
            val directory = File(context.cacheDir, "ai-import").apply { mkdirs() }
            val file = File(directory, "capture-${SystemClock.elapsedRealtimeNanos()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraUri = uri
            camera.launch(uri)
        } catch (failure: Exception) {
            cameraUri?.let { uri -> scope.launch(Dispatchers.IO) { runCatching { context.contentResolver.delete(uri, null, null) } } }
            cameraUri = null
            error = resources.getString(R.string.ie_camera_failed)
            AppDiagnosticsLogger.warn("ai.camera.open_failed", mapOf("type" to failure.javaClass.simpleName))
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else error = resources.getString(R.string.ie_camera_permission_denied_photo)
    }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) followLatestReply = false
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { !listState.isScrollInProgress && !listState.canScrollForward }.collect { atEnd ->
            if (atEnd) followLatestReply = true
        }
    }
    val viewportHeight by remember { derivedStateOf { listState.layoutInfo.viewportSize.height } }
    LaunchedEffect(history.lastOrNull()?.id, pending, interruptedReceipt, stream, followLatestReply, viewportHeight) {
        if (!followLatestReply || listState.isScrollInProgress) return@LaunchedEffect
        if (history.isEmpty() && pending == null && interruptedReceipt == null) return@LaunchedEffect
        val pendingItems = if (pending != null) 2 else 0
        val interruptedItems = if (interruptedReceipt != null) 1 else 0
        listState.requestScrollToItem(visibleHistory.size * 2 + pendingItems + interruptedItems)
    }

    fun beginEdit(turn: AiScheduleTurn) {
        if (editingId == null) draftBeforeEdit = message to attachmentKey
        editingId = turn.id
        message = turn.prompt
        attachmentKey = turn.sourceKey.takeIf { turn.arrivedWithImage }
        error = null
        failedRequest = null
        interruptedReceipt = null
        messageFocus.requestFocus()
    }

    if (!visible) return
    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        val colors = MaterialTheme.colorScheme
        val background = colors.background
        val shareHost = LocalView.current
        val chatComposition = rememberCompositionContext()
        val density = LocalDensity.current
        val shareLabel = stringResource(R.string.ai_chat_share_screenshot)
        val focus = LocalFocusManager.current
        val screenEntrance = remember(motionEnabled) { Animatable(if (motionEnabled) 0f else 1f) }
        var closing by remember { mutableStateOf(false) }
        LaunchedEffect(motionEnabled) {
            if (motionEnabled) {
                screenEntrance.snapTo(0f)
                screenEntrance.animateTo(1f, tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate))
            } else screenEntrance.snapTo(1f)
        }
        fun dismissAnimated() {
            if (saving || closing) return
            if (!motionEnabled) {
                onDismiss()
                return
            }
            closing = true
            scope.launch {
                try {
                    screenEntrance.animateTo(0f, tween(180, easing = AppMotion.EmphasizedAccelerate))
                } finally {
                    onDismiss()
                }
            }
        }
        val topDivider by animateColorAsState(
            if (listState.canScrollBackward) colors.outlineVariant else colors.outlineVariant.copy(alpha = 0f),
            animationSpec = if (motionEnabled) tween(180, easing = AppMotion.EmphasizedDecelerate) else snap(),
            label = "chatTopDivider",
        )

        fun send(answer: String = message, upload: PreparedAiScheduleImage? = attachment, replacingId: Long? = editingId,
                 originalKey: String? = null) {
            val hasUpload = upload != null || originalKey != null
            val prompt = answer.trim().ifEmpty { if (hasUpload) defaultPrompt else return }
            if (request != null || saving || preparing || channelsLoading) return
            val prefix = if (replacingId == null) history else history.takeWhile { it.id != replacingId }
            focus.clearFocus()
            val previousKey = prefix.lastOrNull()?.sourceKey
            val intent = aiChatIntent(prompt, prefix, hasUpload)
            val offlineSetting = if (!configured && !hasUpload && prefix.lastOrNull()?.question == null &&
                settings != null && "show_settings" in intent.tools) localAiSetting(prompt) else null
            if (!configured && offlineSetting == null) {
                onOpenSettings()
                return
            }
            error = null
            notice = null
            failedRequest = null
            stream = AiChatStreamUpdate()
            followLatestReply = true
            val started = SystemClock.elapsedRealtime()
            var submission = PendingAiMessage(prompt, upload, replacingId, started, effectiveAiModel(activeConfig))
            interruptedReceipt = null
            pending = submission
            val responseConfig = activeConfig
            val job = scope.launch(start = CoroutineStart.LAZY) {
                val entries = linkedSetOf<AiSetting>()
                var requestedPage: AiSetting? = null
                try {
                    val attached = originalKey?.let { image(it) } ?: upload
                    if (originalKey != null) {
                        submission = submission.copy(attachment = attached)
                        pending = submission
                    }
                    val image = if (!hasUpload && !intent.canDraft) null else {
                        val source = attached ?: previousKey?.let { image(it, preview = false) }
                        val compare = when {
                            source == null || !intent.canDraft -> null
                            attached != null -> previousKey
                            else -> prefix.lastOrNull { it.sourceKey != previousKey }?.sourceKey
                        }
                        if (source != null && compare != null) source.copy(previousDataUrl = image(compare, preview = false).dataUrl)
                        else source
                    }
                    val response = when {
                        recognize != null -> recognize(image, responseConfig, prefix, prompt, termContext, attached != null)
                        offlineSetting != null -> {
                            entries += offlineSetting
                            requestedPage = offlineSetting
                            AiScheduleTurn(prompt, "", emptyList(), updatesDraft = false, localSchedule = true)
                        }
                        else -> client.recognizeStreaming(
                            image, responseConfig, prefix, prompt, termContext, attached != null,
                            mcpToolExecutor = tools?.withSettings(settings, resources) { topic, show ->
                                entries += topic
                                if (show && requestedPage == null) requestedPage = topic
                            },
                            clarificationText = context::aiImportErrorText,
                            today = today,
                            replyLanguage = resources.configuration.locales[0].toLanguageTag(),
                        ) { stream = it }
                    }
                    ensureActive()
                    val duration = SystemClock.elapsedRealtime() - started
                    val localPage = requestedPage?.takeIf { response.localSchedule && settings != null }
                    val turn = response.copy(
                        reply = if (localPage == null) response.reply else checkNotNull(settings).describe(localPage, resources)
                            .ifBlank { resources.getString(R.string.ai_setting_manual) },
                        id = nextId++, settings = entries.toList(), sourceKey = image?.key,
                        targetTermId = response.targetTermId ?: if (response.courses.isNotEmpty()) {
                            if (attached == null) prefix.lastOrNull(AiScheduleTurn::updatesDraft)?.targetTermId
                                ?: timetables?.state?.activeTermId else timetables?.state?.activeTermId
                        } else null,
                        arrivedWithImage = attached != null,
                        documentLabel = attached?.documentLabel,
                        modelLabel = if (response.localSchedule) null else effectiveAiModel(responseConfig),
                        elapsedMs = duration,
                        comparisonOnly = intent.comparisonOnly,
                    )
                    history = prefix + turn
                    if (chats.active !== this@Conversation) markUnread()
                    chosenOptions = emptySet()
                    if (turn.updatesDraft || replacingId != null) {
                        selection = history.currentAiDraft().mapTo(hashSetOf(), CourseItem::id)
                        draftNewTerm = false
                    }
                    if (turn.courses.isNotEmpty() && timetables != null && turn.question == null) {
                        preview = AiChatPreviewRequest(turn.courses, termId = draftTarget, comparisonOnly = turn.comparisonOnly)
                    } else settingsPrompt = requestedPage
                    attachmentKey = null
                    message = ""
                    editingId = null
                    draftBeforeEdit = null
                    AppDiagnosticsLogger.info("ai.recognition.completed", mapOf(
                        "durationMs" to duration, "courses" to turn.courses.size,
                    ))
                } catch (cancelled: CancellationException) {
                    interruptedReceipt = AiReplyReceipt(AiReplyStatus.Stopped, SystemClock.elapsedRealtime() - started)
                    throw cancelled
                } catch (failure: Exception) {
                    val duration = SystemClock.elapsedRealtime() - started
                    settingsPrompt = requestedPage
                    interruptedReceipt = AiReplyReceipt(AiReplyStatus.Failed, duration)
                    failedRequest = FailedAiMessage(submission, failure as? AiUpstreamException)
                    error = context.aiImportErrorText(failure) ?: resources.getString(R.string.ai_chat_failed)
                    AppDiagnosticsLogger.warn("ai.recognition.failed", mapOf(
                        "durationMs" to duration, "type" to failure.javaClass.simpleName,
                        "status" to (failure as? AiUpstreamException)?.status,
                    ))
                } finally {
                    pending = null
                    request = null
                    stream = AiChatStreamUpdate()
                }
            }
            request = job
            job.start()
        }

        AiChatDialogSystemBars()
        Surface(
            Modifier.fillMaxSize().graphicsLayer {
                val p = screenEntrance.value
                alpha = p
                translationY = with(density) { 28.dp.toPx() } * (1f - p)
            }.testTag("ai-chat-screen"),
            color = background,
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().wrapContentWidth()
                .widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppCircleIconButton(onClick = { haptics.click(); dismissAnimated() }, enabled = !saving) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back))
                    }
                    val heading = record.name.ifBlank { if (chats.all.size > 1 && history.isNotEmpty()) title else "" }
                    Text(heading.ifBlank { stringResource(R.string.ie_ai_panel_title) }, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    AppCircleIconButton(onClick = {
                        haptics.click()
                        focus.clearFocus()
                        chats.showingHistory = true
                    }, enabled = !saving && !sharing, modifier = Modifier.testTag("ai-chat-history")) {
                        BadgedBox(badge = {
                            if (chats.all.any { it !== this@Conversation && (it.approval != null || it.record.unread) }) Badge()
                        }) { Icon(Icons.Rounded.History, stringResource(R.string.ai_history_title)) }
                    }
                    AppCircleIconButton(onClick = {
                        haptics.click()
                        focus.clearFocus()
                        chats.create()
                    }, enabled = !empty && !saving && !sharing, modifier = Modifier.testTag("ai-chat-new")) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.ai_chat_new))
                    }
                    AppCircleIconButton(
                        onClick = {
                            if (!sharing && history.isNotEmpty() && request == null) {
                                haptics.click()
                                val turns = history
                                val receipt = interruptedReceipt
                                focus.clearFocus()
                                sharing = true
                                scope.launch(Dispatchers.Main.immediate) {
                                    try {
                                        val intent = exportAiChatImages(
                                            shareHost, chatComposition, density, colors, turns, receipt, this@Conversation,
                                        )
                                        launchScheduleShare(context, intent, shareLabel)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (failure: Exception) {
                                        AppDiagnosticsLogger.warn("ai.share.failed", mapOf("type" to failure.javaClass.simpleName))
                                        Toast.makeText(context, resources.getString(R.string.ai_chat_share_failed),
                                            Toast.LENGTH_SHORT).show()
                                    } finally {
                                        sharing = false
                                    }
                                }
                            }
                        },
                        enabled = history.isNotEmpty() && request == null && !sharing,
                        modifier = Modifier.testTag("ai-chat-share-image"),
                    ) {
                        AnimatedContent(
                            targetState = sharing,
                            transitionSpec = {
                                if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                                else (fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.7f)) togetherWith
                                    (fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.7f))
                            },
                            label = "shareImageState",
                        ) { busy ->
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(20.dp).semantics { contentDescription = shareLabel },
                                    strokeWidth = 2.dp)
                            } else Icon(Icons.Rounded.Share, shareLabel)
                        }
                    }
                }
                HorizontalDivider(color = topDivider)
                if (chats.failed) AiHistoryRetry(chats)
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val showWelcome = history.isEmpty() && pending == null && interruptedReceipt == null
                if (showWelcome) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 24.dp)
                            .testTag("ai-chat-welcome"),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Surface(shape = CircleShape, color = colors.secondaryContainer,
                            contentColor = colors.onSecondaryContainer) {
                            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(28.dp))
                            }
                        }
                        Text(stringResource(R.string.ai_chat_assistant), style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center)
                        Text(stringResource(R.string.ai_chat_welcome), style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            quickPrompts.forEachIndexed { index, prompt ->
                                val source = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        haptics.click()
                                        message = prompt
                                        messageFocus.requestFocus()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).pressFeedback(source).testTag("ai-chat-quick-$index"),
                                    shape = CircleShape,
                                    color = colors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, colors.outlineVariant),
                                    interactionSource = source,
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) { Text(prompt, style = MaterialTheme.typography.labelLarge) }
                                }
                            }
                        }
                        if (!configured) AppOutlinedButton(onClick = { haptics.click(); onOpenSettings() }) {
                            Text(stringResource(R.string.ie_go_configure))
                        }
                    }
                } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("ai-chat-transcript"),
                    state = listState,
                    contentPadding = PaddingValues(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    visibleHistory.forEach { turn ->
                        item(key = "user-${turn.id}") {
                            Box(Modifier.testTag("ai-chat-user-${turn.id}")) {
                                val original = displayedImage(turn.sourceKey.takeIf { turn.arrivedWithImage })
                                UserMessage(
                                    text = turn.prompt,
                                    bitmap = original?.preview,
                                    documentLabel = turn.documentLabel,
                                    onPreview = { previewImage = it },
                                ) {
                                    AiMessageActions(turn.prompt, canEdit && !loadingImage, "ai-user-actions-${turn.id}",
                                        onEdit = { beginEdit(turn) })
                                }
                            }
                        }
                        item(key = "assistant-${turn.id}") {
                            Box(Modifier.testTag("ai-chat-assistant-${turn.id}")) {
                            val responseText = remember(turn) { turn.reply.ifBlank { turn.question?.text.orEmpty() }.withoutAiDividers() }
                            AssistantMessage(turn.modelLabel, footer = {
                                AiMessageActions(
                                    responseText, canEdit && !loadingImage, "ai-assistant-actions-${turn.id}",
                                        receipt = AiReplyReceipt(AiReplyStatus.Completed, turn.elapsedMs, turn.usage, turn.localSchedule),
                                    onRegenerate = if (turn == history.lastOrNull()) {
                                        { send(turn.prompt, null, turn.id, turn.sourceKey.takeIf { turn.arrivedWithImage }) }
                                    } else null,
                                )
                            }) {
                                if (turn.mcpCalls.isNotEmpty()) AiChatMcpBadge(turn.mcpCalls, active = false)
                                if (turn.reasoning.isNotBlank()) AiChatReasoning(turn.reasoning)
                                if (turn.reply.isNotBlank()) SelectionContainer {
                                    AiChatMarkdown(responseText, wrapWideContent = turn.localSchedule || turn.previewWeek != null, assistantReply = true)
                                }
                                if (settings != null) turn.settings.forEach { topic ->
                                    AppOutlinedButton(
                                        onClick = { haptics.click(); settingsPrompt = topic },
                                        enabled = request == null && !saving,
                                        modifier = Modifier.testTag("ai-setting-${topic.name}").heightIn(min = 48.dp),
                                    ) { Text(topic.title()) }
                                }
                                if (turn.showTimetables && timetables != null) {
                                    AiTermList(timetables.state, today, enabled = request == null && !saving) { target ->
                                        haptics.click()
                                        preview = target
                                    }
                                }
                                turn.previewWeek?.let { week ->
                                    AppOutlinedButton(
                                        onClick = { haptics.click(); preview = AiChatPreviewRequest(emptyList(), existingWeek = week, termId = turn.targetTermId) },
                                        enabled = request == null && !saving,
                                        modifier = Modifier.testTag("ai-chat-open-week"),
                                    ) { Text(stringResource(R.string.week_picker_title)) }
                                }
                                val question = turn.question
                                if (question != null) {
                                    if (turn == questionTurn) {
                                        AiQuestionCard(
                                            question = question,
                                            selected = chosenOptions,
                                            enabled = canEdit && !loadingImage,
                                            onSelect = { option ->
                                                chosenOptions = when {
                                                    !question.multiple -> setOf(option)
                                                    option in chosenOptions -> chosenOptions - option
                                                    else -> chosenOptions + option
                                                }
                                            },
                                            onCustom = { messageFocus.requestFocus() },
                                            onConfirm = {
                                                send(resources.getString(R.string.ai_chat_choice_message, question.text,
                                                    question.options.filter { it in chosenOptions }.joinToString("\n")))
                                            },
                                        )
                                    } else Text(question.text.withoutAiDividers())
                                }
                                if (turn.courses.isNotEmpty()) {
                                    val count = turn.courses.size
                                    val summary = pluralStringResource(R.plurals.ai_chat_review, count, count)
                                    if (turn == currentDraft && questionTurn == null && timetables != null) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium,
                                            color = colors.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, colors.outlineVariant),
                                        ) {
                                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                turn.courses.take(3).forEach { course ->
                                                    Text(course.title, style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            AppOutlinedButton(onClick = { haptics.click(); reviewing = true },
                                                enabled = request == null && !saving,
                                                modifier = Modifier.heightIn(min = 48.dp).testTag("ai-chat-review")) { Text(summary) }
                                            AppOutlinedButton(onClick = { haptics.click(); previewDraft() },
                                                enabled = request == null && !saving,
                                                modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ai_chat_preview)) }
                                        }
                                    } else Text(summary, style = MaterialTheme.typography.labelMedium)
                                } else if (turn.reply.isBlank() && question == null) {
                                    Text(stringResource(R.string.ai_chat_empty_draft))
                                }
                            }
                            }
                        }
                    }
                    pending?.let { turn ->
                        item(key = "user-$nextId") {
                            Box(Modifier.testTag("ai-chat-user-$nextId")) {
                                UserMessage(
                                    text = turn.prompt,
                                    bitmap = turn.attachment?.preview,
                                    documentLabel = turn.attachment?.documentLabel,
                                    onPreview = { previewImage = it },
                                )
                            }
                        }
                        item(key = "assistant-$nextId") {
                            Box(Modifier.testTag("ai-chat-assistant-$nextId")) {
                                AssistantMessage(turn.model, footer = { AiPendingReplyReceipt(turn.startedAt) }) {
                                    if (stream.mcpCalls.isNotEmpty()) {
                                        AiChatMcpBadge(stream.mcpCalls, active = stream.toolRunning)
                                    }
                                    if (stream.reasoning.isNotBlank()) AiChatReasoning(stream.reasoning, thinking = stream.reply.isBlank())
                                    if (stream.reply.isNotBlank()) AiChatMarkdown(stream.reply, assistantReply = true)
                                    else if (stream.reasoning.isBlank() && !stream.toolRunning) {
                                        AiTypingDots(motionEnabled, afterTool = stream.mcpCalls.isNotEmpty())
                                    }
                                }
                            }
                        }
                    }
                    interruptedReceipt?.let { receipt ->
                        item(key = "interrupted-reply") {
                            AiReplySummary(receipt, Modifier.padding(start = 8.dp))
                        }
                    }
                    item(key = "transcript-end") { Spacer(Modifier.height(1.dp)) }
                }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = !followLatestReply && listState.canScrollForward,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    enter = if (motionEnabled) fadeIn(tween(180)) + slideInVertically(tween(220, easing = AppMotion.EmphasizedDecelerate)) { it / 2 } else EnterTransition.None,
                    exit = if (motionEnabled) fadeOut(tween(140)) + slideOutVertically(tween(180, easing = AppMotion.EmphasizedAccelerate)) { it / 2 } else ExitTransition.None,
                ) {
                    val backToBottomSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = {
                            haptics.click()
                            followLatestReply = true
                            scope.launch {
                                val target = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                if (motionEnabled) listState.animateScrollToItem(target) else listState.scrollToItem(target)
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).pressFeedback(backToBottomSource, 0.95f),
                        shape = CircleShape,
                        interactionSource = backToBottomSource,
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.ai_chat_back_to_bottom))
                    }
                }
                }
                AnimatedVisibility(
                    visible = notice != null,
                    enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                    exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
                ) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notice?.let {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colors.secondaryContainer,
                                contentColor = colors.onSecondaryContainer,
                                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.28f)),
                            ) { Text(it, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall) }
                        }
                        recentlyAdded?.let { saved ->
                            AppOutlinedButton(
                                onClick = { haptics.click(); preview = saved },
                                enabled = request == null && !saving,
                                modifier = Modifier.testTag("ai-chat-preview-added"),
                            ) { Text(stringResource(R.string.ai_chat_preview_view_added)) }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = error != null,
                    enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                    exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
                ) {
                    error?.let { summary ->
                        val failed = failedRequest
                        if (failed == null) {
                            AiChatErrorNotice(summary, null, modifier = Modifier.padding(top = 8.dp))
                        } else {
                            AiChatErrorNotice(
                                summary, failed.upstream, retryEnabled = canEdit && !loadingImage,
                                onRetry = { failed.submitted.let { send(it.prompt, it.attachment, it.replacingId) } },
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = editingId != null && pending == null,
                    enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                    exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ai_chat_editing), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        AppCircleIconButton(enabled = request == null, onClick = {
                            haptics.click()
                            draftBeforeEdit?.let { (draft, image) -> message = draft; attachmentKey = image }
                            editingId = null
                            draftBeforeEdit = null
                            failedRequest = null
                            error = null
                            focus.clearFocus()
                        }) { Icon(Icons.Rounded.Close, stringResource(android.R.string.cancel)) }
                    }
                }
                if (notice != null || error != null) Spacer(Modifier.height(8.dp))
                AiChatComposer(
                    message = if (request == null) message else "",
                    onMessageChange = { message = it.take(AI_SCHEDULE_PROMPT_LIMIT); failedRequest = null },
                    focusRequester = messageFocus,
                    editable = canEdit,
                    sendEnabled = canEdit && !preparing && !channelsLoading && (message.isNotBlank() || attachment != null),
                    onSend = { send() },
                    onStop = request?.let { running -> { running.cancel() } },
                    model = {
                        AiChatChannelControls(
                            settingsConfig = config, activeConfig = activeConfig, preferences = channelPreferences,
                            client = client, enabled = request == null && !saving && !channelsLoading,
                            onChange = ::changeChannels, onConfigureDefault = onOpenSettings,
                        )
                    },
                    attachmentVisible = request == null && (preparing || attachment != null),
                    attachment = {
                        if (preparing) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                        } else if (request == null) {
                            val currentAttachment = attachment
                            if (currentAttachment != null && (currentAttachment.preview != null || currentAttachment.documentName != null)) {
                                Row(
                                    Modifier.padding(start = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    currentAttachment.preview?.let { bitmap ->
                                        ChatThumbnail(bitmap, Modifier.size(60.dp).testTag("ai-chat-attachment-preview")) { previewImage = bitmap }
                                    }
                                    currentAttachment.documentLabel?.let { label ->
                                        DocumentAttachmentChip(label, Modifier.weight(1f, fill = false).testTag("ai-chat-document-preview"))
                                    }
                                    AppCircleIconButton(onClick = { haptics.click(); attachmentKey = null; error = null }) {
                                        Icon(Icons.Rounded.Close, stringResource(R.string.ai_chat_remove_attachment))
                                    }
                                }
                            }
                        }
                    },
                    attachmentAction = {
                        Box {
                            FilledTonalIconButton(
                                onClick = { haptics.click(); focus.clearFocus(); attachmentMenu = true },
                                enabled = configured && canEdit && !loadingImage,
                                modifier = Modifier.minimumInteractiveComponentSize().size(36.dp).testTag("ai-chat-attach"),
                            ) { Icon(Icons.Rounded.Add, stringResource(R.string.ai_chat_attach), modifier = Modifier.size(19.dp)) }
                            DropdownMenu(expanded = attachmentMenu, onDismissRequest = { attachmentMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.ai_chat_gallery)) }, onClick = {
                                    attachmentMenu = false
                                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.ie_ai_take_photo)) }, onClick = {
                                    attachmentMenu = false
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                        launchCamera()
                                    } else cameraPermission.launch(Manifest.permission.CAMERA)
                                })
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ai_chat_document)) },
                                    modifier = Modifier.testTag("ai-chat-attach-document"),
                                    onClick = {
                                        attachmentMenu = false
                                        documentPicker.launch(
                                            arrayOf(
                                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                "application/msword",
                                                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "application/pdf",
                                                "text/*",
                                                "application/json",
                                                "text/calendar",
                                                "*/*",
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (chats.showingHistory) return
    if (reviewing && preview == null && courses.isNotEmpty()) {
        CourseReviewDialog(
            courses = courses,
            selectedIds = selection,
            saving = saving,
            onToggle = { id, checked -> selection = if (checked) selection + id else selection - id },
            onDismiss = { if (!saving) reviewing = false },
            onPreview = ::previewDraft,
        )
    }

    preview?.let { current ->
        if (timetables != null) AiTargetPreview(
            current, previewContext, timetables, saving,
            onChange = { updated ->
                if (updated.termId != draftTarget && currentDraft != null && current.existingWeek == null && !current.alreadyAppended) {
                    history = history.map { if (it.id == currentDraft.id) it.copy(targetTermId = updated.termId) else it }
                }
                if (current.existingWeek == null && !current.alreadyAppended) draftNewTerm = updated.newTerm
                preview = updated
            },
            onConfirm = { target, items, create, hasDuplicates ->
                if (!saving && reviewed == null && !current.comparisonOnly) {
                    reviewed = ReviewedImport(target, items, defaultTerm.takeIf { create }, hasDuplicates)
                }
            },
            onReview = { preview = null; reviewing = true },
            onClose = { if (!saving) preview = null },
        ) else if (current.existingWeek != null) {
            AiSchedulePreview(emptyList(), false, previewContext, existingWeek = current.existingWeek) { preview = null }
        }
    }

    settingsPrompt?.let { topic ->
        if (settings != null) AiSettingsPrompt(topic, settings) { settingsPrompt = null }
    }
    if (timetables != null) reviewed?.let { plan ->
        val stacked = stackAiDialogActions()
        AppAlertDialog(
            onDismissRequest = { if (!saving) reviewed = null },
            stackActions = stacked,
            title = { Text(stringResource(R.string.ie_import_confirm_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (plan.newName != null) {
                        AppOutlinedTextField(value = plan.newName, onValueChange = { reviewed = plan.copy(newName = it.take(80)) },
                            modifier = Modifier.testTag("ai-import-name"),
                            label = { Text(stringResource(R.string.import_diff_new_term_label)) }, enabled = !saving, singleLine = true)
                        Text(stringResource(R.string.ai_import_new_active, plan.target.term.aiDisplayName(timetables.state)))
                    } else Text(plan.target.term.aiDisplayName(timetables.state), style = MaterialTheme.typography.titleMedium)
                    Text(pluralStringResource(R.plurals.ai_chat_preview_selected, plan.items.size, plan.items.size))
                    if (plan.hasDuplicates) Text(
                        stringResource(R.string.ai_import_confirm_duplicates),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("ai-import-confirm-duplicates"),
                    )
                    val existing = plan.target.snapshot.courses.takeIf { plan.newName == null }.orEmpty()
                    LazyColumn(Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(plan.items, key = CourseItem::id) { course ->
                            val overlaps = remember(course, existing, plan.items) {
                                (existing.asSequence() + plan.items.asSequence()).filter { other ->
                                    val first = course.typedClock()
                                    val second = other.typedClock()
                                    !other.hidden && courseConflictOrNull(course, other) != null &&
                                        (first == null || second == null || first.first < second.second && second.first < first.second)
                                }.map { it.title }.distinct().take(3).toList()
                            }
                            Column {
                                AiCourseSummary(course)
                                if (overlaps.isNotEmpty()) Text(
                                    stringResource(R.string.ai_import_overlap, overlaps.joinToString(stringResource(R.string.settings_list_separator))),
                                    Modifier.testTag("ai-import-overlap"), color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                AppDialogPrimaryButton(enabled = plan.newName?.isBlank() != true && !saving,
                    modifier = Modifier.aiDialogAction(stacked).testTag("ai-import-save"), onClick = {
                    if (!saving && reviewed == plan) {
                        saving = true
                        error = null
                        notice = null
                        scope.launch {
                            try {
                                if (plan.newName != null) {
                                    timetables.create(plan.newName.trim(), plan.target, plan.items)
                                    onDismiss()
                                } else {
                                    val count = timetables.append(plan.target, plan.items)
                                    recentlyAdded = if (count == plan.items.size) AiChatPreviewRequest(
                                        plan.items, alreadyAppended = true, termId = plan.target.term.id) else null
                                    notice = if (count > 0) resources.getQuantityString(R.plurals.ai_chat_added, count, count)
                                    else resources.getString(R.string.ai_chat_already_added)
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                error = resources.getString(R.string.ai_import_retry_preview)
                            } finally {
                                saving = false
                                reviewed = null
                                preview = null
                            }
                        }
                    }
                }) { Text(stringResource(if (saving) R.string.ai_chat_saving else R.string.term_save)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(enabled = !saving, modifier = Modifier.aiDialogAction(stacked), onClick = { reviewed = null }) {
                    Text(stringResource(R.string.ie_cancel))
                }
            },
        )
    }

    previewImage?.let { bitmap ->
        AiChatZoomableImageDialog(
            bitmap = bitmap,
            onDismiss = { previewImage = null },
        )
    }
}

@Composable
private fun AiChatSession.displayedImage(source: String?): PreparedAiScheduleImage? {
    if (source == null) return null
    val resources = LocalResources.current
    return key(source) {
        produceState<PreparedAiScheduleImage?>(null) {
            try {
                value = image(source)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (attachmentKey == source) attachmentKey = null
                error = resources.getString(R.string.ai_history_attachment_failed)
            }
        }.value
    }
}

@Composable
internal fun AiChatDialogSystemBars() {
    val view = LocalView.current
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

@Composable
private fun AiQuestionCard(
    question: AiScheduleQuestion,
    selected: Set<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    onCustom: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("ai-chat-question"),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(question.text.withoutAiDividers(), style = MaterialTheme.typography.titleSmall)
            if (question.options.isNotEmpty()) {
                Text(
                    stringResource(if (question.multiple) R.string.ai_chat_choice_multiple else R.string.ai_chat_choice_single),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Column(
                modifier = if (question.multiple) Modifier else Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                question.options.forEachIndexed { index, option ->
                    val checked = option in selected
                    val interaction = remember { MutableInteractionSource() }
                    val container by animateColorAsState(
                        if (checked) colors.secondaryContainer else colors.surface,
                        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS,
                            easing = AppMotion.EmphasizedDecelerate) else snap(),
                        label = "questionOptionColor",
                    )
                    val border by animateColorAsState(
                        if (checked) colors.primary.copy(alpha = 0.52f) else colors.outlineVariant,
                        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS,
                            easing = AppMotion.EmphasizedDecelerate) else snap(),
                        label = "questionOptionBorder",
                    )
                    val choose = { haptics.click(); onSelect(option) }
                    val action = if (question.multiple) {
                        Modifier.toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Checkbox,
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                        ) { choose() }
                    } else {
                        Modifier.selectable(
                            selected = checked,
                            enabled = enabled,
                            role = Role.RadioButton,
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                        ) { choose() }
                    }
                    Surface(
                        modifier = Modifier.pressFeedback(interaction),
                        shape = MaterialTheme.shapes.medium,
                        color = container,
                        border = BorderStroke(1.dp, border),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).then(action)
                                .testTag("ai-chat-option-$index").padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (question.multiple) Checkbox(checked, null, enabled = enabled)
                            else RadioButton(checked, null, enabled = enabled)
                            Text(option.withoutAiDividers(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (question.options.isEmpty()) {
                AppDialogPrimaryButton(
                    onClick = { haptics.click(); onCustom() },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.ai_chat_choice_custom)) }
            } else {
                AppOutlinedButton(onClick = { haptics.click(); onCustom() }, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.ai_chat_choice_custom))
                }
                AppDialogPrimaryButton(
                    onClick = { haptics.confirm(); onConfirm() },
                    enabled = enabled && selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().testTag("ai-chat-choice-confirm"),
                ) { Text(stringResource(R.string.ai_chat_choice_confirm)) }
            }
        }
    }
}

@Composable
internal fun UserMessage(
    text: String,
    bitmap: Bitmap?,
    documentLabel: String? = null,
    onPreview: ((Bitmap) -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.widthIn(max = minOf(maxWidth * 0.85f, 560.dp)), horizontalAlignment = Alignment.End) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 6.dp, bottomEnd = 20.dp, bottomStart = 20.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.24f)),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    bitmap?.let {
                        ChatThumbnail(it, Modifier.size(width = 132.dp, height = 104.dp),
                            onPreview?.let { preview -> { preview(it) } })
                    }
                    documentLabel?.let { label ->
                        val format = label.substringBefore(" · ")
                        val legacy = format in AiDocumentKind.entries.map { it.badge }
                        DocumentAttachmentChip(if (legacy) label.replaceFirst(" · ", "  ") else label)
                    }
                    ProvideTextStyle(MaterialTheme.typography.bodyLarge) {
                        if (onPreview != null) SelectionContainer { AiChatMarkdown(text) }
                        else AiChatMarkdown(text, wrapWideContent = true)
                    }
                }
            }
            actions?.invoke()
        }
    }
}

@Composable
private fun AiChatMcpBadge(tools: List<String>, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val resources = LocalResources.current
    val names = tools.map { aiToolLabels[it]?.let(resources::getString) ?: it }
        .distinct().joinToString(stringResource(R.string.settings_list_separator))
    val label = stringResource(if (active) R.string.ai_chat_mcp_calling else R.string.ai_chat_mcp_used, names)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.secondaryContainer.copy(alpha = 0.72f),
        contentColor = colors.onSecondaryContainer,
        modifier = Modifier.testTag("ai-chat-mcp-badge"),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (active) {
                CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.8.dp, color = colors.onSecondaryContainer)
            } else {
                Icon(Icons.Rounded.Build, null, Modifier.size(14.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DocumentAttachmentChip(label: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Description, null, Modifier.size(18.dp), tint = colors.primary)
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AiChatZoomableImageDialog(
    bitmap: Bitmap,
    onDismiss: () -> Unit,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val haptics = rememberAppHaptics()

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = containerSize.width * (targetScale - 1f) / 2f
        val maxY = containerSize.height * (targetScale - 1f) / 2f
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .testTag("ai-chat-image-viewer"),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(bitmap) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale <= 1.01f) Offset.Zero else clampOffset(offset + pan, newScale)
                        }
                    }
                    .pointerInput(bitmap) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                    offset = Offset.Zero
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = stringResource(R.string.ai_chat_image),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.56f),
                        contentColor = Color.White,
                    ) {
                        Text(
                            "${(scale * 100).toInt()}%",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("ai-chat-image-zoom-percent"),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (scale > 1.05f) {
                        FilledTonalIconButton(
                            onClick = { haptics.click(); scale = 1f; offset = Offset.Zero },
                            modifier = Modifier.minimumInteractiveComponentSize().size(38.dp).testTag("ai-chat-image-reset"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.56f),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, stringResource(R.string.ai_chat_image_reset_zoom), Modifier.size(19.dp))
                        }
                    }
                }
                FilledTonalIconButton(
                    onClick = { haptics.click(); onDismiss() },
                    modifier = Modifier.minimumInteractiveComponentSize().size(38.dp).testTag("ai-chat-image-close"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.56f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.settings_close), Modifier.size(19.dp))
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                contentColor = Color.White.copy(alpha = 0.9f),
            ) {
                Text(
                    stringResource(R.string.ai_chat_image_zoom_hint),
                    Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
internal fun AssistantMessage(
    model: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 20.dp),
            color = colors.surfaceContainerLow,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (model != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = CircleShape, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) {
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(14.dp))
                            }
                        }
                        Text(model, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                ProvideTextStyle(MaterialTheme.typography.bodyLarge) { content() }
            }
        }
        if (footer != null) Box(Modifier.padding(start = 4.dp)) { footer() }
    }
}

@Composable
private fun ChatThumbnail(bitmap: Bitmap, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberAppHaptics()
    Image(
        remember(bitmap) { bitmap.asImageBitmap() },
        stringResource(R.string.ai_chat_image),
        modifier.clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.pressFeedback(interaction).clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
            ) { haptics.click(); onClick() } else Modifier),
        contentScale = ContentScale.Fit,
    )
}

@Composable
private fun AiTypingDots(motionEnabled: Boolean, afterTool: Boolean) {
    val transition = if (motionEnabled) rememberInfiniteTransition(label = "typingDots") else null
    Row(
        Modifier.testTag("ai-chat-waiting").heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (afterTool) {
            Text(stringResource(R.string.ai_chat_model_waiting), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        repeat(3) { index ->
            val dotAlpha = if (transition != null) {
                val value by transition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(520, delayMillis = index * 110, easing = AppMotion.EmphasizedDecelerate),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "typingDot$index",
                )
                value
            } else 0.72f
            Box(Modifier.size(8.dp).alpha(dotAlpha).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
internal fun AiCourseSummary(course: CourseItem, compactWeeks: Boolean = false) {
    val day = stringResource(weekdayNameRes(course.time.dayOfWeek))
    val weeks = if (compactWeeks) {
        aiComparisonWeekNumbers(course.weeks.distinct().sorted(), stringResource(R.string.settings_list_separator))
    } else course.weeks.distinct().joinToString(", ")
    val weekSummary = weeks.ifEmpty { stringResource(R.string.ai_chat_all_weeks) }
    val clock = course.typedClock()
    val slot = if (clock == null) {
        stringResource(R.string.ai_chat_course_slot, day, schedulePeriodText(course.time.startNode, course.time.endNode), weekSummary)
    } else {
        stringResource(R.string.ai_chat_course_clock, day, clock.first.toString(), clock.second.toString(), weekSummary)
    }
    Text(course.title, style = MaterialTheme.typography.titleSmall)
    Text(slot, style = MaterialTheme.typography.bodySmall)
    listOf(course.location, course.teacher).filter(String::isNotBlank).joinToString("  ").takeIf(String::isNotEmpty)?.let {
        Text(it, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CourseReviewDialog(
    courses: List<CourseItem>,
    selectedIds: Set<String>,
    saving: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.ai_chat_review, courses.size, courses.size)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(courses, key = CourseItem::id) { course ->
                    val checked = course.id in selectedIds
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(checked, enabled = !saving, role = Role.Checkbox) { onToggle(course.id, it) }
                            .padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, onCheckedChange = null, enabled = !saving)
                            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                AiCourseSummary(course)
                            }
                        }
                    }
                }
            }
        },
        stackActions = true,
        confirmButton = {
            AppDialogPrimaryButton(onClick = onPreview, enabled = !saving && selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("ai-chat-preview")) { Text(stringResource(R.string.ai_chat_preview)) }
        },
        dismissButton = { AppDialogSecondaryButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.settings_close)) } },
    )
}
