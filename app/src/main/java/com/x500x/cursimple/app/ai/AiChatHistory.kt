package com.x500x.cursimple.app.ai

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun AiChatHistoryLoading(chats: AiChatSessions, onDismiss: () -> Unit, standalone: Boolean, navigationButton: @Composable () -> Unit) {
    if (standalone) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
            navigationButton()
            Box(Modifier.align(Alignment.Center)) {
                if (chats.failed) AiHistoryRetry(chats) else CircularProgressIndicator()
            }
        }
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Box(Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                if (chats.failed) AiHistoryRetry(chats) else CircularProgressIndicator()
            }
        }
    }
}

@Composable
internal fun AiHistoryRetry(chats: AiChatSessions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(when {
            chats.loading -> R.string.ai_history_load_failed
            chats.partiallyLoaded -> R.string.ai_history_partial
            else -> R.string.ai_history_save_failed
        }),
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        AppOutlinedButton(onClick = chats::retry) { Text(stringResource(R.string.ie_retry)) }
    }
}

private fun AiChatSession.matches(query: String): Boolean =
    query.isEmpty() || title.contains(query, true) || message.contains(query, true) || history.any { turn ->
        turn.prompt.contains(query, true) || turn.reply.contains(query, true) ||
            turn.question?.text?.contains(query, true) == true || turn.documentLabel?.contains(query, true) == true ||
            turn.courses.any { it.title.contains(query, true) }
    }

@Composable
internal fun AiChatHistory(chats: AiChatSessions) {
    var query by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<AiChatSession?>(null) }
    var deleting by remember { mutableStateOf<AiChatSession?>(null) }
    var clearing by remember { mutableStateOf(false) }
    val close = { chats.showingHistory = false }
    val entries by remember(chats) {
        derivedStateOf {
            chats.all.filterNot { it.empty }.sortedWith(
                compareByDescending<AiChatSession> { it.record.pinned }.thenByDescending { it.record.updated },
            )
        }
    }
    val results by remember(chats) {
        derivedStateOf {
            val term = query.trim()
            if (term.isEmpty()) entries else entries.filter { it.matches(term) }
        }
    }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AiChatDialogSystemBars()
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Column(Modifier.safeDrawingPadding().imePadding().wrapContentWidth().widthIn(max = 720.dp)
                .fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppCircleIconButton(close, Modifier.testTag("ai-history-back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back))
                    }
                    Text(stringResource(R.string.ai_history_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    AppCircleIconButton(chats::create, Modifier.testTag("ai-history-new")) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.ai_chat_new))
                    }
                    AppCircleIconButton({ clearing = true }, Modifier.testTag("ai-history-clear"), enabled = entries.isNotEmpty() || chats.partiallyLoaded,
                        contentColor = colors.error, borderColor = colors.error.copy(alpha = 0.45f)) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.ai_history_clear))
                    }
                }
                AppOutlinedTextField(query, { query = it.take(100) }, Modifier.fillMaxWidth().testTag("ai-history-search"),
                    singleLine = true, label = { Text(stringResource(R.string.ai_history_search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (query.isBlank()) null else ({
                        AppCircleIconButton({ query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.settings_search_clear)) }
                    }))
                if (chats.failed) AiHistoryRetry(chats)
                if (results.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(stringResource(if (entries.isEmpty()) R.string.ai_history_empty else R.string.settings_search_empty),
                            color = colors.onSurfaceVariant, modifier = Modifier.testTag("ai-history-empty"))
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).testTag("ai-history-list"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(results, key = { it.id }) { chat ->
                            HistoryRow(chat, chat === chats.active, { chats.open(chat) }, { renaming = chat }, { deleting = chat })
                        }
                    }
                }
            }
        }
    }
    val stacked = stackAiDialogActions()
    renaming?.let { chat ->
        var name by remember(chat) { mutableStateOf(chat.title) }
        val cancel = { renaming = null }
        AppAlertDialog(onDismissRequest = cancel, stackActions = stacked,
            title = { Text(stringResource(R.string.term_action_rename)) },
            text = {
                AppOutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth().testTag("ai-history-name"),
                    singleLine = true, label = { Text(stringResource(R.string.ai_history_name)) })
            },
            confirmButton = {
                AppDialogPrimaryButton({ chat.rename(name); cancel() }, Modifier.aiDialogAction(stacked).testTag("ai-history-save"),
                    enabled = name.isNotBlank()) { Text(stringResource(R.string.settings_save)) }
            },
            dismissButton = { AppDialogSecondaryButton(cancel, Modifier.aiDialogAction(stacked)) { Text(stringResource(android.R.string.cancel)) } })
    }
    if (deleting != null || clearing) {
        val cancel = { deleting = null; clearing = false }
        AppAlertDialog(onDismissRequest = cancel, stackActions = stacked, tone = AppDialogTone.Danger,
            title = { Text(stringResource(if (clearing) R.string.ai_history_clear else R.string.ai_history_delete)) },
            text = {
                val target = deleting?.title?.ifBlank { stringResource(R.string.ai_chat_new) }
                Text(if (target == null) stringResource(R.string.ai_history_clear_confirm)
                    else stringResource(R.string.ai_history_delete_confirm, target))
            },
            confirmButton = {
                AppDialogDangerButton({
                    chats.remove(deleting)
                    query = ""
                    cancel()
                }, Modifier.aiDialogAction(stacked).testTag("ai-history-confirm-delete")) {
                    Text(stringResource(if (clearing) R.string.settings_clear_all else R.string.settings_delete))
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(cancel, Modifier.aiDialogAction(stacked).testTag("ai-history-cancel-delete")) {
                    Text(stringResource(android.R.string.cancel))
                }
            })
    }
}

@Composable
private fun HistoryRow(chat: AiChatSession, active: Boolean, open: () -> Unit, rename: () -> Unit, delete: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val title = chat.title.ifBlank { stringResource(R.string.ai_chat_new) }
    val status = when {
        chat.approval != null || chat.preview != null || chat.settingsPrompt != null -> R.string.ai_history_waiting
        chat.request != null -> R.string.ai_history_running
        chat.error != null -> R.string.ai_chat_request_failed
        chat.record.unread -> R.string.ai_history_unread
        chat.message.isNotBlank() || chat.attachmentKeys.isNotEmpty() -> R.string.ai_history_draft
        else -> null
    }
    val locale = LocalResources.current.configuration.locales[0]
    val use24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val date = remember(locale, use24Hour, chat.record.updated) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (use24Hour) "MMMdHm" else "MMMdhm")
        SimpleDateFormat(pattern, locale).format(Date(chat.record.updated))
    }
    Surface(onClick = open, modifier = Modifier.fillMaxWidth().testTag("ai-history-row"),
        shape = MaterialTheme.shapes.large, color = if (active) colors.primaryContainer.copy(alpha = 0.55f) else colors.background,
        contentColor = colors.onSurface) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (active) Icon(Icons.Rounded.CheckCircle, stringResource(R.string.ai_history_active), Modifier.size(16.dp))
                    if (chat.record.pinned) Icon(Icons.Rounded.PushPin, stringResource(R.string.ai_history_pinned), Modifier.size(16.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val last = chat.history.lastOrNull()
                val summary = chat.pending?.prompt ?: chat.message.ifBlank { last?.reply?.ifBlank {
                    last.question?.text ?: last.courses.firstOrNull()?.title.orEmpty()
                }.orEmpty().withoutAiDividers() }
                if (summary.isNotBlank() && summary != title) Text(summary, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (status == null) date else "${stringResource(status)}  $date", style = MaterialTheme.typography.labelMedium,
                    color = if (status != null) colors.primary else LocalContentColor.current.copy(alpha = 0.78f))
            }
            Box {
                AppCircleIconButton({ menu = true }, Modifier.testTag("ai-history-actions"), contentColor = colors.onSurfaceVariant,
                    containerColor = colors.surfaceContainerLow, borderColor = Color.Transparent) {
                    Icon(Icons.Rounded.MoreVert, stringResource(R.string.ai_history_manage, title))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (chat.record.pinned) R.string.ai_history_unpin else R.string.ai_history_pin)) },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, null) }, modifier = Modifier.testTag("ai-history-pin"),
                        onClick = { menu = false; chat.togglePin() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.term_action_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) }, modifier = Modifier.testTag("ai-history-rename"),
                        onClick = { menu = false; rename() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.settings_delete), color = colors.error) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.error) },
                        modifier = Modifier.testTag("ai-history-delete"), onClick = { menu = false; delete() })
                }
            }
        }
    }
}
