package com.x500x.cursimple.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.reminder.model.AlarmDispatchResult
import com.x500x.cursimple.core.reminder.model.EditableAppAlarmSettings
import com.x500x.cursimple.core.reminder.model.reminderMessageText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Developer check: schedule one alarm about two seconds ahead through the same manual-alarm path
 * the alarm editor uses, so scheduling, the ringing screen and the notification can be checked.
 */
@Composable
internal fun AlarmTestSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<AlarmDispatchResult?>(null) }
    val title = stringResource(R.string.dev_alarm_test_alarm_title)
    val message = stringResource(R.string.dev_alarm_test_alarm_message)

    DiagnosticPanel(stringResource(R.string.diagnostics_ring), Modifier.testTag("dev-alarm-test")) {
        Text(
            text = stringResource(R.string.dev_alarm_test_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Button(
            onClick = {
                busy = true
                failed = false
                result = null
                scope.launch {
                    try {
                        result = withContext(Dispatchers.IO) {
                            val coordinator = (context.applicationContext as ClassScheduleApplication).appContainer.reminderCoordinator
                            coordinator.createManualAppAlarm(
                                pluginId = "dev-alarm-test",
                                triggerAtMillis = System.currentTimeMillis() + TEST_ALARM_DELAY_MILLIS,
                                title = title,
                                message = message,
                                settings = EditableAppAlarmSettings(allowOnHoliday = true),
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dev-alarm-trigger"),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.Alarm, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (busy) R.string.diagnostics_working else R.string.dev_alarm_test_trigger))
        }
        if (failed) DiagnosticStatus(stringResource(R.string.diagnostics_alarm_error), failed = true)
        result?.let { outcome ->
            val text = if (outcome.succeeded) {
                stringResource(R.string.dev_alarm_test_scheduled)
            } else {
                stringResource(
                    R.string.dev_alarm_test_failed,
                    outcome.localizedMessage?.let { context.reminderMessageText(it) } ?: outcome.message,
                )
            }
            DiagnosticStatus(text, failed = !outcome.succeeded, modifier = Modifier.testTag("dev-alarm-result"))
        }
    }
    SettingsCardGroup(stringResource(R.string.diagnostics_system)) {
        SettingsActionRow(
            icon = Icons.Rounded.BugReport,
            title = stringResource(R.string.settings_alarm_diagnostics_title),
            subtitle = stringResource(R.string.settings_alarm_diagnostics_subtitle),
            onClick = { showDiagnostics = true },
        )
    }
    if (showDiagnostics) AlarmDiagnosticsDialog { showDiagnostics = false }
}

private const val TEST_ALARM_DELAY_MILLIS = 2_000L
