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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Tune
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
import com.x500x.cursimple.app.AppDrawerMenuButton
import com.x500x.cursimple.app.derivedWeekCount
import com.x500x.cursimple.app.util.AppDiagnosticsLogger
import com.x500x.cursimple.app.util.launchScheduleShare
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.courseConflictOrNull
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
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
import java.util.UUID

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
    standalone: Boolean = false,
    onOpenDrawer: (() -> Unit)? = null,
    drawerBadge: Boolean = false,
    isBarTab: Boolean = false,
    connectionSettings: (@Composable (AiImportConfig, () -> Unit) -> Unit)? = null,
    previewContext: AiSchedulePreviewContext = AiSchedulePreviewContext(),
    mcpToolExecutor: AiMcpToolExecutor? = null,
    today: LocalDate = LocalDate.now(),
    chats: AiChatSessions = remember { AiChatSessions() },
    recognize: (suspend (PreparedAiScheduleImage?, AiImportConfig, List<AiScheduleTurn>, String, String, Boolean) -> AiScheduleTurn)? = null,
) {
    val scope = rememberCoroutineScope()
    val navigationButton: @Composable (Boolean, () -> Unit) -> Unit = { enabled, dismiss ->
        val haptics = rememberAppHaptics()
        val focus = LocalFocusManager.current
        if (onOpenDrawer != null) {
            AppDrawerMenuButton(badge = drawerBadge, enabled = enabled) {
                haptics.click()
                focus.clearFocus()
                onOpenDrawer()
            }
        } else if (!isBarTab) {
            AppCircleIconButton(
                onClick = { haptics.click(); dismiss() },
                enabled = enabled,
                contentColor = MaterialTheme.colorScheme.onSurface,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                borderColor = Color.Transparent,
                modifier = if (standalone) Modifier.testTag("bar-back") else Modifier,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back))
            }
        }
    }
    if (chats.loading) {
        if (visible) AiChatHistoryLoading(chats, onDismiss, standalone) { navigationButton(true, onDismiss) }
        return
    }
    // Channel selection belongs to the assistant. Switching conversations must not reload it.
    val app = LocalContext.current.applicationContext
    val channels = remember(app) { AiChatChannels(AiChatChannelStore(app)) }
    LaunchedEffect(channels) { channels.load() }
    val session = chats.active
    val tools = rememberAiChatTools(mcpToolExecutor, previewContext, timetables, session, visible && !chats.showingHistory)
    key(session.id) {
        session.Conversation(chats, channels, scope, config, client, termContext, timetables, onOpenSettings, onDismiss,
            settings, visible, standalone, navigationButton, connectionSettings, previewContext, tools, today, recognize)
    }
    if (visible && chats.showingHistory) AiChatHistory(chats)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiChatSession.Conversation(
    chats: AiChatSessions,
    channels: AiChatChannels,
    scope: CoroutineScope,
    config: AiImportConfig,
    client: AiScheduleImportClient,
    termContext: String,
    timetables: AiTimetables?,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    settings: AiSettings?,
    visible: Boolean,
    standalone: Boolean,
    navigationButton: @Composable (Boolean, () -> Unit) -> Unit,
    connectionSettings: (@Composable (AiImportConfig, () -> Unit) -> Unit)?,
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
    val uploads = attachmentKeys
    val preparing = loadingImage
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var attachmentMenu by remember { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<PreparedAiScheduleImage?>(null) }
    fun openAttachment(key: String) {
        scope.launch {
            try {
                val loaded = image(key)
                if (loaded.preview != null || loaded.imageUrls.isNotEmpty()) {
                    previewAttachment = loaded
                } else {
                    error = resources.getString(R.string.ai_history_attachment_failed)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = resources.getString(R.string.ai_history_attachment_failed)
            }
        }
    }
    var importHistoryOpen by rememberSaveable { mutableStateOf(false) }
    var historyDraftId by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastSavedReceipt by remember { mutableStateOf<AiImportReceipt?>(null) }
    val visibleHistory = remember(history, pending?.replacingId) {
        pending?.replacingId?.let { id -> history.takeWhile { it.id != id } } ?: history
    }
    val replyTurn = history.lastOrNull { it.id == replyTo }
    val editedBatch = history.lastOrNull { it.id == editingId }?.batch
    val questionTurn = (replyTurn ?: history.lastOrNull())?.takeIf { it.question != null }
    val batchLatest = remember(history) {
        history.filter { it.batch != null && it.sourceKey != null }.associateBy { it.batch }
    }
    val batchDrafts = remember(history) {
        history.filter { it.batch != null && it.updatesDraft }.associateBy { it.batch }
    }
    val courses = currentDraft?.courses.orEmpty()
    fun previewDraft() {
        val draft = currentDraft ?: return
        val selected = draft.courses.filter { it.id in selection }
        if (selected.isEmpty()) {
            reviewing = true
            return
        }
        reviewing = false
        preview = AiChatPreviewRequest(selected, showingSelection = selected.size < draft.courses.size,
            termId = draftTarget, newTerm = draftNewTerm, comparisonOnly = draft.comparisonOnly,
            sourceTruncated = draft.sourceTruncated)
    }
    val defaultTerm = stringResource(R.string.ai_chat_default_term)
    val defaultPrompt = stringResource(R.string.ai_chat_default_prompt)
    val channelPreferences = channels.preferences
    val channelsLoading = channels.busy || channels.loadFailed || channels.saveFailed
    val defaultConfig = remember(config, channelPreferences) {
        val model = channelPreferences.defaultModel?.takeIf {
            channelPreferences.defaultEndpoint == aiEndpointOrNull(config.apiUrl)?.toString()
        }
        if (model == null) config else config.copy(model = model)
    }
    val activeConfig = remember(channelPreferences, defaultConfig) {
        channelPreferences.channels.firstOrNull { it.id == channelPreferences.activeId }?.config ?: defaultConfig
    }
    val configured = remember(activeConfig) { activeConfig.isComplete }
    val canEdit = (configured || tools != null || settings != null) && request == null && !saving
    fun changeChannels(value: AiChatChannelPreferences) {
        scope.launch { channels.save(value) }
    }

    fun loadAttachments(uris: List<Uri>, documents: Boolean = false, deleteCapture: Boolean = false) {
        if (uris.isEmpty() || loadingImage) return
        loadingImage = true
        failedRequest = null
        error = null
        notice = null
        lastSavedReceipt = null
        scope.launch {
            try {
                val selected = uris.distinct()
                val available = AI_ATTACHMENT_LIMIT - attachmentKeys.size
                val errors = mutableListOf<String>()
                if (selected.size > available) errors += resources.getString(R.string.ai_chat_attachment_limit, AI_ATTACHMENT_LIMIT)
                for ((index, uri) in selected.take(available.coerceAtLeast(0)).withIndex()) {
                    try {
                        val photo = !documents || withContext(Dispatchers.IO) {
                            context.contentResolver.getType(uri)?.startsWith("image/") == true
                        }
                        val prepared = if (photo) client.prepareImage(context, uri) else client.prepareDocument(context, uri)
                        prepared.preview?.recycle()
                        attach(prepared.copy(preview = null))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        val reason = context.aiImportErrorText(failure) ?: resources.getString(
                            if (documents) R.string.ai_error_document_read else R.string.ai_error_open_image)
                        val number: Int = index + 1
                        errors += resources.getString(R.string.ai_chat_attachment_error, number, reason)
                    }
                }
                error = errors.distinct().take(2).joinToString("\n").ifEmpty { null }
            } finally {
                loadingImage = false
                if (deleteCapture) withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { context.contentResolver.delete(uris.first(), null, null) }
                }
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AI_ATTACHMENT_LIMIT)) {
        loadAttachments(it)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        loadAttachments(it, documents = true)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        cameraUri = null
        if (uri != null && saved) loadAttachments(listOf(uri), deleteCapture = true)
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
        if (replyTo != null && pending == null || !followLatestReply || listState.isScrollInProgress) return@LaunchedEffect
        if (history.isEmpty() && pending == null && interruptedReceipt == null) return@LaunchedEffect
        val pendingItems = if (pending != null) 2 else 0
        val interruptedItems = if (interruptedReceipt != null) 1 else 0
        listState.requestScrollToItem(visibleHistory.size * 2 + pendingItems + interruptedItems)
    }

    fun beginEdit(turn: AiScheduleTurn) {
        if (editingId == null) draftBeforeEdit = message to attachmentKeys
        editingId = turn.id
        message = turn.prompt
        replyTo = null
        attachmentKeys = listOfNotNull(turn.sourceKey.takeIf { turn.arrivedWithImage })
        error = null
        failedRequest = null
        interruptedReceipt = null
        messageFocus.requestFocus()
    }

    if (!visible) return
    AiChatFrame(standalone, saving, onDismiss) {
        val colors = MaterialTheme.colorScheme
        val background = colors.background
        val shareHost = LocalView.current
        val chatComposition = rememberCompositionContext()
        val density = LocalDensity.current
        val shareLabel = stringResource(R.string.ai_chat_share_screenshot)
        val focus = LocalFocusManager.current
        val animateDialog = motionEnabled && !standalone
        val screenEntrance = remember(animateDialog) { Animatable(if (animateDialog) 0f else 1f) }
        var closing by remember { mutableStateOf(false) }
        LaunchedEffect(animateDialog) {
            if (animateDialog) {
                screenEntrance.snapTo(0f)
                screenEntrance.animateTo(1f, tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate))
            } else screenEntrance.snapTo(1f)
        }
        fun dismissAnimated() {
            if (saving || closing) return
            if (!animateDialog) {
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

        fun send(
            answer: String = message,
            keys: List<String> = uploads,
            replacingId: Long? = editingId,
            fromChoice: Boolean = false,
            inReplyTo: Long? = replyTo,
            retryBatch: AiAttachmentPosition? = null,
            preserveDraft: Boolean = false,
        ) {
            val hasUpload = keys.isNotEmpty()
            val prompt = answer.trim().ifEmpty { if (hasUpload) defaultPrompt else return }
            if (request != null || saving || preparing || channelsLoading) return
            val edited = history.lastOrNull { it.id == replacingId }
            val keepSiblings = edited?.batch != null && (replacingId == editingId || edited != history.lastOrNull())
            val replacement = replacingId.takeUnless { keepSiblings }
            val prefix = if (replacement == null) history else history.takeWhile { it.id != replacement }
            focus.clearFocus()
            val ordinal = if (!hasUpload) prompt.attachmentOrdinal() else null
            val addressed = when {
                hasUpload -> null
                ordinal != null -> prefix.attachmentAt(ordinal)
                keepSiblings -> edited
                else -> prefix.lastOrNull { it.id == inReplyTo }
            }
            if (ordinal != null && addressed == null && prefix.any { it.arrivedWithImage }) {
                error = resources.getString(R.string.ai_chat_attachment_missing, ordinal)
                return
            }
            val previousKey = addressed?.sourceKey ?: prefix.lastOrNull { it.sourceKey != null }?.sourceKey
            val related = if (addressed?.sourceKey != null) prefix.forAttachment(addressed.sourceKey) else prefix
            val intent = aiChatIntent(prompt, related, hasUpload, answeringAttachment = addressed?.batch != null)
            val offlineSetting = if (!configured && !hasUpload && prefix.lastOrNull()?.question == null &&
                settings != null && "show_settings" in intent.tools) localAiSetting(prompt) else null
            val offlineSchedule = !configured && !hasUpload && tools != null && (
                intent.courseLookup != null || "list_terms" in intent.tools && requestsAllTimetables(prompt) ||
                    "get_schedule" in intent.tools && intent.tools.none { aiInternalTools[it]?.write == true } &&
                    requestedAiScheduleRange(prompt, today) != null
                )
            if (!configured && offlineSetting == null && !offlineSchedule) {
                onOpenSettings()
                return
            }
            error = null
            notice = null
            lastSavedReceipt = null
            failedRequest = null
            interruptedReceipt = null
            stream = AiChatStreamUpdate()
            followLatestReply = true
            val started = SystemClock.elapsedRealtime()
            val submission = PendingAiMessage(prompt, keys, replacingId, started, effectiveAiModel(activeConfig),
                fromChoice, addressed?.id, retryBatch, preserveDraft)
            val responseConfig = activeConfig
            val batchId = if (keys.size > 1) UUID.randomUUID().toString() else null
            val positions = when {
                hasUpload && !fromChoice && !preserveDraft && replacingId == null && keys == uploads && record.pausedBatch.size == keys.size ->
                    record.pausedBatch
                batchId == null -> listOf(retryBatch ?: edited?.batch?.takeIf { hasUpload })
                else -> keys.indices.map { AiAttachmentPosition(batchId, it + 1, keys.size) }
            }
            val sourceKey = previousKey?.takeIf { !hasUpload && (intent.revisitAttachment || intent.canDraft &&
                (addressed != null || related.lastOrNull()?.sourceKey != null || prompt.referencesAttachment())) }
            val contextTurns = when {
                positions.firstOrNull() != null -> prefix.filter(AiScheduleTurn::isOrdinaryMessage)
                sourceKey != null && !explicitlyReferencesEarlierAttachment.containsMatchIn(prompt) -> related.forAttachment(sourceKey)
                else -> related
            }
            var requestedPage: AiSetting? = null
            suspend fun recognizeOne(key: String?, position: AiAttachmentPosition?): AiScheduleTurn {
                val entries = linkedSetOf<AiSetting>()
                val startTime = SystemClock.elapsedRealtime()
                val source = (key ?: sourceKey)?.let { image(it, preview = false) }
                val compareKey = when {
                    source == null || position != null || !intent.canDraft ||
                        !explicitlyReferencesEarlierAttachment.containsMatchIn(prompt) -> null
                    else -> prefix.lastOrNull { it.sourceKey != null && it.sourceKey != source.key }?.sourceKey
                }
                val attachment = if (source != null && compareKey != null) {
                    source.copy(previousDataUrl = image(compareKey, preview = false).dataUrl)
                } else source
                val response = when {
                    recognize != null -> recognize(attachment, responseConfig, contextTurns, prompt, termContext, hasUpload)
                    offlineSetting != null -> {
                        entries += offlineSetting
                        requestedPage = offlineSetting
                        AiScheduleTurn(prompt, "", emptyList(), updatesDraft = false, localSchedule = true)
                    }
                    offlineSchedule -> checkNotNull(intent.readScheduleSource(prompt, today, termContext, checkNotNull(tools)))
                        .localReply(prompt, resources)
                    else -> client.recognizeStreaming(
                        attachment, responseConfig, contextTurns, prompt, termContext, hasUpload,
                        mcpToolExecutor = tools?.withSettings(settings, resources) { topic, show ->
                            entries += topic
                            if (show && requestedPage == null) requestedPage = topic
                        },
                        clarificationText = context::aiImportErrorText,
                        today = today,
                        replyLanguage = resources.configuration.locales[0].toLanguageTag(),
                        localLookupReply = { it.localReply(prompt, resources) },
                        position = position ?: addressed?.batch,
                    ) { stream = it }
                }
                val localPage = requestedPage?.takeIf { response.localSchedule && settings != null }
                return response.copy(
                    reply = if (localPage == null) response.reply else checkNotNull(settings).describe(localPage, resources)
                        .ifBlank { resources.getString(R.string.ai_setting_manual) },
                    settings = entries.toList(), sourceKey = attachment?.key,
                    targetTermId = response.targetTermId ?: if (response.courses.isNotEmpty()) {
                        if (!hasUpload) contextTurns.lastOrNull(AiScheduleTurn::updatesDraft)?.targetTermId
                            ?: timetables?.state?.activeTermId else timetables?.state?.activeTermId
                    } else null,
                    arrivedWithImage = hasUpload,
                    documentLabel = attachment?.documentLabel.takeIf { hasUpload },
                    modelLabel = if (response.localSchedule) null else effectiveAiModel(responseConfig),
                    elapsedMs = SystemClock.elapsedRealtime() - startTime,
                    comparisonOnly = intent.comparisonOnly,
                    sourceTruncated = attachment?.documentTruncated == true,
                    batch = position ?: contextTurns.lastOrNull { sourceKey != null && it.sourceKey == sourceKey }?.batch,
                )
            }

            pending = submission.copy(replacingId = replacement)
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    for ((index, position) in positions.withIndex()) {
                        ensureActive()
                        val key = keys.getOrNull(index)
                        stream = AiChatStreamUpdate()
                        pending = submission.copy(attachmentKeys = listOfNotNull(key), batch = position,
                            replacingId = replacement.takeIf { index == 0 }, startedAt = SystemClock.elapsedRealtime())
                        val result = try {
                            recognizeOne(key, position)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            if (batchId == null) throw failure
                            AiScheduleTurn(prompt, context.aiImportErrorText(failure) ?: resources.getString(R.string.ai_chat_failed),
                                emptyList(), updatesDraft = false, sourceKey = key, arrivedWithImage = true, batch = position,
                                attachmentFailed = true, modelLabel = submission.model)
                        }
                        ensureActive()
                        val turn = result.copy(id = nextId++)
                        val priorDraft = currentDraft
                        history = (if (index == 0) prefix else history) + turn
                        if (chats.active !== this@Conversation) markUnread()
                        chosenOptions = emptySet()
                        if (turn.updatesDraft || replacement != null) {
                            selectDraft(history.lastOrNull(AiScheduleTurn::updatesDraft), priorDraft)
                        }
                        if (batchId == null && turn.courses.isNotEmpty() && timetables != null && turn.question == null) {
                            preview = AiChatPreviewRequest(turn.courses, termId = draftTarget, comparisonOnly = turn.comparisonOnly,
                                sourceTruncated = turn.sourceTruncated)
                        } else settingsPrompt = requestedPage
                        if (!fromChoice && !preserveDraft) {
                            keepRemaining(keys.drop(index + 1), positions.drop(index + 1).filterNotNull())
                            if (index == positions.lastIndex) message = ""
                        }
                        if (!preserveDraft) {
                            replyTo = null
                            editingId = null
                            draftBeforeEdit = null
                        }
                        AppDiagnosticsLogger.info(if (turn.attachmentFailed) "ai.recognition.failed" else "ai.recognition.completed",
                            mapOf("durationMs" to (turn.elapsedMs ?: 0L), "courses" to turn.courses.size))
                    }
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

        if (!standalone) AiChatDialogSystemBars()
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
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    navigationButton(!saving) { dismissAnimated() }
                    val heading = record.name.ifBlank { if (history.isNotEmpty()) title else "" }
                    val historyLabel = stringResource(R.string.ai_history_title)
                    Box(Modifier.weight(1f)) {
                        Surface(
                            onClick = {
                                haptics.click()
                                focus.clearFocus()
                                chats.showingHistory = true
                            },
                            enabled = !saving && !sharing,
                            shape = MaterialTheme.shapes.medium,
                            color = Color.Transparent,
                            contentColor = colors.onSurface,
                            modifier = Modifier.testTag("ai-chat-history"),
                        ) {
                            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(heading.ifBlank { stringResource(R.string.screen_ai_assistant) }, Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BadgedBox(badge = {
                                    if (chats.all.any { it !== this@Conversation && (it.approval != null || it.record.unread) }) Badge()
                                }) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, historyLabel, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (history.isNotEmpty()) AppCircleIconButton(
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
                        enabled = request == null && !sharing,
                        modifier = Modifier.testTag("ai-chat-share-image"),
                        contentColor = colors.onSurfaceVariant, containerColor = colors.surfaceContainerLow,
                        borderColor = Color.Transparent,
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
                            } else Icon(Icons.Rounded.Share, shareLabel, Modifier.size(21.dp))
                        }
                    }
                    if (empty) {
                        AppCircleIconButton(onClick = { haptics.click(); onOpenSettings() }, enabled = !channelsLoading,
                            modifier = Modifier.testTag("ai-chat-settings"), contentColor = colors.primary,
                            containerColor = colors.surfaceContainerLow, borderColor = Color.Transparent) {
                            Icon(Icons.Rounded.Tune, stringResource(R.string.settings_ai_import_panel_title))
                        }
                    } else {
                        AppCircleIconButton(onClick = {
                            haptics.click()
                            focus.clearFocus()
                            chats.create()
                        }, enabled = !saving && !sharing, modifier = Modifier.testTag("ai-chat-new"),
                            containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                            borderColor = Color.Transparent) {
                            Icon(Icons.Rounded.EditNote, stringResource(R.string.ai_chat_new))
                        }
                    }
                }
                HorizontalDivider(color = topDivider)
                if (chats.failed) AiHistoryRetry(chats)
                if (channels.loadFailed || channels.saveFailed) {
                    AiChatErrorNotice(stringResource(R.string.ai_chat_channels_failed), null,
                        retryEnabled = !channels.busy, onRetry = { scope.launch { channels.retry() } })
                }
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                val showWelcome = history.isEmpty() && pending == null && interruptedReceipt == null
                if (showWelcome) {
                    AiChatWelcome(configured, today, previewContext, onOpenSettings) { prompt ->
                        message = prompt
                        messageFocus.requestFocus()
                    }
                } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("ai-chat-transcript"),
                    state = listState,
                    contentPadding = PaddingValues(top = 16.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    visibleHistory.forEach { turn ->
                        item(key = "user-${turn.id}") {
                            Box(Modifier.testTag("ai-chat-user-${turn.id}")) {
                                val original = displayedImage(turn.sourceKey.takeIf { turn.arrivedWithImage })
                                UserMessage(
                                    text = turn.prompt,
                                    bitmap = original?.preview,
                                    documentLabel = turn.documentLabel ?: original?.documentLabel,
                                    onPreview = { turn.sourceKey?.let(::openAttachment) },
                                    position = turn.batch,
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
                                        receipt = AiReplyReceipt(if (turn.attachmentFailed) AiReplyStatus.Failed else AiReplyStatus.Completed,
                                            turn.elapsedMs, turn.usage, turn.localSchedule),
                                    onRegenerate = if (turn == history.lastOrNull() && !turn.attachmentFailed) {
                                        {
                                            val original = history.dropLast(1).lastOrNull {
                                                turn.sourceKey != null && it.sourceKey == turn.sourceKey
                                            }
                                            send(
                                                answer = turn.prompt, keys = listOfNotNull(turn.sourceKey.takeIf { turn.arrivedWithImage }),
                                                replacingId = turn.id, inReplyTo = original?.id,
                                                retryBatch = turn.batch.takeIf { turn.arrivedWithImage },
                                                preserveDraft = true,
                                            )
                                        }
                                    } else null,
                                )
                            }) {
                                if (turn.mcpCalls.isNotEmpty()) AiChatMcpBadge(turn.mcpCalls, active = false)
                                if (turn.reasoning.isNotBlank()) AiChatReasoning(turn.reasoning)
                                val activeSource = turn.batch != null && batchLatest[turn.batch]?.id == turn.id
                                if (turn.attachmentFailed) {
                                    Text(responseText, color = colors.error)
                                    if (activeSource && turn.sourceKey != null) {
                                        AppOutlinedButton(
                                            enabled = canEdit && !preparing && editingId == null,
                                            onClick = { send(turn.prompt, listOf(turn.sourceKey), replacingId = null,
                                                fromChoice = true, retryBatch = turn.batch) },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("ai-retry-attachment-${turn.id}"),
                                        ) { Text(stringResource(R.string.ai_chat_retry)) }
                                    }
                                } else if (turn.reply.isNotBlank() && responseText != turn.question?.text?.withoutAiDividers()) SelectionContainer {
                                    AiChatMarkdown(responseText, assistantReply = true)
                                }
                                if (turn.sourceTruncated) Text(stringResource(R.string.ai_chat_partial_source),
                                    style = MaterialTheme.typography.bodySmall, color = colors.error)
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
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai-chat-open-week"),
                                    ) { Text(stringResource(R.string.week_picker_title)) }
                                }
                                val question = turn.question
                                if (question != null) {
                                    if (turn == questionTurn && pending == null) {
                                        fun answerChoice(answer: String) {
                                            if ((history.lastOrNull()?.id == turn.id || replyTo == turn.id) && editingId == null) {
                                                send(answer, keys = emptyList(), replacingId = null, fromChoice = true, inReplyTo = turn.id)
                                            }
                                        }
                                        AiQuestionCard(
                                            question = question,
                                            selected = chosenOptions,
                                            enabled = canEdit && !preparing && !channelsLoading && editingId == null,
                                            onSelect = { option ->
                                                if (!question.multiple) answerChoice(option)
                                                else chosenOptions = if (option in chosenOptions) chosenOptions - option else chosenOptions + option
                                            },
                                            onCustom = { messageFocus.requestFocus() },
                                            onConfirm = {
                                                answerChoice(resources.getString(R.string.ai_chat_choice_message, question.text,
                                                    question.options.filter { it in chosenOptions }.joinToString("\n")))
                                            },
                                        )
                                    } else Text(question.text.withoutAiDividers())
                                }
                                if (activeSource && !turn.attachmentFailed && replyTo != turn.id) {
                                    AppOutlinedButton(
                                        enabled = canEdit && !preparing && editingId == null && uploads.isEmpty(),
                                        onClick = {
                                            replyTo = turn.id
                                            chosenOptions = emptySet()
                                            followLatestReply = false
                                            if (question?.options.isNullOrEmpty()) messageFocus.requestFocus()
                                            else {
                                                focus.clearFocus()
                                                val row = visibleHistory.indexOfFirst { it.id == turn.id }
                                                if (row >= 0) listState.requestScrollToItem(row * 2 + 1)
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai-reply-attachment-${turn.id}"),
                                    ) { Text(stringResource(R.string.ai_chat_reply_attachment, turn.batch.index)) }

                                }
                                if (turn.courses.isNotEmpty()) {
                                    val count = turn.courses.size
                                    val summary = pluralStringResource(R.plurals.ai_chat_review, count, count)
                                    val canPreview = if (turn.batch != null) batchDrafts[turn.batch]?.id == turn.id
                                        else turn == currentDraft && questionTurn == null
                                    if (timetables != null && canPreview) {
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
                                            AppOutlinedButton(onClick = { haptics.click(); selectDraft(turn); reviewing = true },
                                                enabled = request == null && !saving,
                                                modifier = Modifier.heightIn(min = 48.dp).testTag(if (turn.batch == null) "ai-chat-review"
                                                    else "ai-chat-review-${turn.id}")) { Text(summary) }
                                            AppOutlinedButton(onClick = { haptics.click(); selectDraft(turn); previewDraft() },
                                                enabled = request == null && !saving,
                                                modifier = Modifier.heightIn(min = 48.dp).testTag("ai-preview-attachment-${turn.id}")) {
                                                Text(stringResource(R.string.ai_chat_preview))
                                            }
                                        }
                                    } else {
                                        Text(summary, style = MaterialTheme.typography.labelMedium)
                                        AppOutlinedButton(onClick = { haptics.click(); historyDraftId = turn.id },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("ai-history-draft-${turn.id}")) {
                                            Text(stringResource(R.string.ai_chat_history_draft))
                                        }
                                    }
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
                                val currentKey = turn.attachmentKeys.firstOrNull()
                                val current = displayedImage(currentKey)
                                UserMessage(
                                    text = turn.prompt,
                                    bitmap = current?.preview,
                                    documentLabel = current?.documentLabel,
                                    onPreview = { currentKey?.let(::openAttachment) },
                                    position = turn.batch,
                                )
                            }
                        }
                        item(key = "assistant-$nextId") {
                            Box(Modifier.testTag("ai-chat-assistant-$nextId")) {
                                AssistantMessage(turn.model, footer = { AiPendingReplyReceipt(turn.startedAt) }) {
                                    turn.batch?.let { position ->
                                        Text(stringResource(R.string.ai_chat_attachment_progress, position.index, position.total),
                                            style = MaterialTheme.typography.labelLarge, color = colors.primary,
                                            modifier = Modifier.testTag("ai-attachment-progress"))
                                    }
                                    if (stream.mcpCalls.isNotEmpty()) {
                                        AiChatMcpBadge(stream.mcpCalls, active = stream.toolRunning)
                                    }
                                    if (stream.reasoning.isNotBlank()) AiChatReasoning(stream.reasoning, thinking = stream.reply.isBlank())
                                    if (stream.reply.isNotBlank()) SelectionContainer {
                                        AiChatMarkdown(stream.reply, assistantReply = true, streaming = true)
                                    }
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
                    visible = notice != null || record.imports.isNotEmpty(),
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
                        if (record.imports.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppOutlinedButton(onClick = { haptics.click(); importHistoryOpen = true },
                                    enabled = !saving, modifier = Modifier.heightIn(min = 48.dp).testTag("ai-chat-import-history")) {
                                    Text(stringResource(R.string.ai_chat_import_history))
                                }
                                lastSavedReceipt?.takeIf { saved ->
                                    notice != null && timetables?.state?.terms?.any { it.id == saved.termId } == true
                                }?.let { saved ->
                                    AppOutlinedButton(onClick = { haptics.click(); preview = saved.preview() },
                                        enabled = request == null && !saving,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai-chat-preview-added")) {
                                        Text(stringResource(R.string.ai_chat_preview_view_added))
                                    }
                                }
                            }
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
                                onRetry = {
                                    failed.submitted.let {
                                        send(it.prompt, it.attachmentKeys, it.replacingId, it.fromChoice, it.replyTo, it.batch, it.preserveDraft)
                                    }
                                },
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
                        Text(stringResource(if (editedBatch == null) R.string.ai_chat_editing else R.string.ai_chat_edit_batch), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        AppCircleIconButton(enabled = request == null, onClick = {
                            haptics.click()
                            draftBeforeEdit?.let { (draft, attachments) -> message = draft; attachmentKeys = attachments }
                            editingId = null
                            draftBeforeEdit = null
                            failedRequest = null
                            error = null
                            focus.clearFocus()
                        }) { Icon(Icons.Rounded.Close, stringResource(android.R.string.cancel)) }
                    }
                }
                if (replyTurn?.batch != null && pending == null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ai_chat_reply_attachment, replyTurn.batch.index),
                            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        AppCircleIconButton(onClick = { replyTo = null; chosenOptions = emptySet() }) {
                            Icon(Icons.Rounded.Close, stringResource(android.R.string.cancel))
                        }
                    }
                }
                if (notice != null || error != null) Spacer(Modifier.height(8.dp))
                AiChatComposer(
                    message = if (request == null) message else "",
                    onMessageChange = { message = it.take(AI_SCHEDULE_PROMPT_LIMIT); failedRequest = null },
                    focusRequester = messageFocus,
                    editable = canEdit,
                    sendEnabled = canEdit && !preparing && !channelsLoading && (message.isNotBlank() || uploads.isNotEmpty()),
                    onSend = { send() },
                    onStop = request?.let { running -> { running.cancel() } },
                    model = {
                        AiChatChannelControls(
                            settingsConfig = defaultConfig, activeConfig = activeConfig, preferences = channelPreferences,
                            client = client, enabled = request == null && !saving && !channels.busy && !channels.loadFailed,
                            onChange = ::changeChannels, onConfigureDefault = onOpenSettings,
                        )
                    },
                    attachmentVisible = request == null && (preparing || uploads.isNotEmpty()),
                    attachment = {
                        if (request == null) {
                            if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
                            if (uploads.isNotEmpty()) DraftAttachments(uploads, ::openAttachment) { key ->
                                haptics.click()
                                attachmentKeys = attachmentKeys - key
                                failedRequest = null
                                error = null
                            }
                        }
                    },
                    attachmentAction = {
                        Box {
                            val attachSource = remember { MutableInteractionSource() }
                            FilledTonalIconButton(
                                onClick = { haptics.click(); focus.clearFocus(); attachmentMenu = true },
                                enabled = configured && canEdit && !channelsLoading && !loadingImage && replyTo == null,
                                interactionSource = attachSource,
                                modifier = Modifier.testTag("ai-chat-attach").minimumInteractiveComponentSize().size(40.dp)
                                    .pressFeedback(attachSource, 0.94f),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface,
                                ),
                            ) { Icon(Icons.Rounded.Add, stringResource(R.string.ai_chat_attach), modifier = Modifier.size(22.dp)) }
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
    connectionSettings?.invoke(defaultConfig) {
        if (channelPreferences.defaultModel != null || channelPreferences.activeId != null) {
            changeChannels(channelPreferences.copy(defaultModel = null, defaultEndpoint = null, activeId = null))
        }
    }
    history.firstOrNull { it.id == historyDraftId }?.let { turn ->
        AiHistoricalDraftDialog(turn.courses, onDismiss = { historyDraftId = null })
    }
    if (importHistoryOpen) AiImportHistoryDialog(
        records = record.imports,
        availableTerms = timetables?.state?.terms?.map { it.id }.orEmpty(),
        onPreview = { saved -> importHistoryOpen = false; preview = saved.preview() },
        onDismiss = { importHistoryOpen = false },
    )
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
                val draft = currentDraft
                if (updated.termId != draftTarget && draft != null && current.existingWeek == null && !current.alreadyAppended) {
                    history = history.map { if (it.id == draft.id) it.copy(targetTermId = updated.termId) else it }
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
        val targetName = plan.target.term.aiDisplayName(timetables.state)
        val existing = plan.target.snapshot.courses.takeIf { plan.newName == null }.orEmpty()
        val missingDetails = remember(plan.items, existing, plan.target.snapshot.extraWeeks) {
            val extraWeeks = if (plan.newName == null) plan.target.snapshot.extraWeeks.coerceAtLeast(0) else 0
            val totalWeeks = derivedWeekCount(null, existing + plan.items, currentWeek = 1) + extraWeeks
            plan.items.mapNotNull { course ->
                val weeks: Iterable<Int> = if (course.weeks.isEmpty()) 1..totalWeeks else course.weeks
                val teacher = course.teacher.isBlank() && weeks.any { course.teacherForWeek(it).isBlank() }
                val location = course.location.isBlank() && weeks.any { course.locationForWeek(it).isBlank() }
                if (teacher || location) course.id to MissingImportDetails(teacher, location) else null
            }.toMap()
        }
        val editedCourses = remember(plan.items) { mutableStateMapOf<String, CourseItem>() }
        AppAlertDialog(
            onDismissRequest = { if (!saving) reviewed = null },
            stackActions = stacked,
            title = { Text(stringResource(R.string.ie_import_confirm_title)) },
            text = {
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 400.dp).testTag("ai-import-confirm-list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (plan.newName != null) {
                                AppOutlinedTextField(value = plan.newName, onValueChange = { reviewed = plan.copy(newName = it.take(80)) },
                                    modifier = Modifier.testTag("ai-import-name"),
                                    label = { Text(stringResource(R.string.import_diff_new_term_label)) }, enabled = !saving, singleLine = true)
                                Text(stringResource(R.string.ai_import_new_active, targetName))
                            } else Text(targetName, style = MaterialTheme.typography.titleMedium)
                            Text(pluralStringResource(R.plurals.ai_chat_preview_selected, plan.items.size, plan.items.size))
                            if (plan.hasDuplicates) Text(
                                stringResource(R.string.ai_import_confirm_duplicates),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("ai-import-confirm-duplicates"),
                            )
                            if (missingDetails.isNotEmpty()) Text(
                                stringResource(R.string.ai_import_fill_missing_details),
                                modifier = Modifier.testTag("ai-import-missing-details"),
                            )
                            error?.let { failure ->
                                Text(
                                    failure,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.testTag("ai-import-confirm-error"),
                                )
                            }
                        }
                    }
                    items(plan.items, key = CourseItem::id) { course ->
                        val overlaps = remember(course, existing, plan.items) {
                            (existing.asSequence() + plan.items.asSequence()).filter { other ->
                                val first = course.typedClock()
                                val second = other.typedClock()
                                !other.hidden && courseConflictOrNull(course, other) != null &&
                                    (first == null || second == null || first.first < second.second && second.first < first.second)
                            }.map { it.title }.distinct().take(3).toList()
                        }
                        val fields = missingDetails[course.id]
                        val edited = editedCourses[course.id] ?: course
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column { AiCourseSummary(course) }
                            if (fields?.teacher == true) AppOutlinedTextField(
                                value = edited.teacher,
                                onValueChange = { editedCourses[course.id] = (editedCourses[course.id] ?: course).copy(teacher = it.take(120)) },
                                modifier = Modifier.fillMaxWidth().testTag("ai-import-teacher-${course.id}"),
                                label = { Text(stringResource(R.string.settings_display_summary_teacher)) },
                                enabled = !saving,
                                singleLine = true,
                            )
                            if (fields?.location == true) AppOutlinedTextField(
                                value = edited.location,
                                onValueChange = { editedCourses[course.id] = (editedCourses[course.id] ?: course).copy(location = it.take(160)) },
                                modifier = Modifier.fillMaxWidth().testTag("ai-import-location-${course.id}"),
                                label = { Text(stringResource(R.string.settings_display_summary_location)) },
                                enabled = !saving,
                                singleLine = true,
                            )
                            if (overlaps.isNotEmpty()) Text(
                                stringResource(R.string.ai_import_overlap, overlaps.joinToString(stringResource(R.string.settings_list_separator))),
                                Modifier.testTag("ai-import-overlap"), color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                AppDialogPrimaryButton(enabled = plan.newName?.isBlank() != true && !saving,
                    modifier = Modifier.aiDialogAction(stacked).testTag("ai-import-save"), adaptiveHeight = true, onClick = {
                    if (!saving && reviewed == plan) {
                        val items = plan.items.map { course ->
                            val edited = editedCourses[course.id] ?: return@map course
                            val fields = missingDetails[course.id]
                            course.copy(
                                teacher = if (fields?.teacher == true) edited.teacher.trim() else course.teacher,
                                location = if (fields?.location == true) edited.location.trim() else course.location,
                            )
                        }
                        saving = true
                        error = null
                        notice = null
                        lastSavedReceipt = null
                        scope.launch {
                            try {
                                if (plan.newName != null) {
                                    val name = plan.newName.trim()
                                    withContext(NonCancellable) {
                                        val id = timetables.create(name, plan.target, items)
                                        val receipt = AiImportReceipt(id, name, items)
                                        recordImport(receipt)
                                        lastSavedReceipt = receipt
                                    }
                                    reviewed = null
                                    preview = null
                                    onDismiss()
                                } else {
                                    val receiptTermName = plan.target.term.aiStableName(timetables.state)
                                    var createdReceipt: AiImportReceipt? = null
                                    val count = withContext(NonCancellable) {
                                        val saved = com.x500x.cursimple.core.data.newRecognizedCourses(plan.target.snapshot.manualCourses, items)
                                        timetables.append(plan.target, items).also { added ->
                                            if (added > 0 && saved.size == added) {
                                                val receipt = AiImportReceipt(plan.target.term.id, receiptTermName, saved)
                                                recordImport(receipt)
                                                createdReceipt = receipt
                                            }
                                        }
                                    }
                                    lastSavedReceipt = createdReceipt
                                    notice = if (count > 0) resources.getQuantityString(R.plurals.ai_chat_added, count, count)
                                    else resources.getString(R.string.ai_chat_already_added)
                                    reviewed = null
                                    preview = null
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                // Keep the confirmation dialog and user-entered teacher/location edits open for retry.
                                error = resources.getString(R.string.ai_import_retry_preview)
                            } finally {
                                saving = false
                            }
                        }
                    }
                }) { Text(stringResource(if (saving) R.string.ai_chat_saving else R.string.term_save)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(enabled = !saving, modifier = Modifier.aiDialogAction(stacked), adaptiveHeight = true, onClick = { reviewed = null }) {
                    Text(stringResource(R.string.ie_cancel))
                }
            },
        )
    }

    previewAttachment?.let { attachment ->
        AiChatZoomableImageDialog(
            attachment = attachment,
            onDismiss = { previewAttachment = null },
        )
    }
}

private data class MissingImportDetails(val teacher: Boolean, val location: Boolean)

@Composable
private fun AiChatSession.DraftAttachments(keys: List<String>, open: (String) -> Unit, remove: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (keys.size > 1) Text(
            stringResource(R.string.ai_chat_attachment_batch, keys.size),
            style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
            modifier = Modifier.testTag("ai-attachment-count"),
        )
        LazyRow(Modifier.fillMaxWidth().testTag("ai-draft-attachments"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(keys, key = { _, key -> key }) { index, key ->
                val item = displayedImage(key)
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (keys.size > 1) Text((index + 1).toString(), Modifier.padding(start = 4.dp),
                            style = MaterialTheme.typography.labelMedium, color = colors.primary)
                        if (item == null) {
                            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            }
                        }
                        item?.preview?.let { bitmap ->
                            ChatThumbnail(bitmap, Modifier.size(56.dp).testTag("ai-chat-attachment-preview")) { open(key) }
                        }
                        item?.documentLabel?.let { label ->
                            DocumentAttachmentChip(label, Modifier.widthIn(max = 156.dp).testTag("ai-chat-document-preview"))
                        }
                        val removeDescription = item?.documentLabel?.let { label ->
                            stringResource(R.string.ai_chat_remove_attachment_named, index + 1, label)
                        } ?: if (keys.size > 1) {
                            stringResource(R.string.ai_chat_remove_attachment_indexed, index + 1)
                        } else {
                            stringResource(R.string.ai_chat_remove_attachment)
                        }
                        AppCircleIconButton(onClick = { remove(key) }, modifier = Modifier.testTag("ai-remove-attachment-$index")) {
                            Icon(Icons.Rounded.Close, removeDescription)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiChatSession.displayedImage(source: String?): PreparedAiScheduleImage? {
    if (source == null) return null
    val resources = LocalResources.current
    return key(source) {
        produceState<PreparedAiScheduleImage?>(null) {
            try {
                value = thumbnail(source)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (source in attachmentKeys) attachmentKeys = attachmentKeys - source
                error = resources.getString(R.string.ai_history_attachment_failed)
            }
        }.value
    }
}

@Composable
private fun AiChatFrame(standalone: Boolean, saving: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    if (standalone) {
        androidx.activity.compose.BackHandler(enabled = saving) { }
        content()
    } else {
        Dialog(
            onDismissRequest = { if (!saving) onDismiss() },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
            content = content,
        )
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
            if (question.multiple && question.options.isNotEmpty()) {
                Text(
                    stringResource(R.string.ai_chat_choice_multiple),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            question.options.forEachIndexed { index, option ->
                val tag = Modifier.testTag("ai-chat-option-$index")
                val label = option.withoutAiDividers()
                val choose = { haptics.click(); onSelect(option) }
                if (!question.multiple) {
                    AppOutlinedButton(
                        onClick = choose,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(tag),
                    ) { Text(label) }
                } else {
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
                    Surface(
                        modifier = Modifier.pressFeedback(interaction),
                        shape = MaterialTheme.shapes.medium,
                        color = container,
                        border = BorderStroke(1.dp, border),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(checked, enabled = enabled, role = Role.Checkbox,
                                    interactionSource = interaction, indication = LocalIndication.current) { choose() }
                                .then(tag).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(checked, null, enabled = enabled)
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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
                if (question.multiple) {
                    Button(
                        onClick = { haptics.confirm(); onConfirm() },
                        enabled = enabled && selected.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-chat-choice-confirm"),
                    ) { Text(stringResource(R.string.ai_chat_choice_confirm)) }
                }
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
    position: AiAttachmentPosition? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        val colors = MaterialTheme.colorScheme
        Column(Modifier.widthIn(max = minOf(maxWidth * 0.85f, 560.dp)), horizontalAlignment = Alignment.End) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (position != null) {
                        Text(stringResource(R.string.ai_chat_attachment_position, position.index, position.total),
                            style = MaterialTheme.typography.labelLarge)
                    }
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
    attachment: PreparedAiScheduleImage,
    onDismiss: () -> Unit,
) {
    val pageUrls = remember(attachment.key, attachment.dataUrl, attachment.extraImageUrls) { attachment.imageUrls }
    val pageCount = maxOf(pageUrls.size, if (attachment.preview != null) 1 else 0)
    var pageIndex by remember(attachment.key) { mutableIntStateOf(0) }
    var scale by remember(attachment.key, pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(attachment.key, pageIndex) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val haptics = rememberAppHaptics()

    val pageBitmapState = produceState<Result<Bitmap?>?>(
        initialValue = if (pageIndex == 0 && attachment.preview != null) Result.success(attachment.preview) else null,
        key1 = attachment.key,
        key2 = pageIndex,
    ) {
        if (pageIndex == 0 && attachment.preview != null) {
            value = Result.success(attachment.preview)
            return@produceState
        }
        val url = pageUrls.getOrNull(pageIndex)
        if (url == null) {
            value = Result.failure(IllegalStateException("missing_page"))
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            runCatching { decodeAiDataUrlBitmap(url, limit = 1600) }
        }
        value = decoded
    }
    val ownedBitmap = pageBitmapState.value?.getOrNull()?.takeIf { it !== attachment.preview }
    DisposableEffect(ownedBitmap) {
        onDispose { ownedBitmap?.recycle() }
    }
    val activeBitmap = pageBitmapState.value?.getOrNull()
    val imageBitmap = remember(activeBitmap) { activeBitmap?.asImageBitmap() }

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
                    .pointerInput(attachment.key, pageIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale <= 1.01f) Offset.Zero else clampOffset(offset + pan, newScale)
                        }
                    }
                    .pointerInput(attachment.key, pageIndex) {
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
                when {
                    imageBitmap != null -> Image(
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
                    pageBitmapState.value == null -> CircularProgressIndicator(color = Color.White)
                    else -> Text(
                        stringResource(R.string.ai_history_attachment_failed),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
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
                        val resetSource = remember { MutableInteractionSource() }
                        FilledTonalIconButton(
                            onClick = { haptics.click(); scale = 1f; offset = Offset.Zero },
                            interactionSource = resetSource,
                            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                .pressFeedback(resetSource, 0.92f).testTag("ai-chat-image-reset"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.56f),
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, stringResource(R.string.ai_chat_image_reset_zoom), Modifier.size(22.dp))
                        }
                    }
                }
                val closeSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    onClick = { haptics.click(); onDismiss() },
                    interactionSource = closeSource,
                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                        .pressFeedback(closeSource, 0.92f).testTag("ai-chat-image-close"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.56f),
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.settings_close), Modifier.size(22.dp))
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pageCount > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalIconButton(
                            onClick = { haptics.click(); pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                            enabled = pageIndex > 0,
                            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                .testTag("ai-chat-image-prev-page"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.56f),
                                contentColor = Color.White,
                                disabledContainerColor = Color.Black.copy(alpha = 0.28f),
                                disabledContentColor = Color.White.copy(alpha = 0.4f),
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.ai_chat_image_prev_page), Modifier.size(24.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            contentColor = Color.White,
                        ) {
                            Text(
                                "${pageIndex + 1} / $pageCount",
                                Modifier.padding(horizontal = 14.dp, vertical = 8.dp).testTag("ai-chat-image-page-indicator"),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { haptics.click(); pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1) },
                            enabled = pageIndex < pageCount - 1,
                            modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                                .testTag("ai-chat-image-next-page"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.56f),
                                contentColor = Color.White,
                                disabledContainerColor = Color.Black.copy(alpha = 0.28f),
                                disabledContentColor = Color.White.copy(alpha = 0.4f),
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.ai_chat_image_next_page), Modifier.size(24.dp))
                        }
                    }
                }
                Surface(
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
}

@Composable
internal fun AssistantMessage(
    model: String? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (model != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp), tint = colors.primary)
                Text(model, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        ProvideTextStyle(MaterialTheme.typography.bodyLarge) { content() }
        footer?.invoke()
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-chat-preview"),
                adaptiveHeight = true) { Text(stringResource(R.string.ai_chat_preview)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss, enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                adaptiveHeight = true) { Text(stringResource(R.string.settings_close)) }
        },
    )
}
