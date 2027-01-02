package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppRadioRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.core.reminder.model.AlarmAlertMode
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_REPEAT_COUNT
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_REPEAT_INTERVAL_SECONDS
import com.x500x.cursimple.core.reminder.model.DEFAULT_APP_ALARM_RING_DURATION_SECONDS
import com.x500x.cursimple.core.reminder.model.EditableAppAlarmSettings
import com.x500x.cursimple.core.reminder.model.SystemAlarmRecord
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive

private val RING_DURATION_RANGE = 5..600
private val RING_INTERVAL_RANGE = 5..3600
private val RING_COUNT_RANGE = 1..10

@Composable
internal fun AppAlarmEditorDialog(
    record: SystemAlarmRecord,
    onPickSystemRingtone: ((String?) -> Unit) -> Unit,
    onPickLocalAudio: ((String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (EditableAppAlarmSettings) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val zone = LocalAppZone.current
    val trigger = Instant.ofEpochMilli(record.triggerAtMillis).atZone(zone).toLocalDateTime()
    AlarmEditor(
        title = stringResource(R.string.schedule_app_alarm_edit_title),
        confirmLabel = stringResource(R.string.schedule_action_save),
        initialDate = trigger.toLocalDate(),
        initialTime = trigger.toLocalTime(),
        initialRingtone = record.ringtoneUriOverride,
        initialAlertMode = record.alertModeOverride,
        initialDuration = record.ringDurationSeconds ?: DEFAULT_APP_ALARM_RING_DURATION_SECONDS,
        initialInterval = record.repeatIntervalSeconds ?: DEFAULT_APP_ALARM_REPEAT_INTERVAL_SECONDS,
        initialCount = record.repeatCount ?: DEFAULT_APP_ALARM_REPEAT_COUNT,
        initialAllowOnHoliday = record.allowOnHoliday,
        onPickSystemRingtone = onPickSystemRingtone,
        onPickLocalAudio = onPickLocalAudio,
        onDismiss = onDismiss,
        onConfirm = { millis, _, _, settings -> onSave(settings.copy(triggerAtMillis = millis)) },
        onDelete = onDelete,
        deleteName = LocalContext.current.systemAlarmRecordTitle(record),
    )
}

@Composable
internal fun ManualAppAlarmDialog(
    onPickSystemRingtone: ((String?) -> Unit) -> Unit,
    onPickLocalAudio: ((String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (Long, String, String, EditableAppAlarmSettings) -> Unit,
) {
    val zone = LocalAppZone.current
    AlarmEditor(
        title = stringResource(R.string.schedule_manual_alarm_title),
        confirmLabel = stringResource(R.string.schedule_action_create),
        initialDate = BeijingTime.todayIn(zone),
        initialTime = BeijingTime.nowTimeIn(zone).plusHours(1).withSecond(0).withNano(0),
        initialRingtone = null,
        initialAlertMode = null,
        initialDuration = DEFAULT_APP_ALARM_RING_DURATION_SECONDS,
        initialInterval = DEFAULT_APP_ALARM_REPEAT_INTERVAL_SECONDS,
        initialCount = DEFAULT_APP_ALARM_REPEAT_COUNT,
        editableContent = true,
        onPickSystemRingtone = onPickSystemRingtone,
        onPickLocalAudio = onPickLocalAudio,
        onDismiss = onDismiss,
        onConfirm = onCreate,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditor(
    title: String,
    confirmLabel: String,
    initialDate: LocalDate,
    initialTime: LocalTime,
    initialRingtone: String?,
    initialAlertMode: AlarmAlertMode?,
    initialDuration: Int,
    initialInterval: Int,
    initialCount: Int,
    onPickSystemRingtone: ((String?) -> Unit) -> Unit,
    onPickLocalAudio: ((String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, String, EditableAppAlarmSettings) -> Unit,
    editableContent: Boolean = false,
    initialAllowOnHoliday: Boolean = false,
    onDelete: (() -> Unit)? = null,
    deleteName: String = "",
) {
    val editorZone = LocalAppZone.current
    val timeState = rememberAppTimeInputState(initialTime.hour * 60 + initialTime.minute)
    var date by rememberSaveable { mutableStateOf(initialDate) }
    val defaultTitle = stringResource(R.string.schedule_manual_alarm_default_title)
    val defaultMessage = stringResource(R.string.schedule_manual_alarm_default_message)
    var alarmTitle by rememberSaveable { mutableStateOf(defaultTitle) }
    var alarmMessage by rememberSaveable { mutableStateOf(defaultMessage) }
    var ringtone by rememberSaveable { mutableStateOf(initialRingtone) }
    var alertMode by rememberSaveable { mutableStateOf(initialAlertMode) }
    var duration by rememberSaveable { mutableStateOf(initialDuration) }
    var interval by rememberSaveable { mutableStateOf(initialInterval) }
    var count by rememberSaveable { mutableStateOf(initialCount) }
    var allowOnHoliday by rememberSaveable { mutableStateOf(initialAllowOnHoliday) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showRingtoneChooser by rememberSaveable { mutableStateOf(false) }
    var showAlertModeChooser by rememberSaveable { mutableStateOf(false) }
    var moreExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    if (confirmDelete && onDelete != null) {
        ReminderDeleteConfirmDialog(
            name = deleteName,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (showDatePicker) {
        AlarmDatePickerDialog(
            initial = date,
            onDismiss = { showDatePicker = false },
            onPick = {
                date = it
                showDatePicker = false
            },
        )
    }
    if (showRingtoneChooser) {
        AlarmRingtoneChooserDialog(
            current = ringtone,
            onDismiss = { showRingtoneChooser = false },
            onUseDefault = {
                ringtone = null
                showRingtoneChooser = false
            },
            onPickSystem = {
                showRingtoneChooser = false
                onPickSystemRingtone { ringtone = it }
            },
            onPickLocal = {
                showRingtoneChooser = false
                onPickLocalAudio { ringtone = it }
            },
        )
    }
    if (showAlertModeChooser) {
        AlarmAlertModeChooserDialog(
            current = alertMode,
            onDismiss = { showAlertModeChooser = false },
            onSelect = {
                alertMode = it
                showAlertModeChooser = false
            },
        )
    }

    val canConfirm = timeState.minutesOfDay != null && (!editableContent || alarmTitle.isNotBlank())

    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AlarmEditorSection(stringResource(R.string.schedule_alarm_section_when)) {
                    AppTimeInput(state = timeState, modifier = Modifier.fillMaxWidth())
                    AlarmValueRow(
                        label = stringResource(R.string.schedule_alarm_date_label),
                        value = formatPickerDate(date),
                        onClick = { showDatePicker = true },
                    )
                }

                if (editableContent) {
                    AlarmEditorSection(stringResource(R.string.schedule_alarm_section_content)) {
                        AppOutlinedTextField(
                            value = alarmTitle,
                            onValueChange = { alarmTitle = it.take(40) },
                            label = { Text(stringResource(R.string.schedule_alarm_title_label)) },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AppOutlinedTextField(
                            value = alarmMessage,
                            onValueChange = { alarmMessage = it.take(80) },
                            label = { Text(stringResource(R.string.schedule_alarm_message_label)) },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                AlarmEditorSection(stringResource(R.string.schedule_alarm_section_ring)) {
                    AlarmValueRow(
                        label = stringResource(R.string.schedule_ringtone_section),
                        value = stringResource(alarmRingtoneLabelRes(ringtone)),
                        onClick = { showRingtoneChooser = true },
                    )
                    AlarmValueRow(
                        label = stringResource(R.string.schedule_alert_mode_section),
                        value = stringResource(alarmAlertModeLabelRes(alertMode)),
                        onClick = { showAlertModeChooser = true },
                    )
                }

                // Rarely changed options; the summary keeps current values visible while folded.
                val moreSummary = buildList {
                    add(ringTimingSummary(duration, interval, count))
                    if (allowOnHoliday) add(stringResource(R.string.schedule_alarm_allow_holiday))
                }.joinToString(stringResource(R.string.schedule_summary_separator))
                ReminderExpandableSection(
                    title = stringResource(R.string.schedule_alarm_more_options),
                    summary = moreSummary,
                    expanded = moreExpanded,
                    onExpandedChange = { moreExpanded = it },
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = allowOnHoliday,
                                role = Role.Switch,
                                onValueChange = { allowOnHoliday = it },
                            ),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    stringResource(R.string.schedule_alarm_allow_holiday),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 13.5.sp,
                                        lineHeight = 18.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    stringResource(R.string.schedule_alarm_allow_holiday_desc),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 16.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = allowOnHoliday, onCheckedChange = null)
                        }
                    }
                    AlarmStepperRow(
                        label = stringResource(R.string.schedule_alarm_duration_row),
                        value = stringResource(R.string.schedule_alarm_unit_seconds, duration),
                        canDecrease = duration > RING_DURATION_RANGE.first,
                        canIncrease = duration < RING_DURATION_RANGE.last,
                        onDecrease = { duration = (duration - 10).coerceAtLeast(RING_DURATION_RANGE.first) },
                        onIncrease = { duration = (duration + 10).coerceAtMost(RING_DURATION_RANGE.last) },
                    )
                    AlarmStepperRow(
                        label = stringResource(R.string.schedule_alarm_interval_row),
                        value = stringResource(R.string.schedule_alarm_unit_seconds, interval),
                        canDecrease = interval > RING_INTERVAL_RANGE.first,
                        canIncrease = interval < RING_INTERVAL_RANGE.last,
                        onDecrease = { interval = (interval - 30).coerceAtLeast(RING_INTERVAL_RANGE.first) },
                        onIncrease = { interval = (interval + 30).coerceAtMost(RING_INTERVAL_RANGE.last) },
                    )
                    AlarmStepperRow(
                        label = stringResource(R.string.schedule_alarm_count_row),
                        value = pluralStringResource(R.plurals.schedule_alarm_unit_times, count, count),
                        canDecrease = count > RING_COUNT_RANGE.first,
                        canIncrease = count < RING_COUNT_RANGE.last,
                        onDecrease = { count = (count - 1).coerceAtLeast(RING_COUNT_RANGE.first) },
                        onIncrease = { count = (count + 1).coerceAtMost(RING_COUNT_RANGE.last) },
                    )
                }

                if (onDelete != null) {
                    ReminderDeleteButton(
                        label = stringResource(R.string.schedule_cd_delete_alarm),
                        onClick = { confirmDelete = true },
                    )
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                enabled = canConfirm,
                onClick = {
                    val minutesOfDay = timeState.minutesOfDay ?: return@AppDialogPrimaryButton
                    val millis = LocalDateTime.of(date, LocalTime.of(minutesOfDay / 60, minutesOfDay % 60))
                        .atZone(editorZone)
                        .toInstant()
                        .toEpochMilli()
                    val settings = EditableAppAlarmSettings(
                        ringtoneUriOverride = ringtone?.takeIf { it.isNotBlank() },
                        alertModeOverride = alertMode,
                        ringDurationSeconds = duration,
                        repeatIntervalSeconds = interval,
                        repeatCount = count,
                        allowOnHoliday = allowOnHoliday,
                    )
                    onConfirm(millis, alarmTitle.trim(), alarmMessage.trim(), settings)
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) } },
    )
}

@Composable
internal fun AlarmEditorSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 13.sp,
                letterSpacing = 0.4.sp,
                lineHeight = 18.sp,
            ),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
internal fun AlarmValueRow(label: String, value: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Value row with 48dp step buttons; label and value stack so narrow widths keep both readable. */
@Composable
internal fun AlarmStepperRow(
    label: String,
    value: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            AppCircleIconButton(onClick = onDecrease, enabled = canDecrease) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.schedule_alarm_decrease_item, label),
                    modifier = Modifier.size(22.dp),
                )
            }
            AppCircleIconButton(onClick = onIncrease, enabled = canIncrease) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.schedule_alarm_increase_item, label),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Destructive action inside editors; deletion itself is confirmed separately. */
@Composable
internal fun ReminderDeleteButton(label: String, onClick: () -> Unit) {
    AppOutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
    ) {
        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
internal fun ReminderDeleteConfirmDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = AppDialogTone.Danger,
        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_delete_confirm_title, name)) },
        text = { Text(stringResource(R.string.schedule_delete_confirm_body)) },
        confirmButton = {
            AppDialogDangerButton(
                onClick = onConfirm,
                ) { AppAtomicText(stringResource(R.string.schedule_action_delete)) }
        },
        dismissButton = { AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) } },
    )
}

@Composable
private fun AlarmRingtoneChooserDialog(
    current: String?,
    onDismiss: () -> Unit,
    onUseDefault: () -> Unit,
    onPickSystem: () -> Unit,
    onPickLocal: () -> Unit,
) {
    val selected = alarmRingtoneLabelRes(current)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_ringtone_section)) },
        text = {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppRadioRow(
                    title = stringResource(R.string.schedule_ringtone_default),
                    selected = selected == R.string.schedule_ringtone_default,
                    onClick = onUseDefault,
                )
                AppRadioRow(
                    title = stringResource(R.string.schedule_ringtone_system),
                    selected = selected == R.string.schedule_ringtone_system,
                    onClick = onPickSystem,
                )
                AppRadioRow(
                    title = stringResource(R.string.schedule_ringtone_local),
                    selected = selected == R.string.schedule_ringtone_local,
                    onClick = onPickLocal,
                )
            }
        },
        confirmButton = { AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) } },
    )
}

@Composable
private fun AlarmAlertModeChooserDialog(
    current: AlarmAlertMode?,
    onDismiss: () -> Unit,
    onSelect: (AlarmAlertMode?) -> Unit,
) {
    val options = buildList<AlarmAlertMode?> {
        add(null)
        addAll(AlarmAlertMode.entries)
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.schedule_alert_mode_section)) },
        text = {
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { mode ->
                    AppRadioRow(
                        title = stringResource(alarmAlertModeLabelRes(mode)),
                        selected = current == mode,
                        onClick = { onSelect(mode) },
                    )
                }
            }
        },
        confirmButton = { AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) } },
    )
}

@Composable
internal fun AlarmAlertModeSelector(
    selected: AlarmAlertMode?,
    includeDefault: Boolean,
    onSelect: (AlarmAlertMode?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = buildList<AlarmAlertMode?> {
        if (includeDefault) add(null)
        addAll(AlarmAlertMode.entries)
    }
    var showChooser by rememberSaveable { mutableStateOf(false) }
    if (showChooser) {
        AppAlertDialog(
            onDismissRequest = { showChooser = false },
            icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_alert_mode_section)) },
            text = {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    options.forEach { mode ->
                        AppRadioRow(
                            title = stringResource(alarmAlertModeLabelRes(mode)),
                            selected = selected == mode,
                            onClick = {
                                onSelect(mode)
                                showChooser = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                AppDialogSecondaryButton(onClick = { showChooser = false }) {
                    AppAtomicText(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }
    Surface(
        onClick = { showChooser = true },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.schedule_alert_mode_section),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(alarmAlertModeLabelRes(selected)),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun AlarmRingtoneSelector(
    ringtoneUri: String?,
    onUseDefault: () -> Unit,
    onPickSystem: () -> Unit,
    onPickLocal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showChooser by rememberSaveable { mutableStateOf(false) }
    if (showChooser) {
        AlarmRingtoneChooserDialog(
            current = ringtoneUri,
            onDismiss = { showChooser = false },
            onUseDefault = {
                onUseDefault()
                showChooser = false
            },
            onPickSystem = {
                showChooser = false
                onPickSystem()
            },
            onPickLocal = {
                showChooser = false
                onPickLocal()
            },
        )
    }
    Surface(
        onClick = { showChooser = true },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.schedule_ringtone_section),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(alarmRingtoneLabelRes(ringtoneUri)),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@StringRes
internal fun alarmRingtoneLabelRes(ringtoneUri: String?): Int {
    val uri = ringtoneUri?.takeIf { it.isNotBlank() } ?: return R.string.schedule_ringtone_default
    return if (isLocalAudioRingtoneUri(uri)) {
        R.string.schedule_ringtone_local
    } else {
        R.string.schedule_ringtone_system
    }
}

@StringRes
internal fun alarmAlertModeLabelRes(mode: AlarmAlertMode?): Int = when (mode) {
    null -> R.string.schedule_alert_mode_default
    AlarmAlertMode.RingOnly -> R.string.schedule_alert_mode_ring
    AlarmAlertMode.VibrateOnly -> R.string.schedule_alert_mode_vibrate
    AlarmAlertMode.RingAndVibrate -> R.string.schedule_alert_mode_ring_vibrate
}

@Composable
internal fun formatPickerDate(date: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = androidx.compose.runtime.remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    return androidx.compose.runtime.remember(date, locale, formatter) {
        "${formatter.format(date)} ${date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)}"
    }
}

@Composable
internal fun AlarmDatePickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    // Explicit weekday resources avoid ambiguous system narrow names.
    var selected by remember(initial) { mutableStateOf(initial) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(22.dp)) },
        text = {
            CalendarMonthPicker(
                selected = selected,
                onSelect = { selected = it },
            )
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = { onPick(selected) }) {
                AppAtomicText(stringResource(R.string.schedule_action_save))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) }
        },
    )
}
