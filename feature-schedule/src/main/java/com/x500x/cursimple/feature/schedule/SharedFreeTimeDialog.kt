package com.x500x.cursimple.feature.schedule

import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.x500x.cursimple.core.kernel.model.ClassSlotTime
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.schedule.time.LocalAppZone
import com.x500x.cursimple.feature.schedule.time.today
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The shared code and its decoded classes stay in memory only while the dialog is open. */
@Composable
fun SharedFreeTimeDialog(
    myCourses: List<CourseItem>,
    myTermStart: LocalDate?,
    timingSlots: List<ClassSlotTime>,
    decode: suspend (String) -> Result<SharedTimetable>,
    onDismiss: () -> Unit,
    overrides: List<TemporaryScheduleOverride> = emptyList(),
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
) {
    val today = LocalAppZone.current.today()
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    val start = monday.plusWeeks(weekOffset.toLong())
    var other by remember { mutableStateOf<SharedTimetable?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val mine = remember(myCourses, myTermStart, timingSlots) { SharedTimetable(myCourses, myTermStart, timingSlots = timingSlots) }
    val week = remember(start, mine, other, overrides, holidayCalendar) {
        compareWeek(start, mine, other, overrides, holidayCalendar)
    }
    val comparing = other != null
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        Surface(Modifier.fillMaxSize().testTag("shared-free-dialog"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val shortScreen = LocalConfiguration.current.screenHeightDp < 500
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppCircleIconButton(onClick = onDismiss, modifier = Modifier.testTag("shared-free-close")) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.schedule_action_close))
                    }
                    if (shortScreen) {
                        WeekNavigation(start, weekOffset, { weekOffset = it }, Modifier.weight(1f))
                    } else {
                        AppAtomicText(stringResource(R.string.free_time_title), modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                    if (comparing) {
                        AppCircleIconButton(onClick = { editing = true }, modifier = Modifier.testTag("shared-free-change")) {
                            Icon(Icons.Rounded.SwapHoriz, stringResource(R.string.free_time_change))
                        }
                    } else if (shortScreen) {
                        AppCircleIconButton(onClick = { editing = true }, modifier = Modifier.testTag("shared-free-add")) {
                            Icon(Icons.Rounded.GroupAdd, stringResource(R.string.free_time_add))
                        }
                    }
                }
                if (!comparing && !shortScreen) {
                    Button(onClick = { editing = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        .heightIn(min = 48.dp).testTag("shared-free-add")) {
                        Icon(Icons.Rounded.GroupAdd, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.free_time_add), fontWeight = FontWeight.SemiBold)
                    }
                }
                if (!shortScreen) WeekNavigation(start, weekOffset, { weekOffset = it })
                MergedWeekGrid(week, today, comparing, myTermStart == null || (comparing && other?.termStart == null),
                    modifier = Modifier.weight(1f))
            }
        }
        if (editing) {
            CompareCodeSheet(other, decode, onDismiss = { editing = false }) {
                other = it
                editing = false
            }
        }
    }
}

@Composable
private fun WeekNavigation(start: LocalDate, offset: Int, select: (Int) -> Unit, modifier: Modifier = Modifier) {
    val end = start.plusDays(6)
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppCircleIconButton(onClick = { select(offset - 1) }, modifier = Modifier.testTag("shared-free-prev")) {
            Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.free_time_prev_week))
        }
        Surface(onClick = { select(0) }, modifier = Modifier.weight(1f).testTag("shared-free-week"),
            color = androidx.compose.ui.graphics.Color.Transparent, shape = MaterialTheme.shapes.large) {
            Column(Modifier.heightIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                AppAtomicText(stringResource(R.string.free_time_week_range, start.monthValue, start.dayOfMonth,
                    end.monthValue, end.dayOfMonth), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(stringResource(if (offset == 0) R.string.schedule_status_this_week else R.string.free_time_return_week),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        AppCircleIconButton(onClick = { select(offset + 1) }, modifier = Modifier.testTag("shared-free-next")) {
            Icon(Icons.Rounded.ChevronRight, stringResource(R.string.free_time_next_week))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompareCodeSheet(
    other: SharedTimetable?,
    decode: suspend (String) -> Result<SharedTimetable>,
    onDismiss: () -> Unit,
    onChange: (SharedTimetable?) -> Unit,
) {
    AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        var code by remember { mutableStateOf("") }
        var error by remember { mutableIntStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val focus = LocalFocusManager.current
        fun submit() {
            if (busy || code.isBlank()) return
            focus.clearFocus()
            busy = true
            error = 0
            scope.launch {
                val result = decode(code)
                busy = false
                if (result.isFailure) error = R.string.free_time_decode_failed else onChange(result.getOrThrow())
            }
        }
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (other == null) R.string.free_time_add else R.string.free_time_change),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            other?.termName?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            }
            Text(stringResource(R.string.free_time_code_hint), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            AppOutlinedTextField(
                value = code,
                onValueChange = { code = it; error = 0 },
                enabled = !busy,
                label = { Text(stringResource(R.string.free_time_code_label)) },
                minLines = 2, maxLines = 3, isError = error != 0,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                trailingIcon = {
                    if (code.isNotEmpty()) {
                        AppCircleIconButton(onClick = { code = ""; error = 0 }, enabled = !busy) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.schedule_action_clear))
                        }
                    } else {
                        AppCircleIconButton(onClick = {
                            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                            val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
                            if (text.isNullOrBlank()) error = R.string.free_time_clip_empty
                            else { code = text; error = 0 }
                        }) { Icon(Icons.Rounded.ContentPaste, stringResource(R.string.free_time_paste)) }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("shared-free-code"),
            )
            if (error != 0) Text(stringResource(error), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("shared-free-error"))
            Button(onClick = ::submit, enabled = code.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shared-free-decode")) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (busy) R.string.free_time_decoding else R.string.free_time_compare))
            }
            if (other != null) {
                AppOutlinedButton(onClick = { onChange(null) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shared-free-remove")) {
                    Text(stringResource(R.string.free_time_remove))
                }
            }
        }
    }
}
