package com.x500x.cursimple.feature.schedule

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.MemoReminder
import com.x500x.cursimple.core.kernel.model.MemoReminderRepeat
import com.x500x.cursimple.core.kernel.model.nextReminderAfter
import com.x500x.cursimple.core.reminder.permission.AlarmSettingsIntents
import com.x500x.cursimple.core.reminder.permission.MEMO_REMINDER_CHANNEL_ID
import com.x500x.cursimple.core.reminder.permission.canPostMemoReminders
import com.x500x.cursimple.core.reminder.permission.canScheduleExactAlarms
import com.x500x.cursimple.core.reminder.permission.launchFirstAvailableSetting
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private val reminderListSerializer = ListSerializer(MemoReminder.serializer())

val MemoReminderListSaver = Saver<List<MemoReminder>, String>(
    save = { Json.encodeToString(reminderListSerializer, it) },
    restore = { Json.decodeFromString(reminderListSerializer, it) },
)

@Composable
fun MemoReminderFields(
    reminders: List<MemoReminder>,
    onChange: (List<MemoReminder>) -> Unit,
    enabled: Boolean = true,
    zone: ZoneId = LocalAppZone.current,
) {
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        reminders.forEachIndexed { index, reminder ->
            val date = reminder.startDateTime
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MemoReminderValue(
                    label = stringResource(reminder.repeat.label),
                    value = if (date != null) reminderDateTime(date) else "",
                    onClick = { editingIndex = index },
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                )
                AppCircleIconButton(
                    onClick = { onChange(reminders.filterIndexed { i, _ -> i != index }) },
                    enabled = enabled,
                    modifier = Modifier.testTag("memo-remove-reminder-$index"),
                ) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.memo_reminder_remove))
                }
            }
        }
        AppOutlinedButton(
            onClick = { editingIndex = -1 },
            enabled = enabled,
            modifier = Modifier.testTag("memo-add-reminder"),
        ) {
            Text(stringResource(R.string.memo_reminder_add))
        }
        if (reminders.isNotEmpty()) MemoReminderPermissionOptions()
    }
    val index = editingIndex
    if (index != null && enabled) {
        MemoReminderDialog(
            original = reminders.getOrNull(index),
            zone = zone,
            onDismiss = { editingIndex = null },
            onSave = { rules ->
                onChange((reminders.filterIndexed { position, _ -> position != index } + rules)
                    .distinct().sortedBy { it.startDateTime })
                editingIndex = null
            },
        )
    }
}

@Composable
fun memoReminderSummary(note: MemoNote, zone: ZoneId): String {
    if (note.completed) return stringResource(R.string.memo_reminder_paused)
    val next = note.nextReminderAfter(Instant.now(), zone)
        ?: return stringResource(R.string.memo_reminder_no_upcoming)
    return stringResource(R.string.memo_reminder_next, reminderDateTime(next.atZone(zone).toLocalDateTime()))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoReminderDialog(
    original: MemoReminder?,
    zone: ZoneId,
    onDismiss: () -> Unit,
    onSave: (List<MemoReminder>) -> Unit,
) {
    val now = LocalDateTime.now(zone)
    val defaultStart = now.plusMinutes(1).withSecond(0).withNano(0)
    val start = original?.startDateTime ?: defaultStart
    var repeat by rememberSaveable { mutableStateOf(original?.repeat ?: MemoReminderRepeat.Once) }
    var dates by rememberSaveable { mutableStateOf(arrayListOf(start.toLocalDate().toString())) }
    var minute by rememberSaveable { mutableIntStateOf(start.hour * 60 + start.minute) }
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var invalid by rememberSaveable { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (original == null) R.string.memo_reminder_add else R.string.memo_reminder_edit)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoReminderRepeat.entries.forEach { choice ->
                        FilterChip(
                            selected = repeat == choice,
                            onClick = {
                                repeat = choice
                                if (choice != MemoReminderRepeat.Once) dates = ArrayList(dates.take(1))
                                invalid = false
                            },
                            label = { Text(stringResource(choice.label)) },
                            modifier = Modifier.testTag("memo-repeat-${choice.name.lowercase()}"),
                        )
                    }
                }
                MemoReminderValue(
                    label = stringResource(
                        if (repeat == MemoReminderRepeat.Once) R.string.memo_reminder_dates
                        else R.string.memo_reminder_start_date,
                    ),
                    value = when (dates.size) {
                        0 -> stringResource(R.string.memo_reminder_choose)
                        1 -> formatPickerDate(LocalDate.parse(dates.single()))
                        else -> stringResource(R.string.memo_reminder_date_count, dates.size)
                    },
                    onClick = { pickingDates = true },
                    modifier = Modifier.testTag("memo-reminder-date"),
                )
                MemoReminderValue(
                    label = stringResource(R.string.memo_editor_due_time),
                    value = reminderTime(LocalTime.of(minute / 60, minute % 60)),
                    onClick = { pickingTime = true },
                    modifier = Modifier.testTag("memo-reminder-time"),
                )
                if (repeat == MemoReminderRepeat.Monthly) {
                    Text(stringResource(R.string.memo_reminder_short_month), style = MaterialTheme.typography.bodySmall)
                }
                if (invalid) {
                    Text(stringResource(R.string.memo_reminder_past), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                enabled = dates.isNotEmpty(),
                modifier = Modifier.testTag("memo-reminder-apply"),
                onClick = {
                    val time = LocalTime.of(minute / 60, minute % 60)
                    val rules = dates.map { MemoReminder(LocalDate.parse(it).atTime(time).toString(), repeat) }
                    val current = Instant.now()
                    invalid = rules.any { it != original && it.nextAfter(current, zone) == null }
                    if (!invalid) onSave(rules)
                },
            ) { AppAtomicText(stringResource(R.string.schedule_action_save)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) }
        },
    )

    if (pickingDates) MemoReminderDatesDialog(
        dates = dates,
        today = now.toLocalDate(),
        multiple = repeat == MemoReminderRepeat.Once,
        onDismiss = { pickingDates = false },
        onPick = { dates = it; invalid = false; pickingDates = false },
    )
    if (pickingTime) EventTimePickerDialog(
        initialMinute = minute,
        onDismiss = { pickingTime = false },
        onPick = { minute = it; invalid = false; pickingTime = false },
    )
}

@Composable
private fun MemoReminderDatesDialog(
    dates: ArrayList<String>,
    today: LocalDate,
    multiple: Boolean,
    onDismiss: () -> Unit,
    onPick: (ArrayList<String>) -> Unit,
) {
    val anchor = dates.firstOrNull()?.let(LocalDate::parse) ?: today
    var selected by rememberSaveable { mutableStateOf(ArrayList(dates)) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CalendarMonthPicker(
                    selected = anchor,
                    onSelect = { date ->
                        val value = date.toString()
                        selected = ArrayList(when {
                            !multiple -> listOf(value)
                            value in selected -> selected - value
                            else -> (selected + value).sorted()
                        })
                    },
                    isDateSelected = { it.toString() in selected },
                    isDateEnabled = { it >= today || it.toString() in dates },
                    title = {
                        Text(
                            if (multiple) stringResource(R.string.memo_reminder_date_count, selected.size)
                            else stringResource(R.string.memo_reminder_start_date),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(
                enabled = selected.isNotEmpty(),
                onClick = { onPick(selected) },
                modifier = Modifier.testTag("memo-reminder-dates-apply"),
            ) { AppAtomicText(stringResource(R.string.schedule_action_save)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { AppAtomicText(stringResource(R.string.schedule_action_cancel)) }
        },
    )
}

@Composable
private fun MemoReminderPermissionOptions() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var notifications by remember { mutableStateOf(canPostMemoReminders(context)) }
    var exact by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = canPostMemoReminders(context)
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifications = canPostMemoReminders(context)
                exact = canScheduleExactAlarms(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (!notifications) {
        Text(stringResource(R.string.memo_reminder_notification_needed), style = MaterialTheme.typography.bodySmall)
        AppOutlinedButton(onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requested &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                requested = true
                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                val settings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    context.getSystemService(NotificationManager::class.java)
                        ?.getNotificationChannel(MEMO_REMINDER_CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
                ) {
                    listOf(
                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, MEMO_REMINDER_CHANNEL_ID),
                    )
                } else emptyList()
                launchFirstAvailableSetting(context, settings + AlarmSettingsIntents.notifications(context))
            }
        }) { Text(stringResource(R.string.memo_reminder_enable_notifications)) }
    } else if (!exact) {
        Text(stringResource(R.string.memo_reminder_exact_needed), style = MaterialTheme.typography.bodySmall)
        AppOutlinedButton(onClick = {
            launchFirstAvailableSetting(context, AlarmSettingsIntents.exactAlarm(context))
        }) { Text(stringResource(R.string.memo_reminder_enable_exact)) }
    }
}

private val MemoReminderRepeat.label: Int
    get() = when (this) {
        MemoReminderRepeat.Once -> R.string.memo_reminder_once
        MemoReminderRepeat.Daily -> R.string.memo_reminder_daily
        MemoReminderRepeat.Weekly -> R.string.memo_reminder_weekly
        MemoReminderRepeat.Monthly -> R.string.memo_reminder_monthly
    }

@Composable
private fun MemoReminderValue(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun reminderDateTime(dateTime: LocalDateTime): String =
    "${formatPickerDate(dateTime.toLocalDate())} ${reminderTime(dateTime.toLocalTime())}"

private fun reminderTime(time: LocalTime): String =
    "%02d:%02d".format(time.hour, time.minute)
