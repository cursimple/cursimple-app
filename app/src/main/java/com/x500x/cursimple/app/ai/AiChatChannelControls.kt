package com.x500x.cursimple.app.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.appItemMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    val defaultConfig = settingsConfig.copy(model = preferences.defaultModel?.takeIf {
        preferences.defaultEndpoint == aiEndpointOrNull(settingsConfig.apiUrl)?.toString()
    } ?: settingsConfig.model)
    val browsedConfig = browsedChannel?.config ?: defaultConfig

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
        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 34.dp).pressFeedback(triggerSource).testTag("ai-chat-channel-model"),
        interactionSource = triggerSource,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Memory, null, Modifier.size(16.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(if (activeConfig.isComplete) effectiveAiModel(activeConfig) else activeName,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                if (activeConfig.isComplete) {
                    Text(activeName, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.72f))
                }
            }
            Icon(Icons.Rounded.ExpandMore, stringResource(R.string.ai_chat_channel_model_title),
                Modifier.size(16.dp).rotate(arrowRotation))
        }
    }

    if (pickerOpen) {
        AiChatChannelModelSheet(
            defaultName = defaultName, defaultConfig = defaultConfig, channels = preferences.channels,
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
        AiChatChannelEditor(draft, existing, client = client, onClose = { editing = null }, onSave = { updated ->
            val entries = if (existing) preferences.channels.map { if (it.id == updated.id) updated else it }
            else preferences.channels + updated
            onChange(preferences.copy(channels = entries, activeId = updated.id))
            editing = null
            pickerOpen = false
        }, onDelete = {
            onChange(preferences.copy(channels = preferences.channels.filterNot { it.id == draft.id },
                activeId = preferences.activeId.takeUnless { it == draft.id }))
            editing = null
            pickerOpen = false
        })
    }

    if (manualOpen) {
        var model by remember(browsedId, browsedConfig) { mutableStateOf(effectiveAiModel(browsedConfig)) }
        AppAlertDialog(
            onDismissRequest = { manualOpen = false },
            title = { Text(stringResource(R.string.ai_chat_model_manual)) },
            text = {
                AppOutlinedTextField(model, { model = it.filterNot(Char::isISOControl).take(160) },
                    Modifier.fillMaxWidth().testTag("ai-chat-model-input"), singleLine = true,
                    label = { Text(stringResource(R.string.ai_chat_model_id)) })
            },
            confirmButton = { AppDialogPrimaryButton(onClick = { selectModel(model.trim()) }, enabled = model.isNotBlank()) {
                Text(stringResource(R.string.settings_save))
            } },
            dismissButton = { AppDialogSecondaryButton(onClick = { manualOpen = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

private sealed interface AiModelListState {
    data object Idle : AiModelListState
    data object Loading : AiModelListState
    data class Loaded(val models: List<AiAvailableModel>) : AiModelListState
    data class Failed(val error: Throwable) : AiModelListState
}

@Composable
private fun rememberAiModelList(
    client: AiScheduleImportClient,
    config: AiImportConfig,
    debounceMillis: Long = 0,
): Pair<AiModelListState, () -> Unit> {
    val credentials = config.copy(apiUrl = config.apiUrl.trim(), apiKey = config.apiKey.trim(), model = "")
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
internal fun AiModelDraftField(
    config: AiImportConfig,
    client: AiScheduleImportClient,
    onModelChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: (@Composable () -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    val (state, retry) = rememberAiModelList(client, config, debounceMillis = 550)
    var picking by remember(config.apiUrl, config.apiKey) { mutableStateOf(false) }
    AppOutlinedTextField(
        value = config.model,
        onValueChange = onModelChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.settings_ai_import_model_label)) },
        supportingText = supportingText,
    )
    when (state) {
        AiModelListState.Idle -> Unit
        AiModelListState.Loading -> Row(
            Modifier.fillMaxWidth().testTag("ai-draft-model-loading"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.ai_chat_models_loading), style = MaterialTheme.typography.bodySmall)
        }
        is AiModelListState.Loaded, is AiModelListState.Failed -> {
            val models = (state as? AiModelListState.Loaded)?.models.orEmpty()
            if (models.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val status = if (state is AiModelListState.Failed) R.string.ai_chat_models_failed
                    else R.string.ai_chat_models_unavailable
                    Text(stringResource(status), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AppOutlinedButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp).testTag("ai-draft-model-retry")) {
                        Text(stringResource(R.string.ai_chat_retry))
                    }
                }
            } else {
                AppOutlinedButton(
                    onClick = { focus.clearFocus(); picking = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-draft-model-picker"),
                ) {
                    Text(stringResource(R.string.ai_chat_models_choose))
                }
                if (picking) AiDraftModelPicker(models, config.model.trim(), onClose = { picking = false }, onChoose = {
                    onModelChange(it)
                    picking = false
                })
            }
        }
    }
}

@Composable
private fun AiDraftModelPicker(
    models: List<AiAvailableModel>,
    selectedModel: String,
    onClose: () -> Unit,
    onChoose: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val groups = rememberAiModelGroups(models, query)
    AppAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.safeDrawingPadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(stringResource(R.string.ai_chat_models_choose)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiModelSearch(query, { query = it })
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp).testTag("ai-draft-model-list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                    aiModelItems(groups, selectedModel, onChoose)
                }
            }
        },
        confirmButton = { AppDialogSecondaryButton(onClick = onClose) { Text(stringResource(R.string.settings_close)) } },
    )
}

@Composable
private fun AiModelSearch(query: String, onChange: (String) -> Unit) {
    AppOutlinedTextField(query, { onChange(it.take(160)) }, Modifier.fillMaxWidth().testTag("ai-model-search"),
        singleLine = true, label = { Text(stringResource(R.string.ai_chat_model_search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) })
}

@Composable
private fun rememberAiModelGroups(models: List<AiAvailableModel>, query: String): Map<String?, List<AiAvailableModel>> =
    remember(models, query) {
        val term = query.trim()
        val matching = if (term.isEmpty()) models else models.filter { model ->
            model.name.contains(term, ignoreCase = true) || model.id.contains(term, ignoreCase = true) ||
                model.provider?.contains(term, ignoreCase = true) == true
        }
        matching.groupBy(AiAvailableModel::provider)
    }

private fun LazyListScope.aiModelItems(
    groups: Map<String?, List<AiAvailableModel>>,
    selectedModel: String,
    onChoose: (String) -> Unit,
) {
    if (groups.isEmpty()) item {
        Text(stringResource(R.string.ai_chat_models_no_match), style = MaterialTheme.typography.bodyMedium)
    }
    groups.forEach { (provider, rows) ->
        if (!provider.isNullOrBlank()) item(key = "provider-$provider") {
            Text(provider, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(rows, key = { "model-${it.id}" }) { model ->
            AiModelRow(model, model.id == selectedModel, modifier = appItemMotion(), onClick = { onChoose(model.id) })
        }
    }
}

internal sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Testing : AiConnectionTestState
    data class Success(val result: AiConnectionTestResult) : AiConnectionTestState
    data class Failed(val error: Throwable) : AiConnectionTestState
}

@Composable
internal fun AiConnectionTestStatus(
    state: AiConnectionTestState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    when (state) {
        AiConnectionTestState.Idle -> Unit
        AiConnectionTestState.Testing -> Row(
            modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("ai-connection-testing"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                text = stringResource(R.string.ai_chat_connection_testing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        is AiConnectionTestState.Success -> Surface(
            modifier = modifier.fillMaxWidth().testTag("ai-connection-success"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = stringResource(R.string.ai_chat_connection_ok, state.result.elapsedMs, state.result.model),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        is AiConnectionTestState.Failed -> AiChatErrorNotice(
            summary = context.aiImportErrorText(state.error) ?: stringResource(R.string.ai_chat_models_unavailable),
            upstream = state.error as? AiUpstreamException,
            onRetry = onRetry,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AiChatChannelModelSheet(
    defaultName: String,
    defaultConfig: AiImportConfig,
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
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    val scope = rememberCoroutineScope()
    val (state, retry) = rememberAiModelList(client, config)
    var testState by remember(selectedId, config) { mutableStateOf<AiConnectionTestState>(AiConnectionTestState.Idle) }
    var query by remember(selectedId, config) { mutableStateOf("") }
    val selectedModel = effectiveAiModel(config)
    fun runConnectionTest() {
        if (!config.isComplete || testState is AiConnectionTestState.Testing) return
        val testConfig = config.copy(model = selectedModel)
        testState = AiConnectionTestState.Testing
        scope.launch {
            testState = try {
                AiConnectionTestState.Success(client.testConnection(testConfig))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AiConnectionTestState.Failed(failure)
            }
        }
    }
    val groups = rememberAiModelGroups((state as? AiModelListState.Loaded)?.models.orEmpty(), query)
    AppModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("ai-chat-channel-model-sheet"),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val contentWidth = (maxWidth - 32.dp).coerceAtLeast(1.dp)
            val columns = if (contentWidth >= 360.dp) 5 else 4
            val tileWidth = (contentWidth - 8.dp * (columns - 1)) / columns
            val sheetHeight = maxHeight * 0.9f
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = sheetHeight).imePadding().testTag("ai-channel-model-list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ai_chat_channel_model_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        AppCircleIconButton(onClick = { haptics.click(); onClose() }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.settings_close))
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.ai_chat_channels_section), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (config.isComplete) {
                            TextButton(
                                onClick = { haptics.click(); runConnectionTest() },
                                enabled = testState !is AiConnectionTestState.Testing,
                                modifier = Modifier.heightIn(min = 40.dp).testTag("ai-channel-test-connection"),
                            ) {
                                Text(stringResource(R.string.settings_test_connection))
                            }
                        }
                        AppCircleIconButton(onClick = { haptics.click(); onEdit() }) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.ai_chat_channel_edit))
                        }
                    }
                    AiConnectionTestStatus(
                        state = testState,
                        onRetry = ::runConnectionTest,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                    )
                    FlowRow(Modifier.fillMaxWidth().selectableGroup().padding(top = 4.dp), maxItemsInEachRow = columns,
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiChannelTile(defaultName, defaultConfig.apiUrl, selectedId == null, Modifier.width(tileWidth).testTag("ai-channel-default")) {
                            onBrowseChannel(null)
                        }
                        channels.forEach { channel ->
                            AiChannelTile(channel.name, channel.config.apiUrl, selectedId == channel.id,
                                Modifier.width(tileWidth).testTag("ai-channel-${channel.id}")) { onBrowseChannel(channel.id) }
                        }
                        if (channels.size < 12) {
                            val addLabel = stringResource(R.string.ai_chat_channel_new)
                            Surface(onClick = { haptics.click(); onAdd() },
                                modifier = Modifier.width(tileWidth).heightIn(min = 76.dp).testTag("ai-chat-add-channel"),
                                shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                Column(Modifier.padding(horizontal = 3.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = addLabel, tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.ai_chat_channel_add_short), maxLines = 1, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 12.dp))
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ai_chat_models_section), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (config.isComplete) TextButton(onClick = { haptics.click(); onManual() },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ai-chat-model-manual")) {
                            Text(stringResource(R.string.ai_chat_model_manual))
                        }
                    }
                }
                when (val current = state) {
                    AiModelListState.Idle -> item {
                        Text(stringResource(R.string.ai_chat_channel_unconfigured), style = MaterialTheme.typography.bodyMedium)
                        AppOutlinedButton(onClick = onEdit, modifier = Modifier.padding(top = 8.dp)) {
                            Text(stringResource(R.string.ie_go_configure))
                        }
                    }
                    AiModelListState.Loading -> item {
                        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("ai-model-list-loading"))
                    }
                    is AiModelListState.Failed -> item {
                        AiChatErrorNotice(context.aiImportErrorText(current.error) ?: stringResource(R.string.ai_chat_models_unavailable),
                            current.error as? AiUpstreamException, onRetry = retry)
                    }
                    is AiModelListState.Loaded -> {
                        if (current.models.size >= 5 || query.isNotEmpty()) item {
                            AiModelSearch(query, { query = it })
                        }
                        if (current.models.isEmpty()) item {
                            Text(stringResource(R.string.ai_chat_models_unavailable), style = MaterialTheme.typography.bodyMedium)
                        } else aiModelItems(groups, selectedModel, onChooseModel)
                    }
                }
                val loaded = state as? AiModelListState.Loaded
                if (config.isComplete && query.isBlank() && loaded?.models?.none { it.id == selectedModel } != false &&
                    state !is AiModelListState.Loading
                ) {
                    item {
                        AiModelRow(AiAvailableModel(selectedModel, selectedModel, null), true, modifier = appItemMotion(),
                            onClick = { onChooseModel(selectedModel) })
                    }
                }
            }
        }
    }
}

@Composable
private fun AiChannelTile(label: String, endpoint: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surface,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "channelTileColor",
    )
    val border by animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.5f) else colors.outlineVariant,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "channelTileBorder",
    )
    val preset = remember(endpoint) { aiEndpointOrNull(endpoint)?.let(AiImportPreset::forEndpoint) }
    val icon = when (preset) {
        AiImportPreset.OpenAi -> Icons.Rounded.Memory
        AiImportPreset.DeepSeek, AiImportPreset.Qwen, AiImportPreset.Zhipu -> Icons.Rounded.Cloud
        null -> Icons.Rounded.Dns
    }
    Surface(modifier.heightIn(min = 76.dp).pressFeedback(interaction), shape = MaterialTheme.shapes.medium,
        color = container, border = BorderStroke(1.dp, border)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = { haptics.click(); onClick() },
            ),
        ) {
            Column(
                Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) colors.primary else colors.onSurfaceVariant)
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp),
                enter = if (motionEnabled) fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.7f) else EnterTransition.None,
                exit = if (motionEnabled) fadeOut(tween(100)) + scaleOut(tween(140), targetScale = 0.7f) else ExitTransition.None,
            ) { Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = colors.primary) }
        }
    }
}

@Composable
private fun AiModelRow(model: AiAvailableModel, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surface,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "modelRowColor",
    )
    val border by animateColorAsState(
        if (selected) colors.primary.copy(alpha = 0.48f) else colors.outlineVariant,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "modelRowBorder",
    )
    Surface(shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth().pressFeedback(interaction),
        color = container, border = BorderStroke(1.dp, border)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(
            selected = selected,
            interactionSource = interaction,
            indication = LocalIndication.current,
            role = Role.RadioButton,
            onClick = { haptics.click(); onClick() },
        ).testTag("ai-model-${model.id}").padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Memory, null, tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(model.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (model.name != model.id) Text(model.id, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            AnimatedVisibility(
                visible = selected,
                enter = if (motionEnabled) fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.7f) else EnterTransition.None,
                exit = if (motionEnabled) fadeOut(tween(100)) + scaleOut(tween(140), targetScale = 0.7f) else ExitTransition.None,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary)
            }
        }
    }
}

@Composable
private fun AiChatChannelEditor(
    channel: AiChatChannel,
    existing: Boolean,
    client: AiScheduleImportClient,
    onClose: () -> Unit,
    onSave: (AiChatChannel) -> Unit,
    onDelete: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember(channel.id) { mutableStateOf(channel.name) }
    var url by remember(channel.id) { mutableStateOf(channel.config.apiUrl) }
    var apiKey by remember(channel.id) { mutableStateOf(channel.config.apiKey) }
    var model by remember(channel.id) { mutableStateOf(channel.config.model) }
    var presetsOpen by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val draftConfig = channel.config.copy(apiUrl = url, apiKey = apiKey, model = model)
    var testState by remember(channel.id, draftConfig) { mutableStateOf<AiConnectionTestState>(AiConnectionTestState.Idle) }
    val endpoint = remember(url) { aiEndpointOrNull(url) }
    fun changeUrl(value: String) {
        if (endpoint?.let(AiEndpointOrigin::from) != aiEndpointOrNull(value)?.let(AiEndpointOrigin::from)) {
            apiKey = ""
            model = ""
        }
        url = value
    }
    fun runTest() {
        if (endpoint == null || apiKey.isBlank() || testState is AiConnectionTestState.Testing) return
        val probeConfig = channel.config.copy(apiUrl = url.trim(), apiKey = apiKey.trim(), model = model.trim())
        testState = AiConnectionTestState.Testing
        scope.launch {
            testState = try {
                AiConnectionTestState.Success(client.testConnection(probeConfig))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AiConnectionTestState.Failed(failure)
            }
        }
    }
    AppAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.safeDrawingPadding(),
        properties = DialogProperties(decorFitsSystemWindows = false),
        title = { Text(stringResource(if (existing) R.string.ai_chat_channel_edit else R.string.ai_chat_channel_new)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.layout.Box {
                    AppOutlinedButton(onClick = { presetsOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_ai_provider))
                    }
                    DropdownMenu(presetsOpen, { presetsOpen = false }) {
                        AiImportPreset.entries.forEach { preset ->
                            val label = stringResource(preset.labelRes)
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                if (name.isBlank()) name = label
                                changeUrl(preset.endpoint)
                                model = preset.model
                                presetsOpen = false
                            })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.settings_ai_provider_custom)) },
                            onClick = { presetsOpen = false })
                    }
                }
                AppOutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth().testTag("ai-channel-name"),
                    singleLine = true, label = { Text(stringResource(R.string.ai_chat_channel_name)) })
                AppOutlinedTextField(url, { changeUrl(it.filterNot(Char::isISOControl).take(1000)) },
                    Modifier.fillMaxWidth().testTag("ai-channel-url"), singleLine = true,
                    isError = url.isNotBlank() && endpoint == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    label = { Text(stringResource(R.string.settings_ai_import_api_url_label)) })
                AppOutlinedTextField(apiKey, { apiKey = it.filterNot(Char::isISOControl).take(2048) },
                    Modifier.fillMaxWidth().testTag("ai-channel-key"), enabled = endpoint != null, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    label = { Text(stringResource(R.string.settings_ai_import_key_label)) })
                AiModelDraftField(
                    config = draftConfig,
                    client = client,
                    onModelChange = { model = it.filterNot(Char::isISOControl).take(160) },
                    modifier = Modifier.testTag("ai-channel-model"),
                )
                AppOutlinedButton(
                    onClick = ::runTest,
                    enabled = endpoint != null && apiKey.isNotBlank() && testState !is AiConnectionTestState.Testing,
                    modifier = Modifier.fillMaxWidth().testTag("ai-channel-editor-test"),
                ) {
                    Text(stringResource(R.string.settings_test_connection))
                }
                AiConnectionTestStatus(state = testState, onRetry = ::runTest)
                if (existing) AppOutlinedButton(onClick = { confirmingDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ai_chat_channel_remove))
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(enabled = name.isNotBlank() && endpoint != null && apiKey.isNotBlank(), onClick = {
                onSave(channel.copy(name = name.trim(), config = channel.config.copy(apiUrl = url.trim(), apiKey = apiKey.trim(), model = model.trim())))
            }) { Text(stringResource(R.string.settings_save)) }
        },
        dismissButton = { AppDialogSecondaryButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } },
    )
    if (confirmingDelete) {
        AppAlertDialog(onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.ai_chat_channel_remove)) },
            text = { Text(channel.name) },
            confirmButton = { AppDialogPrimaryButton(onClick = onDelete) { Text(stringResource(R.string.ai_chat_channel_remove)) } },
            dismissButton = { AppDialogSecondaryButton(onClick = { confirmingDelete = false }) { Text(stringResource(android.R.string.cancel)) } })
    }
}

internal fun effectiveAiModel(config: AiImportConfig): String =
    config.model.trim().ifBlank { aiEndpointOrNull(config.apiUrl)?.let(AiImportPreset::forEndpoint)?.model ?: AiImportPreset.OpenAi.model }
