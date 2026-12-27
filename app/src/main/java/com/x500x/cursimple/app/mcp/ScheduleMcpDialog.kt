package com.x500x.cursimple.app.mcp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.ai.aiDialogAction
import com.x500x.cursimple.app.ai.stackAiDialogActions
import com.x500x.cursimple.app.openClassNoticeSettings
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleMcpDialog(server: ScheduleMcpServer, onClose: () -> Unit) {
    val address = server.connection.collectAsState().value
    val writes by server.allowsWrites.collectAsState()
    val status by ScheduleMcpService.status.collectAsState()
    var confirmingWrites by remember(address) { mutableStateOf(false) }
    var showingConfig by remember(address) { mutableStateOf(false) }
    var showingComputerGuide by remember { mutableStateOf(false) }
    var copiedConfig by remember(address) { mutableStateOf(false) }
    var copiedToken by remember(address) { mutableStateOf(false) }
    val context = LocalContext.current
    val haptics = rememberAppHaptics()
    val stacked = stackAiDialogActions()
    LaunchedEffect(Unit) { ScheduleMcpService.clearError() }
    LaunchedEffect(copiedConfig) { if (copiedConfig) { delay(1_500); copiedConfig = false } }
    LaunchedEffect(copiedToken) { if (copiedToken) { delay(1_500); copiedToken = false } }
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        ScheduleMcpService.start(context)
    }
    val title = stringResource(R.string.schedule_mcp_title)
    val serviceLabel = stringResource(R.string.schedule_mcp_enable)
    val writesLabel = stringResource(R.string.schedule_mcp_writes)
    val configuration = remember(address) {
        address?.let {
            buildJsonObject {
                putJsonObject("mcpServers") {
                    putJsonObject("cursimple") {
                        put("type", "http")
                        put("url", it.url)
                        putJsonObject("headers") { put("Authorization", "Bearer ${it.token}") }
                    }
                }
            }.toString()
        }
    }
    fun copySensitive(text: String) {
        val clip = ClipData.newPlainText(title, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
        haptics.confirm()
    }
    AppAlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("schedule-mcp-dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.schedule_mcp_description))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(serviceLabel, style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(when {
                                status == ScheduleMcpStatus.Starting -> R.string.schedule_mcp_starting
                                address != null -> R.string.schedule_mcp_running
                                else -> R.string.schedule_mcp_stopped
                            }),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("schedule-mcp-status"),
                        )
                    }
                    Switch(
                        checked = address != null,
                        enabled = status != ScheduleMcpStatus.Starting,
                        onCheckedChange = { enabled ->
                            if (!enabled) ScheduleMcpService.stop(context)
                            else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                                    android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                requestNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else ScheduleMcpService.start(context)
                        },
                        modifier = Modifier.testTag("schedule-mcp-enable")
                            .semantics { contentDescription = serviceLabel },
                    )
                }
                val failure = when (status) {
                    ScheduleMcpStatus.Failed -> R.string.schedule_mcp_start_failed
                    ScheduleMcpStatus.NotificationsBlocked -> R.string.schedule_mcp_notifications_blocked
                    else -> null
                }
                failure?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (status == ScheduleMcpStatus.NotificationsBlocked) {
                    AppOutlinedButton(
                        onClick = { context.openClassNoticeSettings(ScheduleMcpService.notificationSettingsChannelId(context)) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("schedule-mcp-open-notifications"),
                    ) { Text(stringResource(R.string.settings_class_notice_open_system)) }
                }

                if (address != null && configuration != null) {
                    val colors = MaterialTheme.colorScheme
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showingComputerGuide,
                            onClick = { showingComputerGuide = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.heightIn(min = 48.dp),
                            icon = { if (!stacked) SegmentedButtonDefaults.Icon(!showingComputerGuide) },
                        ) { Text(stringResource(R.string.schedule_mcp_phone_tab), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        SegmentedButton(
                            selected = showingComputerGuide,
                            onClick = { showingComputerGuide = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.heightIn(min = 48.dp),
                            icon = { if (!stacked) SegmentedButtonDefaults.Icon(showingComputerGuide) },
                        ) { Text(stringResource(R.string.schedule_mcp_computer_tab), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (showingComputerGuide) {
                        Text(stringResource(R.string.schedule_mcp_adb))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surfaceContainerLow,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            SelectionContainer {
                                Text(
                                    "adb forward tcp:${address.port} tcp:${address.port}",
                                    Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    } else {
                        Text(stringResource(R.string.schedule_mcp_phone))
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                    ) {
                        SelectionContainer {
                            Text(
                                address.url,
                                Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppOutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp).testTag("schedule-mcp-copy"),
                            onClick = { copySensitive(configuration); copiedConfig = true },
                        ) { Text(stringResource(if (copiedConfig) R.string.ai_chat_copied else R.string.schedule_mcp_copy)) }
                        AppOutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp).testTag("schedule-mcp-show-config"),
                            onClick = { showingConfig = !showingConfig },
                        ) { Text(stringResource(if (showingConfig) R.string.schedule_mcp_hide else R.string.schedule_mcp_show)) }
                    }
                    if (showingConfig) {
                        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
                        DisposableEffect(window) {
                            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                            onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surfaceContainerLow,
                            border = BorderStroke(1.dp, colors.outlineVariant),
                        ) {
                            SelectionContainer {
                                Text(
                                    configuration,
                                    Modifier.padding(10.dp).testTag("schedule-mcp-config"),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        AppOutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp),
                            onClick = { copySensitive(address.token); copiedToken = true },
                        ) { Text(stringResource(if (copiedToken) R.string.ai_chat_copied else R.string.schedule_mcp_copy_token)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(writesLabel, Modifier.weight(1f))
                        Switch(
                            checked = writes,
                            onCheckedChange = { if (it) confirmingWrites = true else server.setAllowWrites(false) },
                            modifier = Modifier.testTag("schedule-mcp-allow-writes").semantics { contentDescription = writesLabel },
                        )
                    }
                }
            }
        },
        confirmButton = {
            AppDialogSecondaryButton(onClick = onClose) { Text(stringResource(R.string.settings_close)) }
        },
    )
    if (confirmingWrites) {
        AppAlertDialog(
            onDismissRequest = { confirmingWrites = false },
            title = { Text(writesLabel) },
            text = { Text(stringResource(R.string.schedule_mcp_write_confirm)) },
            stackActions = stacked,
            confirmButton = {
                AppDialogPrimaryButton(
                    onClick = { server.setAllowWrites(true); confirmingWrites = false },
                    modifier = Modifier.aiDialogAction(stacked),
                    adaptiveHeight = true,
                ) {
                    Text(writesLabel)
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(
                    onClick = { confirmingWrites = false },
                    modifier = Modifier.aiDialogAction(stacked),
                    adaptiveHeight = true,
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}
