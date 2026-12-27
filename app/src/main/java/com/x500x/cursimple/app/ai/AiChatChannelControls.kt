package com.x500x.cursimple.app.ai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.UUID

@Composable
internal fun AiChatChannelControls(
    settingsConfig: AiImportConfig,
    activeConfig: AiImportConfig,
    preferences: AiChatChannelPreferences,
    client: AiScheduleImportClient,
    enabled: Boolean,
    onChange: (AiChatChannelPreferences) -> Unit,
    onConfigureDefault: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val triggerSource = remember { MutableInteractionSource() }
    var pickerOpen by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        if (pickerOpen) 180f else 0f,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "modelPickerArrow",
    )
    val activeChannel = preferences.channels.firstOrNull { it.id == preferences.activeId }
    val defaultName = stringResource(aiEndpointOrNull(settingsConfig.apiUrl)?.let(AiImportPreset::forEndpoint)?.labelRes
        ?: R.string.ai_chat_channel_default)
    val activeName = activeChannel?.name ?: defaultName
    var browsedId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<AiChatChannel?>(null) }
    var manualOpen by remember { mutableStateOf(false) }
    val browsedChannel = preferences.channels.firstOrNull { it.id == browsedId }
    val browsedConfig = browsedChannel?.config ?: settingsConfig

    fun selectModel(model: String) {
        val updated = if (browsedChannel == null) {
            preferences.copy(activeId = null, defaultModel = model, defaultEndpoint = aiEndpointOrNull(settingsConfig.apiUrl)?.toString())
        } else {
            preferences.copy(activeId = browsedChannel.id, channels = preferences.channels.map {
                if (it.id == browsedChannel.id) it.copy(config = it.config.copy(model = model)) else it
            })
        }
        onChange(updated)
        manualOpen = false
        pickerOpen = false
    }

    Surface(
        onClick = {
            haptics.click()
            focus.clearFocus()
            browsedId = preferences.activeId
            pickerOpen = true
        },
        enabled = enabled,
        modifier = Modifier.testTag("ai-chat-channel-model").minimumInteractiveComponentSize()
            .heightIn(min = 36.dp).pressFeedback(triggerSource),
        interactionSource = triggerSource,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (activeConfig.isComplete) effectiveAiModel(activeConfig) else stringResource(R.string.ai_chat_model_short),
                modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
            )
            Icon(Icons.Rounded.ExpandMore, stringResource(R.string.ai_chat_channel_model_title, activeName),
                Modifier.size(18.dp).rotate(arrowRotation), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    if (pickerOpen && editing == null) {
        AiChatChannelModelSheet(
            defaultName = defaultName, channels = preferences.channels,
            selectedId = browsedId, config = browsedConfig, client = client,
            onBrowseChannel = { browsedId = it }, onChooseModel = ::selectModel, onClose = { pickerOpen = false },
            onAdd = { editing = AiChatChannel(UUID.randomUUID().toString(), "", AiImportConfig("", "", "")) },
            onEdit = {
                if (browsedChannel == null) { pickerOpen = false; onConfigureDefault() }
                else editing = browsedChannel
            },
            onManual = { manualOpen = true },
        )
    }

    editing?.let { draft ->
        val existing = preferences.channels.any { it.id == draft.id }
        AiConnectionSheet(
            config = draft.config, channelName = draft.name, client = client, onClose = { editing = null },
            onDelete = if (!existing) null else ({
                onChange(preferences.copy(channels = preferences.channels.filterNot { it.id == draft.id },
                    activeId = preferences.activeId.takeUnless { it == draft.id }))
                editing = null
                pickerOpen = false
            }),
        ) { name, config ->
            val updated = draft.copy(name = name, config = config)
            val entries = if (existing) preferences.channels.map { if (it.id == updated.id) updated else it }
            else preferences.channels + updated
            onChange(preferences.copy(channels = entries, activeId = updated.id))
            editing = null
            pickerOpen = false
        }
    }

    if (manualOpen) {
        var model by remember(browsedId, browsedConfig) { mutableStateOf(effectiveAiModel(browsedConfig)) }
        val stacked = stackAiDialogActions()
        AppAlertDialog(
            onDismissRequest = { manualOpen = false },
            title = { Text(stringResource(R.string.ai_chat_model_manual)) },
            text = {
                AppOutlinedTextField(model, { model = it.filterNot(Char::isISOControl).take(160) },
                    Modifier.fillMaxWidth().testTag("ai-chat-model-input"), singleLine = true,
                    label = { Text(stringResource(R.string.ai_chat_model_id)) })
            },
            stackActions = stacked,
            confirmButton = {
                AppDialogPrimaryButton(
                    onClick = { selectModel(model.trim()) },
                    modifier = Modifier.aiDialogAction(stacked),
                    enabled = model.isNotBlank(),
                    adaptiveHeight = true,
                ) {
                    Text(stringResource(R.string.settings_save))
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(
                    onClick = { manualOpen = false },
                    modifier = Modifier.aiDialogAction(stacked),
                    adaptiveHeight = true,
                ) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

internal sealed interface AiModelListState {
    data object Idle : AiModelListState
    data object Loading : AiModelListState
    data class Loaded(val models: List<AiAvailableModel>) : AiModelListState
    data class Failed(val error: Throwable) : AiModelListState
}

@Composable
internal fun rememberAiModelList(
    client: AiScheduleImportClient,
    config: AiImportConfig,
    debounceMillis: Long = 0,
): Pair<AiModelListState, () -> Unit> {
    val normalizedTimeout = com.x500x.cursimple.core.data.coerceAiImportTimeoutSeconds(config.timeoutSeconds)
    val credentials = remember(config.apiUrl, config.apiKey, normalizedTimeout) {
        config.copy(
            apiUrl = config.apiUrl.trim(),
            apiKey = config.apiKey.trim(),
            model = "",
            timeoutSeconds = normalizedTimeout,
        )
    }
    val configured = remember(credentials) { credentials.isComplete }
    var attempt by remember(client, credentials) { mutableIntStateOf(0) }
    var state by remember(client, credentials, attempt) {
        mutableStateOf<AiModelListState>(if (configured) AiModelListState.Loading else AiModelListState.Idle)
    }
    LaunchedEffect(client, credentials, attempt) {
        if (!configured) return@LaunchedEffect
        if (attempt == 0) delay(debounceMillis)
        state = try {
            AiModelListState.Loaded(client.listModels(credentials))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AiModelListState.Failed(failure)
        }
    }
    return state to { attempt++ }
}

@Composable
private fun AiChatChannelModelSheet(
    defaultName: String,
    channels: List<AiChatChannel>,
    selectedId: String?,
    config: AiImportConfig,
    client: AiScheduleImportClient,
    onBrowseChannel: (String?) -> Unit,
    onChooseModel: (String) -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onManual: () -> Unit,
) {
    val (state, retry) = rememberAiModelList(client, config)
    val selected = if (config.isComplete) effectiveAiModel(config) else ""
    AiModelPicker(
        state = state, selectedModel = selected, onChoose = onChooseModel, onClose = onClose,
        onRetry = retry, channelId = selectedId,
        channels = {
            val labels = listOf(null to defaultName) + channels.map { it.id to it.name }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    labels.forEach { (id, label) ->
                        val selectedChannel = selectedId == id
                        val requester = remember { BringIntoViewRequester() }
                        LaunchedEffect(selectedChannel) {
                            if (selectedChannel) requester.bringIntoView()
                        }
                        FilterChip(
                            selected = selectedChannel, onClick = { onBrowseChannel(id) },
                            modifier = Modifier.bringIntoViewRequester(requester).minimumInteractiveComponentSize()
                                .heightIn(min = 36.dp).testTag("ai-channel-${id ?: "default"}"),
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer),
                            label = {
                                Text(label, Modifier.widthIn(max = 184.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                        )
                    }
                }
                if (channels.size < 12) {
                    AppCircleIconButton(onClick = onAdd, modifier = Modifier.testTag("ai-chat-add-channel")) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.ai_chat_channel_new))
                    }
                }
            }
        },
        actions = {
            if (config.isComplete) {
                AppOutlinedButton(onClick = onManual, contentPadding = PaddingValues(8.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("ai-chat-model-manual")) {
                    Text(stringResource(R.string.ai_chat_model_manual), textAlign = TextAlign.Center)
                }
            }
            FilledTonalButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("ai-channel-settings")) {
                if (LocalDensity.current.fontScale <= 1.15f) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (config.isComplete) R.string.ai_chat_settings_test else R.string.ie_go_configure),
                    textAlign = TextAlign.Center)
            }
        },
    )
}

private fun AiAvailableModel.matchesSearch(term: String) = term.isEmpty() || name.contains(term, true) ||
    id.contains(term, true) || provider?.contains(term, true) == true

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiBottomSheet(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val maxHeight = with(LocalDensity.current) { windowHeight.toDp() * 0.80f }
    AppModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        Column(Modifier.heightIn(max = maxHeight), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiModelPicker(
    state: AiModelListState,
    selectedModel: String,
    onChoose: (String) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    channelId: String? = null,
    channels: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val models = (state as? AiModelListState.Loaded)?.models.orEmpty()
    val draft = channels == null
    val searchable = state is AiModelListState.Loaded && (draft || models.size >= 5)
    var query by remember(channelId, state) { mutableStateOf("") }
    val term = query.trim()
    val groups = remember(models, term, selectedModel) {
        models.filter { it.id != selectedModel && it.matchesSearch(term) }.groupBy(AiAvailableModel::provider)
    }
    val current = remember(models, selectedModel, draft) {
        models.find { it.id == selectedModel } ?: selectedModel.takeIf { !draft && it.isNotBlank() }
            ?.let { AiAvailableModel(it, it, null) }
    }
    val showSelected = current != null && current.matchesSearch(term)
    val listState = rememberLazyListState()
    LaunchedEffect(channelId, query) { listState.scrollToItem(0) }
    val tag = if (draft) "ai-draft-model-sheet" else "ai-chat-channel-model-sheet"
    AiBottomSheet(onClose, Modifier.testTag(tag)) {
        val focus = LocalFocusManager.current
        val context = LocalContext.current
        val typing = WindowInsets.isImeVisible && searchable
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AiSheetTitle(stringResource(R.string.ai_chat_models_choose), onClose)
            if (!typing) {
                channels?.invoke()
            }
            if (searchable) {
                AppOutlinedTextField(query, { query = it.take(160) }, Modifier.fillMaxWidth().testTag("ai-model-search"),
                    singleLine = true, placeholder = { Text(stringResource(R.string.ai_chat_model_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (query.isBlank()) null else ({
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.ai_chat_clear_search))
                        }
                    }),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
            }
            if (state is AiModelListState.Loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ai-model-list-loading"))
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false)
                    .heightIn(min = if (searchable) 60.dp * models.size.coerceIn(2, 6) else 0.dp)
                    .testTag(if (draft) "ai-draft-model-list" else "ai-channel-model-list"),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                when (state) {
                    AiModelListState.Idle -> item {
                        Text(stringResource(R.string.ai_chat_channel_unconfigured), style = MaterialTheme.typography.bodyMedium)
                    }
                    AiModelListState.Loading -> item {
                        Text(stringResource(R.string.ai_chat_models_loading), style = MaterialTheme.typography.bodyMedium)
                    }
                    is AiModelListState.Failed -> item {
                        AiChatErrorNotice(context.aiImportErrorText(state.error) ?: stringResource(R.string.ai_chat_models_unavailable),
                            state.error as? AiUpstreamException, onRetry = onRetry)
                    }
                    is AiModelListState.Loaded -> {
                        if (models.isEmpty()) {
                            item {
                                Text(stringResource(R.string.ai_chat_models_unavailable), style = MaterialTheme.typography.bodyMedium)
                                AppOutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.ai_chat_retry))
                                }

                            }
                        }
                    }
                }
                if (showSelected) {
                    item(key = "model-${current.id}") {
                        AiModelRow(current, selected = true, onClick = { focus.clearFocus(); onChoose(current.id) })
                    }
                }
                if (!showSelected && groups.isEmpty() && query.isNotBlank()) {
                    item {
                        Text(stringResource(R.string.ai_chat_models_no_match), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                groups.forEach { (provider, rows) ->
                    if (!provider.isNullOrBlank() && groups.size > 1) {
                        item(key = "provider-$provider") {
                            Text(provider, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        }
                    }
                    items(rows, key = { "model-${it.id}" }) { model ->
                        AiModelRow(model, selected = false, onClick = { focus.clearFocus(); onChoose(model.id) })
                    }
                }
            }
            if (actions != null && !typing) {
                HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), content = actions)
            }
        }
    }
}

@Composable
internal fun AiSheetTitle(title: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        AppCircleIconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, stringResource(R.string.settings_close))
        }
    }
}

@Composable
private fun AiModelRow(model: AiAvailableModel, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    Surface(
        selected = selected,
        onClick = { haptics.click(); onClick() },
        modifier = Modifier.fillMaxWidth().testTag("ai-model-${model.id}"),
        shape = MaterialTheme.shapes.large,
        color = if (selected) colors.primaryContainer.copy(alpha = 0.64f) else colors.surface,
        contentColor = colors.onSurface,
    ) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val style = if (model.name.length > 28) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
                Text(model.name, style = style, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                if (model.name != model.id) Text(model.id, style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.78f))
            }
            if (selected) Icon(Icons.Rounded.Check, null, tint = colors.primary, modifier = Modifier.size(22.dp))
        }
    }
}

internal fun effectiveAiModel(config: AiImportConfig): String =
    config.model.trim().ifBlank { aiEndpointOrNull(config.apiUrl)?.let(AiImportPreset::forEndpoint)?.model ?: AiImportPreset.OpenAi.model }
