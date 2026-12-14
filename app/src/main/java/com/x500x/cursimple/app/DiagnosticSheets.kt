package com.x500x.cursimple.app

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.notice.ClassNoticeDiagnostics
import com.x500x.cursimple.app.reminder.AlarmDiagnostics
import com.x500x.cursimple.app.reminder.AlarmDiagnosticsReport
import com.x500x.cursimple.app.util.LogCategory
import com.x500x.cursimple.core.data.ClassNoticePreferences
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.schedule.CalendarMonthPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiagnosticSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    AppModalBottomSheet(
        modifier = Modifier.padding(top = 28.dp),
        sheetState = sheet,
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            AppCircleIconButton(onClick = {
                scope.launch {
                    sheet.hide()
                    if (!sheet.isVisible) onDismiss()
                }
            }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.settings_close))
            }
        }
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (actions != null) Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
            actions()
        }
    }
}

@Composable
internal fun LogCategoriesDialog(
    enabled: Set<LogCategory>,
    onToggle: (LogCategory, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    DiagnosticSheet(
        title = stringResource(R.string.settings_dev_log_categories_title),
        subtitle = stringResource(R.string.settings_dev_log_categories_subtitle, enabled.size, LogCategory.entries.size),
        onDismiss = onDismiss,
    ) {
        Text(
            stringResource(R.string.settings_dev_log_categories_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        SettingsCard {
            LogCategory.entries.forEach { category ->
                SettingsSwitchRow(
                    icon = when (category) {
                        LogCategory.Notice -> Icons.Rounded.Notifications
                        LogCategory.Reminder -> Icons.Rounded.Alarm
                        LogCategory.Widget -> Icons.Rounded.Widgets
                        LogCategory.Plugin -> Icons.Rounded.Extension
                        LogCategory.AiImport -> Icons.Rounded.ImageSearch
                        LogCategory.General -> Icons.Rounded.MoreHoriz
                    },
                    title = stringResource(category.labelRes),
                    checked = category in enabled,
                    onCheckedChange = { onToggle(category, it) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiagnosticTimeSheet(initial: LocalDateTime, onDismiss: () -> Unit, onConfirm: (LocalDateTime) -> Unit) {
    var date by rememberSaveable { mutableStateOf(initial.toLocalDate()) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val compact = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() < 660.dp }
    val time = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    DiagnosticSheet(
        title = stringResource(R.string.settings_dev_time_picker_title),
        subtitle = if (pickingTime) date.toString() else null,
        onDismiss = onDismiss,
        actions = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppOutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    onClick = { if (pickingTime) pickingTime = false else onDismiss() },
                ) { Text(stringResource(if (pickingTime) R.string.settings_back else R.string.settings_cancel)) }
                Button(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    onClick = { if (pickingTime) onConfirm(date.atTime(time.hour, time.minute)) else pickingTime = true },
                ) { Text(stringResource(if (pickingTime) R.string.settings_confirm else R.string.diagnostics_next)) }
            }
        },
    ) {
        if (!pickingTime) {
            CalendarMonthPicker(selected = date, onSelect = { date = it }, headline = {
                Text(date.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            })
        } else if (compact) {
            TimeInput(state = time, modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            TimePicker(state = time, layoutType = TimePickerLayoutType.Vertical, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
internal fun AlarmDiagnosticsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    DiagnosticReportSheet(
        title = stringResource(R.string.settings_alarm_diagnostics_title),
        intro = stringResource(R.string.settings_alarm_diagnostics_intro),
        copyLabel = stringResource(R.string.settings_alarm_diagnostics_copy),
        copied = stringResource(R.string.settings_alarm_diagnostics_copied),
        clipLabel = "cursimple-alarm-diagnostics",
        onDismiss = onDismiss,
        format = { AlarmDiagnosticsReport(it).asText() },
    ) { AlarmDiagnostics.collect(context.createConfigurationContext(resources.configuration)).lines }
}

@Composable
internal fun ClassNoticeDiagnosticsDialog(preferences: ClassNoticePreferences, onDismiss: () -> Unit) {
    val context = LocalContext.current
    key(preferences) {
        DiagnosticReportSheet(
            title = stringResource(R.string.settings_dev_notice_diagnostics_title),
            intro = stringResource(R.string.settings_dev_notice_diagnostics_intro),
            copyLabel = stringResource(R.string.settings_dev_notice_diagnostics_copy),
            copied = stringResource(R.string.settings_dev_notice_diagnostics_copied),
            clipLabel = "cursimple-class-notice-diagnostics",
            onDismiss = onDismiss,
            format = ClassNoticeDiagnostics::asText,
        ) {
            ClassNoticeDiagnostics.report(context, preferences).also { report ->
                ReminderLogger.info("class_notice.diagnostics.report", report.toMap())
            }
        }
    }
}

@Composable
internal fun DiagnosticReportSheet(
    title: String,
    intro: String,
    copyLabel: String,
    copied: String,
    clipLabel: String,
    onDismiss: () -> Unit,
    format: (List<Pair<String, String>>) -> String,
    load: suspend () -> List<Pair<String, String>>,
) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    val report by produceState<List<Pair<String, String>>?>(null, context, attempt) {
        value = null
        value = try {
            withContext(Dispatchers.IO) { load() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }
    val lines = report
    DiagnosticSheet(title, onDismiss, actions = {
        if (!lines.isNullOrEmpty()) {
            Button(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@Button
                    clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, format(lines)))
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(copyLabel)
            }
        }
    }) {
        when {
            lines == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.settings_alarm_diagnostics_loading), style = MaterialTheme.typography.bodyMedium)
            }
            lines.isEmpty() -> {
                Text(stringResource(R.string.diagnostics_failed), color = MaterialTheme.colorScheme.error)
                AppOutlinedButton(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.ie_retry))
                }
            }
            else -> {
                Text(intro, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer {
                    SettingsCard(dividerStart = 16.dp) {
                        lines.forEach { (label, value) -> DiagnosticValue(label, value) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiagnosticValue(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}
