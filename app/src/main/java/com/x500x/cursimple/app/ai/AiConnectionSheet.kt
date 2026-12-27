package com.x500x.cursimple.app.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.SettingsRadioRow
import com.x500x.cursimple.core.data.DEFAULT_AI_IMPORT_TIMEOUT_SECONDS
import com.x500x.cursimple.core.data.MAX_AI_IMPORT_TIMEOUT_SECONDS
import com.x500x.cursimple.core.data.MIN_AI_IMPORT_TIMEOUT_SECONDS
import com.x500x.cursimple.core.data.coerceAiImportTimeoutSeconds
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import kotlinx.coroutines.CancellationException

private sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Testing : AiConnectionTestState
    data class Success(val result: AiConnectionTestResult) : AiConnectionTestState
    data class Failed(val error: Throwable) : AiConnectionTestState
}

@Composable
internal fun AiConnectionSheet(
    config: AiImportConfig,
    client: AiScheduleImportClient,
    onClose: () -> Unit,
    channelName: String? = null,
    onDelete: (() -> Unit)? = null,
    saving: Boolean = false,
    onSave: (String, AiImportConfig) -> Unit,
) {
    val customChannel = channelName != null
    val title = when {
        !customChannel -> R.string.settings_ai_import_panel_title
        onDelete == null -> R.string.ai_chat_channel_new
        else -> R.string.ai_chat_channel_edit
    }
    val default = AiImportPreset.default.takeIf {
        !customChannel && config.apiUrl.isBlank() && config.apiKey.isBlank() && config.model.isBlank()
    }
    val colors = MaterialTheme.colorScheme
    val prefix = if (customChannel) "ai-channel" else "ai-settings"
    var name by rememberSaveable { mutableStateOf(channelName.orEmpty()) }
    // Restore the address and credential as a pair, never through a saved instance bundle.
    var url by remember { mutableStateOf(default?.endpoint ?: config.apiUrl) }
    var apiKey by remember { mutableStateOf(config.apiKey) }
    var model by rememberSaveable { mutableStateOf(default?.model ?: config.model) }
    var timeout by rememberSaveable { mutableStateOf(config.timeoutSeconds.toString()) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var choosingPreset by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val endpoint = remember(url) { aiEndpointOrNull(url) }
    val preset = remember(endpoint) { endpoint?.let(AiImportPreset::forEndpoint) }
    val invalidAddress = url.isNotBlank() && endpoint == null
    val seconds = coerceAiImportTimeoutSeconds(timeout.toIntOrNull() ?: DEFAULT_AI_IMPORT_TIMEOUT_SECONDS)
    val draft = AiImportConfig(url.trim(), apiKey.trim(), model.trim(), seconds)
    val ready = draft.isComplete
    var test by remember(draft) { mutableStateOf<AiConnectionTestState>(AiConnectionTestState.Idle) }
    val testing = test is AiConnectionTestState.Testing
    LaunchedEffect(draft, testing) {
        if (!testing) return@LaunchedEffect
        test = try {
            AiConnectionTestState.Success(client.testConnection(draft))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AiConnectionTestState.Failed(failure)
        }
    }
    fun changeAddress(value: String) {
        if (endpoint == null || endpoint.let(AiEndpointOrigin::from) != aiEndpointOrNull(value)?.let(AiEndpointOrigin::from)) {
            apiKey = ""
            model = ""
        }
        url = value
    }
    val (catalog, retry) = rememberAiModelList(client, draft, debounceMillis = 550)
    var picking by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    if (picking) {
        AiModelPicker(catalog, draft.model, onChoose = { model = it; picking = false },
            onClose = { picking = false }, onRetry = retry)
        return
    }
    AiBottomSheet(onClose) {
        val focus = LocalFocusManager.current
        LaunchedEffect(test) {
            if (test !is AiConnectionTestState.Idle) scroll.scrollTo(scroll.maxValue)
        }
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            AiSheetTitle(stringResource(title), onClose)
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(onClick = { focus.clearFocus(); choosingPreset = true }, shape = MaterialTheme.shapes.large,
                    color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.settings_ai_provider), style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant)
                            Text(stringResource(preset?.labelRes ?: R.string.settings_ai_provider_custom),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        Icon(Icons.Rounded.ExpandMore, null)
                    }
                }
                if (customChannel) AppOutlinedTextField(name, { name = it.take(60) },
                    Modifier.fillMaxWidth().testTag("ai-channel-name"), singleLine = true,
                    label = { Text(stringResource(R.string.ai_chat_channel_name)) })
                AppOutlinedTextField(
                    value = url, onValueChange = { changeAddress(it.filterNot(Char::isISOControl).take(1000)) },
                    modifier = Modifier.fillMaxWidth().testTag("$prefix-url"),
                    maxLines = 3, isError = invalidAddress,
                    label = { Text(stringResource(R.string.settings_ai_import_api_url_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    placeholder = { Text("https://api.example.com/v1") },
                    supportingText = when {
                        invalidAddress -> ({ Text(stringResource(R.string.settings_ai_address_invalid)) })
                        preset == null -> ({ Text(stringResource(R.string.settings_ai_import_url_hint)) })
                        else -> null
                    },
                )
                AppOutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it.filterNot(Char::isISOControl).take(2048) },
                    modifier = Modifier.fillMaxWidth().testTag("$prefix-key"), enabled = endpoint != null,
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    label = { Text(stringResource(R.string.settings_ai_import_key_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                )
                AiModelDraftField(
                    model = model,
                    onChange = { model = it.filterNot(Char::isISOControl).take(160) },
                    modifier = Modifier.fillMaxWidth().testTag("$prefix-model"),
                    state = catalog, retry = retry, onPick = { focus.clearFocus(); picking = true },
                )
                Surface(onClick = { focus.clearFocus(); advanced = !advanced }, shape = MaterialTheme.shapes.medium,
                    color = colors.surface, modifier = Modifier.fillMaxWidth().testTag("ai-connection-advanced")) {
                    Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.Tune, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.ai_chat_connection_options), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        if (!advanced) Text(stringResource(R.string.ai_chat_timeout_value, seconds),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Icon(if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                }
                if (advanced) AppOutlinedTextField(
                    value = timeout, onValueChange = { timeout = it.filter(Char::isDigit).take(3) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.settings_ai_import_timeout_label)) },
                    supportingText = { Text(stringResource(R.string.settings_ai_import_timeout_hint,
                        MIN_AI_IMPORT_TIMEOUT_SECONDS, MAX_AI_IMPORT_TIMEOUT_SECONDS, DEFAULT_AI_IMPORT_TIMEOUT_SECONDS)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                )
                if (advanced && onDelete != null) {
                    AppOutlinedButton(onClick = { confirmingDelete = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.error),
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ai_chat_channel_remove))
                    }
                }
                AiConnectionTestStatus(test, draft)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AppOutlinedButton(
                    onClick = { focus.clearFocus(); test = AiConnectionTestState.Testing },
                    enabled = ready && !testing && !saving,
                    contentPadding = PaddingValues(8.dp),
                    modifier = Modifier.weight(1.25f).fillMaxHeight().heightIn(min = 48.dp)
                        .testTag(if (customChannel) "ai-channel-editor-test" else "ai-settings-test-connection"),
                ) {
                    Text(stringResource(if (test is AiConnectionTestState.Failed) R.string.ai_chat_retry
                        else R.string.settings_test_connection), textAlign = TextAlign.Center)
                }
                Button(
                    enabled = !saving && !invalidAddress && (!customChannel || (ready && name.isNotBlank())),
                    onClick = { focus.clearFocus(); onSave(name.trim(), draft) },
                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.settings_save)) }
            }
        }
    }
    if (choosingPreset) AiProviderDialog(preset, onClose = { choosingPreset = false }) { option, label ->
        if (customChannel && name.isBlank() && option != null) name = label
        if (option != null || preset != null) {
            changeAddress(option?.endpoint.orEmpty())
            model = option?.model.orEmpty()
        }
        choosingPreset = false
    }
    if (confirmingDelete && onDelete != null) {
        val stacked = stackAiDialogActions()
        AppAlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.ai_chat_channel_remove)) },
            text = { Text(channelName.orEmpty().ifBlank { name.trim() }) },
            stackActions = stacked,
            confirmButton = {
                AppDialogDangerButton(
                    onClick = onDelete,
                    modifier = Modifier.aiDialogAction(stacked),
                    adaptiveHeight = true,
                ) {
                    Text(stringResource(R.string.ai_chat_channel_remove))
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(
                    onClick = { confirmingDelete = false },
                    modifier = Modifier.aiDialogAction(stacked),
                    adaptiveHeight = true,
                ) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

}

@Composable
private fun AiConnectionTestStatus(state: AiConnectionTestState, config: AiImportConfig) {
    val colors = MaterialTheme.colorScheme
    when (state) {
        AiConnectionTestState.Idle -> Unit
        AiConnectionTestState.Testing -> Row(Modifier.fillMaxWidth().testTag("ai-connection-testing"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Column {
                Text(stringResource(R.string.ai_chat_connection_testing), style = MaterialTheme.typography.titleSmall)
                Text(effectiveAiModel(config), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        is AiConnectionTestState.Success -> Surface(Modifier.fillMaxWidth().testTag("ai-connection-success"),
            shape = MaterialTheme.shapes.large, color = colors.secondaryContainer) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.CheckCircle, null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.ai_chat_connection_ok, state.result.elapsedMs),
                        style = MaterialTheme.typography.titleSmall)
                    Text(state.result.model, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is AiConnectionTestState.Failed -> AiChatErrorNotice(
            summary = LocalContext.current.aiImportErrorText(state.error) ?: stringResource(R.string.ai_chat_failed),
            upstream = state.error as? AiUpstreamException,
        )
    }
}

@Composable
private fun AiModelDraftField(
    model: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    state: AiModelListState,
    retry: () -> Unit,
    onPick: () -> Unit,
) {
    val models = (state as? AiModelListState.Loaded)?.models.orEmpty()
    val hint = when {
        state is AiModelListState.Failed -> R.string.ai_chat_models_failed
        state is AiModelListState.Loaded && models.isEmpty() -> R.string.ai_chat_models_unavailable
        else -> R.string.settings_ai_model_needs_vision
    }
    AppOutlinedTextField(model, onChange, modifier, singleLine = true,
        label = { Text(stringResource(R.string.settings_ai_import_model_label)) },
        supportingText = { Text(stringResource(hint)) },
        trailingIcon = {
            when {
                state is AiModelListState.Idle -> Unit
                state is AiModelListState.Loading -> CircularProgressIndicator(
                    Modifier.size(20.dp).testTag("ai-draft-model-loading"), strokeWidth = 2.dp)
                models.isEmpty() -> IconButton(onClick = retry, modifier = Modifier.testTag("ai-draft-model-retry")) {
                    Icon(Icons.Rounded.Refresh, stringResource(R.string.ai_chat_retry))
                }
                else -> IconButton(onClick = onPick,
                    modifier = Modifier.testTag("ai-draft-model-picker")) {
                    Icon(Icons.Rounded.ExpandMore, stringResource(R.string.ai_chat_models_choose))
                }
            }
        },
    )
}

@Composable
private fun AiProviderDialog(
    preset: AiImportPreset?,
    onClose: () -> Unit,
    onChoose: (AiImportPreset?, String) -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.widthIn(max = 400.dp).testTag("ai-provider-dialog"),
        title = { Text(stringResource(R.string.settings_ai_provider)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiImportPreset.entries.forEach { option ->
                    val label = stringResource(option.labelRes)
                    SettingsRadioRow(label, subtitle = null, selected = option == preset,
                        onSelect = { onChoose(option, label) }, modifier = Modifier.heightIn(min = 48.dp))
                }
                SettingsRadioRow(title = stringResource(R.string.settings_ai_provider_custom),
                    subtitle = stringResource(R.string.settings_ai_provider_custom_hint), selected = preset == null,
                    onSelect = { onChoose(null, "") })
            }
        },
        confirmButton = {
            AppDialogSecondaryButton(onClick = onClose) { Text(stringResource(R.string.settings_close)) }
        },
    )
}
