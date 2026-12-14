package com.x500x.cursimple.app.mcp

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleMcpDialog(server: ScheduleMcpServer, onClose: () -> Unit) {
    val address = server.connection.collectAsState().value
    val writes by server.allowsWrites.collectAsState()
    var starting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var confirmingWrites by remember(address) { mutableStateOf(false) }
    var showingConfig by remember(address) { mutableStateOf(false) }
    var showingComputerGuide by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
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
                                starting -> R.string.schedule_mcp_starting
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
                        enabled = !starting,
                        onCheckedChange = { enabled ->
                            failed = false
                            if (enabled) {
                                starting = true
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    try {
                                        server.start()
                                    } catch (_: IOException) {
                                        failed = true
                                    } finally {
                                        starting = false
                                    }
                                }
                            } else {
                                server.stop()
                            }
                        },
                        modifier = Modifier.testTag("schedule-mcp-enable")
                            .semantics { contentDescription = serviceLabel },
                    )
                }
                if (failed) Text(stringResource(R.string.schedule_mcp_start_failed), color = MaterialTheme.colorScheme.error)
                if (address != null && configuration != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showingComputerGuide,
                            onClick = { showingComputerGuide = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.schedule_mcp_phone_tab)) }
                        SegmentedButton(
                            selected = showingComputerGuide,
                            onClick = { showingComputerGuide = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.schedule_mcp_computer_tab)) }
                    }
                    if (showingComputerGuide) {
                        Text(stringResource(R.string.schedule_mcp_adb))
                        SelectionContainer {
                            Text("adb forward tcp:${address.port} tcp:${address.port}", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(stringResource(R.string.schedule_mcp_phone))
                    }
                    SelectionContainer { Text(address.url, style = MaterialTheme.typography.bodySmall) }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppOutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp).testTag("schedule-mcp-copy"),
                            onClick = { copySensitive(configuration) },
                        ) { Text(stringResource(R.string.schedule_mcp_copy)) }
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
                        SelectionContainer {
                            Text(configuration, Modifier.testTag("schedule-mcp-config"), style = MaterialTheme.typography.bodySmall)
                        }
                        AppOutlinedButton(
                            modifier = Modifier.heightIn(min = 48.dp),
                            onClick = { copySensitive(address.token) },
                        ) { Text(stringResource(R.string.schedule_mcp_copy_token)) }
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
            confirmButton = {
                AppDialogPrimaryButton(onClick = { server.setAllowWrites(true); confirmingWrites = false }) {
                    Text(writesLabel)
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { confirmingWrites = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}
