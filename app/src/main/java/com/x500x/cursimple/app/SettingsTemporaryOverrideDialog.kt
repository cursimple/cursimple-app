package com.x500x.cursimple.app

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.core.kernel.model.moveToNodeRange
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.CancelCoursePlan
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.HolidayCalendarSettings
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverride
import com.x500x.cursimple.core.kernel.model.TemporaryScheduleOverrideType
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.slotsCovering
import com.x500x.cursimple.core.data.widget.slotLabelText
import androidx.compose.ui.platform.LocalContext
import com.x500x.cursimple.core.kernel.model.coursesScheduledOn
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import com.x500x.cursimple.core.kernel.time.WeekStartDay
import com.x500x.cursimple.core.kernel.model.isCourseTemporarilyCancelled
import com.x500x.cursimple.core.kernel.model.planCancelCourse
import com.x500x.cursimple.core.kernel.model.planRestoreCourse
import com.x500x.cursimple.core.kernel.model.visibleScheduleCourses
import com.x500x.cursimple.core.kernel.model.makeUpNodeRange
import com.x500x.cursimple.core.kernel.model.resolveTemporaryScheduleSourceDate
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.core.kernel.model.typedClock
import java.time.LocalDate
import java.util.UUID
import com.x500x.cursimple.feature.schedule.CalendarMonthPicker
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth

/** Each rule tab owns its form and list. */
private enum class TemporaryOverrideTab { MakeUp, CancelCourse }

/** Whether a swap covers a whole day or selected periods. */
private enum class MakeUpScope { WholeDay, Nodes }

private sealed interface OverrideConfirm {
    data class Remove(val id: String) : OverrideConfirm

    data object Clear : OverrideConfirm

    data object DiscardDraft : OverrideConfirm
}

private const val MAX_NODE = 32

/**
 * Inline override editor; selecting a rule loads it into the form, while removal affects only
 * that rule.
 */
@Composable
internal fun TemporaryOverrideSettingsSection(
    overrides: List<TemporaryScheduleOverride>,
    onUpsert: (TemporaryScheduleOverride) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onOpenCourseSwap: (source: LocalDate?, destination: LocalDate?) -> Unit = { _, _ -> },
    courseTitleOf: (String) -> String? = { null },
    /** All imported and manual courses for the selected-day cancellation list. */
    courses: List<CourseItem> = emptyList(),
    /** Format periods using timing-profile labels, matching the timetable header. */
    timingProfile: TermTimingProfile? = null,
    holidayCalendar: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    termStartDate: LocalDate? = null,
    termWeekCount: Int = 20,
    weekStartDay: WeekStartDay = WeekStartDay.Monday,
    onApplyCancelPlan: (CancelCoursePlan) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(TemporaryOverrideTab.MakeUp) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }

    var makeUpTargetDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var makeUpSourceDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var makeUpScope by rememberSaveable { mutableStateOf(MakeUpScope.WholeDay) }
    var makeUpStartText by rememberSaveable { mutableStateOf("") }
    var makeUpEndText by rememberSaveable { mutableStateOf("") }

    var cancelTargetDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }

    var pickDateFor by rememberSaveable { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf<OverrideConfirm?>(null) }

    val makeUpNodes = nodeRangeOf(makeUpStartText, makeUpEndText)
    val preview = remember(courses, timingProfile, termStartDate, overrides, holidayCalendar) {
        { day: LocalDate -> scheduledCourseOccurrencesOn(day, courses, timingProfile, termStartDate, overrides, holidayCalendar) }
    }

    fun resetDraft() {
        editingId = null
        makeUpTargetDate = null
        makeUpSourceDate = null
        makeUpScope = MakeUpScope.WholeDay
        makeUpStartText = ""
        makeUpEndText = ""
        cancelTargetDate = null
    }

    fun loadForEdit(rule: TemporaryScheduleOverride) {
        resetDraft()
        val target = parseIsoDate(rule.targetDate) ?: parseIsoDate(rule.startDate)
        if (rule.type == TemporaryScheduleOverrideType.CancelCourse) {
            tab = TemporaryOverrideTab.CancelCourse
            cancelTargetDate = target
        } else {
            editingId = rule.id
            tab = TemporaryOverrideTab.MakeUp
            makeUpTargetDate = target
            makeUpSourceDate = target?.let { resolveTemporaryScheduleSourceDate(it, listOf(rule)) }
            val nodes = rule.makeUpNodeRange()
            if (nodes != null) {
                makeUpScope = MakeUpScope.Nodes
                makeUpStartText = nodes.first.toString()
                makeUpEndText = nodes.last.toString()
            }
        }
    }

    val makeUpUsable = makeUpTargetDate != null &&
        makeUpSourceDate != null &&
        makeUpTargetDate != makeUpSourceDate &&
        (makeUpScope == MakeUpScope.WholeDay || makeUpNodes != null)

    val visibleRules = overrides.filter {
        when (tab) {
            TemporaryOverrideTab.MakeUp -> it.type == TemporaryScheduleOverrideType.MakeUp
            TemporaryOverrideTab.CancelCourse -> it.type == TemporaryScheduleOverrideType.CancelCourse
        }
    }

    // Switch the form and rule list together using shared settings styles.
    OverrideModeSwitch(
        selected = tab,
        onSelect = { picked ->
            if (tab != picked) {
                tab = picked
                editingId = null
            }
        },
    )

    Text(
        text = if (editingId != null) {
            stringResource(R.string.settings_override_form_editing)
        } else if (tab == TemporaryOverrideTab.MakeUp) {
            stringResource(R.string.settings_override_form_makeup)
        } else {
            stringResource(R.string.settings_override_form_cancel)
        },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (tab == TemporaryOverrideTab.MakeUp) {
        SettingsCard {
            SettingsActionRow(
                icon = Icons.Rounded.Event,
                title = stringResource(R.string.settings_override_source_day),
                subtitle = makeUpSourceDate?.let { formatLongDate(it) }
                    ?: stringResource(R.string.settings_override_date_unset),
                onClick = { pickDateFor = PICK_MAKEUP_SOURCE },
            )
            SettingsActionRow(
                icon = Icons.Rounded.EventRepeat,
                title = stringResource(R.string.settings_override_target_makeup),
                subtitle = makeUpTargetDate?.let { formatLongDate(it) }
                    ?: stringResource(R.string.settings_override_date_unset),
                onClick = { pickDateFor = PICK_MAKEUP_TARGET },
            )
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            MakeUpScope.entries.forEachIndexed { index, scope ->
                SegmentedButton(
                    selected = makeUpScope == scope,
                    onClick = { makeUpScope = scope },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Text(stringResource(if (scope == MakeUpScope.WholeDay) {
                        R.string.settings_override_scope_whole_day
                    } else R.string.settings_override_scope_nodes))
                }
            }
        }
        if (makeUpScope == MakeUpScope.Nodes) {
            NodeRangeFields(
                startText = makeUpStartText,
                endText = makeUpEndText,
                startLabel = stringResource(R.string.settings_override_makeup_start),
                endLabel = stringResource(R.string.settings_override_makeup_end),
                valid = makeUpNodes != null,
                onStartChange = { makeUpStartText = it },
                onEndChange = { makeUpEndText = it },
            )
        }
        FormHint(
            text = makeUpHintText(makeUpTargetDate, makeUpSourceDate, makeUpScope, makeUpNodes),
            isError = makeUpTargetDate != null && makeUpSourceDate != null && !makeUpUsable,
        )
        val target = makeUpTargetDate
        val source = makeUpSourceDate
        if (makeUpUsable && target != null && source != null) {
            val draft = makeUpRule(editingId ?: "preview", target, source, makeUpNodes.takeIf { makeUpScope == MakeUpScope.Nodes })
            val coursesAfter = remember(courses, target, draft, timingProfile, termStartDate, overrides, holidayCalendar) {
                scheduledCourseOccurrencesOn(
                    target, courses, timingProfile, termStartDate,
                    overrides.filterNot { it.id == draft.id } + draft, holidayCalendar,
                )
            }
            SettingsCard {
                Column(Modifier.padding(16.dp).testTag("override-destination-preview"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.settings_override_preview_destination, formatLongDate(target)),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    OverridePreviewCourses(coursesAfter)
                }
            }
        }
        OverrideSubmitRow(
            editing = editingId != null,
            enabled = makeUpUsable,
            addLabel = stringResource(R.string.settings_override_add),
            onSubmit = {
                val target = makeUpTargetDate ?: return@OverrideSubmitRow
                val source = makeUpSourceDate ?: return@OverrideSubmitRow
                onUpsert(
                    makeUpRule(editingId ?: UUID.randomUUID().toString(), target, source, makeUpNodes.takeIf { makeUpScope == MakeUpScope.Nodes }),
                )
                resetDraft()
            },
            onCancelEdit = { resetDraft() },
        )
        SettingsCard {
            SettingsActionRow(
                icon = Icons.Rounded.SwapHoriz,
                title = stringResource(R.string.settings_override_open_swap_title),
                subtitle = stringResource(R.string.settings_override_open_swap_subtitle),
                onClick = { onOpenCourseSwap(source, target) },
            )
        }
    } else {
        SettingsCard {
            SettingsActionRow(
                icon = Icons.Rounded.EventBusy,
                title = stringResource(R.string.settings_override_target_cancel),
                subtitle = cancelTargetDate?.let { formatLongDate(it) }
                    ?: stringResource(R.string.settings_override_date_unset),
                onClick = { pickDateFor = PICK_CANCEL_TARGET },
            )
        }
        CancelDayCourseList(
            date = cancelTargetDate,
            courses = courses,
            timingProfile = timingProfile,
            overrides = overrides,
            holidayCalendar = holidayCalendar,
            termStartDate = termStartDate,
            onApply = onApplyCancelPlan,
        )
    }

    SettingsSectionHeader(stringResource(R.string.settings_override_list_title, visibleRules.size))
    if (visibleRules.isEmpty()) {
        SettingsHintText(stringResource(R.string.settings_override_empty))
    }
    if (visibleRules.isNotEmpty() || overrides.isNotEmpty()) {
        SettingsCard {
            visibleRules.forEach { rule ->
                SettingsActionRow(
                    icon = Icons.Rounded.Schedule,
                    title = if (rule.type == TemporaryScheduleOverrideType.MakeUp) {
                        stringResource(R.string.settings_override_rule_destination, formatOverrideRange(rule))
                    } else formatOverrideRange(rule),
                    subtitle = formatOverrideSource(rule, courseTitleOf),
                    onClick = { loadForEdit(rule) },
                    trailing = {
                        IconButton(onClick = { confirming = OverrideConfirm.Remove(rule.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.settings_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                )
            }
            SettingsActionRow(
                icon = Icons.Rounded.DeleteSweep,
                title = stringResource(R.string.settings_clear_all),
                subtitle = stringResource(R.string.settings_override_clear_body),
                onClick = { confirming = OverrideConfirm.Clear },
            )
        }
    }

    // List individual drag-based moves separately from day and period swaps.
    if (tab == TemporaryOverrideTab.MakeUp) {
        MovedCoursesList(
            overrides = overrides,
            courseTitleOf = courseTitleOf,
            onRemove = { id -> confirming = OverrideConfirm.Remove(id) },
        )
    }

    pickDateFor?.let { target ->
        val initial = when (target) {
            PICK_MAKEUP_TARGET -> makeUpTargetDate
            PICK_MAKEUP_SOURCE -> makeUpSourceDate
            else -> cancelTargetDate
        }
        OverrideDatePicker(
            title = stringResource(when (target) {
                PICK_MAKEUP_TARGET -> R.string.settings_override_target_makeup
                PICK_MAKEUP_SOURCE -> R.string.settings_override_source_day
                else -> R.string.settings_override_target_cancel
            }),
            initial = initial,
            termStart = termStartDate,
            termWeekCount = termWeekCount,
            weekStartDay = weekStartDay,
            preview = preview,
            onConfirm = { picked ->
                when (target) {
                    PICK_MAKEUP_TARGET -> makeUpTargetDate = picked
                    PICK_MAKEUP_SOURCE -> makeUpSourceDate = picked
                    else -> cancelTargetDate = picked
                }
                pickDateFor = null
            },
            onDismiss = { pickDateFor = null },
        )
    }

    confirming?.let { pending ->
        OverrideConfirmDialog(
            pending = pending,
            onDismiss = { confirming = null },
            onConfirm = {
                when (pending) {
                    is OverrideConfirm.Remove -> {
                        if (editingId == pending.id) resetDraft()
                        onRemove(pending.id)
                    }
                    OverrideConfirm.Clear -> {
                        resetDraft()
                        onClear()
                    }
                    OverrideConfirm.DiscardDraft -> resetDraft()
                }
                confirming = null
            },
        )
    }
}

private fun makeUpRule(id: String, target: LocalDate, source: LocalDate, nodes: NodeRange?) = TemporaryScheduleOverride(
    id = id,
    type = TemporaryScheduleOverrideType.MakeUp,
    targetDate = target.toString(),
    sourceDate = source.toString(),
    makeUpStartNode = nodes?.first,
    makeUpEndNode = nodes?.last,
)

/** Cancel or restore courses by ID so simultaneous courses remain independent. */
@Composable
private fun CancelDayCourseList(
    date: LocalDate?,
    courses: List<CourseItem>,
    timingProfile: TermTimingProfile?,
    overrides: List<TemporaryScheduleOverride>,
    holidayCalendar: HolidayCalendarSettings,
    termStartDate: LocalDate?,
    onApply: (CancelCoursePlan) -> Unit,
) {
    val context = LocalContext.current
    if (date == null) {
        SettingsHintText(stringResource(R.string.settings_override_cancel_pick_date))
        return
    }
    val dayCourses = remember(date, courses, overrides, holidayCalendar, termStartDate) {
        coursesScheduledOn(
            date = date,
            courses = courses.visibleScheduleCourses(),
            overrides = overrides,
            holidayCalendar = holidayCalendar,
            termStartDate = termStartDate,
            includeCancelled = true,
        )
    }
    if (dayCourses.isEmpty()) {
        SettingsHintText(stringResource(R.string.settings_override_cancel_no_course, formatLongDate(date)))
        return
    }
    SettingsCard {
        dayCourses.forEach { course ->
            val cancelled = isCourseTemporarilyCancelled(date, course, overrides)
            // Legacy multi-day period rules must be removed as a whole.
            val restorePlan = if (cancelled) {
                planRestoreCourse(date, course, dayCourses, overrides, newId = { UUID.randomUUID().toString() })
            } else {
                null
            }
            // Prefer timing-profile names; internal period numbers may differ from visible labels.
            val covering = timingProfile?.slotsCovering(course.time.startNode, course.time.endNode).orEmpty()
            val period = context.slotLabelText(covering) ?: stringResource(
                R.string.settings_override_cancel_course_nodes,
                nodeSpanText(course.time.startNode, course.time.endNode),
            )
            val time = course.typedClock()?.let { (start, end) -> "$start–$end" }
                ?: covering.takeIf { it.isNotEmpty() }?.let { "${it.first().value.startTime}–${it.last().value.endTime}" }
            val detail = listOfNotNull(
                period,
                time,
                course.location.takeIf { it.isNotBlank() },
            ).joinToString("  ")
            val toggle: () -> Unit = {
                when {
                    !cancelled -> onApply(planCancelCourse(date, course, newId = { UUID.randomUUID().toString() }))
                    restorePlan != null -> onApply(restorePlan)
                }
            }
            SettingsActionRow(
                icon = if (cancelled) Icons.Rounded.EventBusy else Icons.Rounded.Schedule,
                title = course.title,
                subtitle = when {
                    !cancelled -> detail
                    restorePlan == null -> stringResource(R.string.settings_override_cancel_state_legacy, detail)
                    else -> stringResource(R.string.settings_override_cancel_state, detail)
                },
                onClick = toggle,
                trailing = {
                    AppOutlinedButton(onClick = toggle, enabled = !cancelled || restorePlan != null) {
                        Text(
                            stringResource(
                                if (cancelled) R.string.settings_override_cancel_restore else R.string.settings_override_cancel_action,
                            ),
                        )
                    }
                },
            )
        }
    }
}

/** Group individual moves by destination date and allow per-course reversal. */
@Composable
private fun MovedCoursesList(
    overrides: List<TemporaryScheduleOverride>,
    courseTitleOf: (String) -> String?,
    onRemove: (String) -> Unit,
) {
    val moves = overrides.filter { it.type == TemporaryScheduleOverrideType.MoveCourse }
    if (moves.isEmpty()) return
    val byDay = moves
        .groupBy { parseIsoDate(it.targetDate) }
        .toSortedMap(compareBy(nullsLast()) { it })
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    SettingsSectionHeader(stringResource(R.string.settings_override_moves_title, moves.size))
    SettingsCard {
        byDay.forEach { (day, rules) ->
            val key = day?.toString() ?: "invalid"
            val open = expanded == key
            SettingsActionRow(
                icon = Icons.Rounded.SwapHoriz,
                title = stringResource(
                    R.string.settings_override_rule_destination,
                    day?.let { formatLongDate(it) } ?: stringResource(R.string.settings_invalid_date),
                ),
                subtitle = stringResource(R.string.settings_override_moves_day, rules.size),
                onClick = { expanded = if (open) null else key },
                trailing = {
                    Icon(
                        imageVector = if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
            )
            if (open) {
                rules.sortedBy { it.moveToStartNode ?: Int.MAX_VALUE }.forEach { rule ->
                    MovedCourseRow(rule = rule, courseTitleOf = courseTitleOf, onRemove = { onRemove(rule.id) })
                }
            }
        }
    }
}

@Composable
private fun MovedCourseRow(
    rule: TemporaryScheduleOverride,
    courseTitleOf: (String) -> String?,
    onRemove: () -> Unit,
) {
    val title = rule.moveCourseId?.let(courseTitleOf)
        ?: stringResource(R.string.settings_override_move_unknown_course)
    val from = parseIsoDate(rule.sourceDate)
    val nodes = rule.moveToNodeRange()
    val detail = if (from != null && nodes != null) {
        stringResource(R.string.settings_override_move_item, formatLongDate(from), nodeSpanText(nodes.first, nodes.last))
    } else {
        stringResource(R.string.settings_override_source_invalid)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 14.dp, top = 2.dp, bottom = 6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 17.5.sp,
                        letterSpacing = 0.sp,
                    ),
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.settings_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** Use the settings row's shared colors and rounding for rule tabs. */
@Composable
private fun OverrideModeSwitch(
    selected: TemporaryOverrideTab,
    onSelect: (TemporaryOverrideTab) -> Unit,
) {
    val cardShape = RoundedCornerShape(22.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = cardShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TemporaryOverrideTab.entries.forEach { mode ->
                val active = mode == selected
                val segmentShape = RoundedCornerShape(18.dp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(segmentShape)
                        .background(
                            if (active) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            } else {
                                androidx.compose.ui.graphics.Color.Transparent
                            },
                        )
                        .selectable(selected = active, role = Role.RadioButton) {
                            onSelect(mode)
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            when (mode) {
                                TemporaryOverrideTab.MakeUp -> R.string.settings_override_mode_makeup
                                TemporaryOverrideTab.CancelCourse -> R.string.settings_override_mode_cancel
                            },
                        ),
                        modifier = Modifier.padding(vertical = 10.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, letterSpacing = 0.sp),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/** Offer cancellation while editing an existing rule. */
@Composable
private fun OverrideSubmitRow(
    editing: Boolean,
    enabled: Boolean,
    addLabel: String,
    onSubmit: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onSubmit,
            enabled = enabled,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
            Text(
                if (editing) stringResource(R.string.settings_override_save_edit) else addLabel,
            )
        }
        if (editing) {
            AppOutlinedButton(onClick = onCancelEdit) {
                Text(stringResource(R.string.settings_override_cancel_edit))
            }
        }
    }
}

private const val PICK_MAKEUP_TARGET = "makeup_target"
private const val PICK_MAKEUP_SOURCE = "makeup_source"
private const val PICK_CANCEL_TARGET = "cancel_target"

@Composable
private fun NodeRangeFields(
    startText: String,
    endText: String,
    startLabel: String,
    endLabel: String,
    valid: Boolean,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
) {
    val filled = startText.isNotBlank() || endText.isNotBlank()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedTextField(
            value = startText,
            onValueChange = { onStartChange(it.filter(Char::isDigit).take(2)) },
            label = { Text(startLabel) },
            singleLine = true,
            isError = filled && !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        AppOutlinedTextField(
            value = endText,
            onValueChange = { onEndChange(it.filter(Char::isDigit).take(2)) },
            label = { Text(endLabel) },
            singleLine = true,
            isError = filled && !valid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FormHint(text: String?, isError: Boolean) {
    if (text.isNullOrBlank()) return
    // Same explanatory-note metrics as the settings hint, with an error variant.
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 6.dp),
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 17.25.sp),
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun makeUpHintText(
    targetDate: LocalDate?,
    sourceDate: LocalDate?,
    scope: MakeUpScope,
    nodes: NodeRange?,
): String? = when {
    // Incomplete fields are not validation errors.
    targetDate == null || sourceDate == null -> null
    targetDate == sourceDate -> stringResource(R.string.settings_override_same_day)
    scope == MakeUpScope.Nodes && nodes == null -> stringResource(R.string.settings_override_node_invalid)
    scope == MakeUpScope.Nodes -> stringResource(
        R.string.settings_override_makeup_hint_nodes,
        formatLongDate(sourceDate),
        nodes!!.first,
        nodes.last,
        formatLongDate(targetDate),
    )

    else -> stringResource(
        R.string.settings_override_makeup_hint,
        formatLongDate(sourceDate),
        formatLongDate(targetDate),
    )
}

@Composable
private fun OverrideConfirmDialog(
    pending: OverrideConfirm,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val (titleRes, bodyRes, actionRes) = when (pending) {
        is OverrideConfirm.Remove -> Triple(
            R.string.settings_override_remove_title,
            R.string.settings_override_remove_body,
            R.string.settings_delete,
        )

        OverrideConfirm.Clear -> Triple(
            R.string.settings_override_clear_title,
            R.string.settings_override_clear_body,
            R.string.settings_clear_all,
        )

        OverrideConfirm.DiscardDraft -> Triple(
            R.string.settings_override_discard_title,
            R.string.settings_override_discard_body,
            R.string.settings_override_discard_action,
        )
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = if (pending == OverrideConfirm.DiscardDraft) AppDialogTone.Warning else AppDialogTone.Danger,
        icon = {
            Icon(
                when (pending) {
                    OverrideConfirm.DiscardDraft -> Icons.Rounded.Edit
                    OverrideConfirm.Clear -> Icons.Rounded.DeleteSweep
                    is OverrideConfirm.Remove -> Icons.Rounded.DeleteOutline
                },
                contentDescription = null,
                modifier = Modifier.size(22.dp),
            )
        },
        title = { Text(stringResource(titleRes)) },
        text = { Text(stringResource(bodyRes)) },
        confirmButton = {
            AppDialogDangerButton(onClick = onConfirm) { Text(stringResource(actionRes)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
internal fun DateChoiceButton(
    label: String,
    date: LocalDate?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AppOutlinedButton(
        modifier = modifier,
        onClick = onClick,
    ) {
        Text("$label  ${date?.let(::formatShortDate) ?: stringResource(R.string.settings_override_date_unset)}")
    }
}

@Composable
internal fun SettingsDatePickerDialog(
    initial: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // Use custom weekday labels; narrow system names can be ambiguous in some locales.
    val fallback = com.x500x.cursimple.core.kernel.time.BeijingTime.today()
    var selected by remember(initial) { mutableStateOf(initial ?: fallback) }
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
            AppDialogPrimaryButton(onClick = { onConfirm(selected) }) {
                Text(stringResource(R.string.settings_confirm))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
internal fun temporaryOverridesSubtitle(overrides: List<TemporaryScheduleOverride>): String {
    return when {
        overrides.isEmpty() -> stringResource(R.string.settings_not_set)
        overrides.size == 1 -> formatOverrideSummary(overrides.first())
        else -> stringResource(
            R.string.settings_override_subtitle_multi,
            overrides.size,
            formatOverrideSummary(overrides.last()),
        )
    }
}

@Composable
internal fun formatOverrideSummary(rule: TemporaryScheduleOverride): String {
    val date = formatOverrideRange(rule)
    val label = if (rule.type == TemporaryScheduleOverrideType.CancelCourse) date
    else stringResource(R.string.settings_override_rule_destination, date)
    return "$label，${formatOverrideSource(rule)}"
}

@Composable
internal fun formatOverrideRange(rule: TemporaryScheduleOverride): String {
    val target = parseIsoDate(rule.targetDate) ?: parseIsoDate(rule.startDate)
    return target?.let(::formatShortDate) ?: stringResource(R.string.settings_invalid_date)
}

@Composable
internal fun formatOverrideSource(
    rule: TemporaryScheduleOverride,
    courseTitleOf: (String) -> String? = { null },
): String {
    if (rule.type == TemporaryScheduleOverrideType.CancelCourse) {
        val start = rule.cancelStartNode
        val end = rule.cancelEndNode ?: start
        val title = rule.cancelCourseId?.let(courseTitleOf)
        return if (start != null && end != null && title != null) {
            stringResource(R.string.settings_override_source_cancel_course, title, nodeSpanText(start, end))
        } else if (start != null && end != null) {
            stringResource(R.string.settings_override_source_cancel, nodeSpanText(start, end))
        } else {
            stringResource(R.string.settings_override_source_cancel_invalid)
        }
    }
    if (rule.type == TemporaryScheduleOverrideType.MoveCourse) {
        val from = parseIsoDate(rule.sourceDate)
            ?: return stringResource(R.string.settings_override_source_invalid)
        return stringResource(R.string.settings_override_source_move, formatShortDate(from))
    }
    val target = parseIsoDate(rule.targetDate) ?: parseIsoDate(rule.startDate)
    val source = target?.let { resolveTemporaryScheduleSourceDate(it, listOf(rule)) }
        ?: return stringResource(R.string.settings_override_source_invalid)
    val nodes = rule.makeUpNodeRange()
        ?: return stringResource(R.string.settings_override_source_makeup, formatLongDate(source))
    return stringResource(
        R.string.settings_override_source_makeup_nodes,
        formatLongDate(source),
        nodes.first,
        nodes.last,
    )
}

internal data class NodeRange(val first: Int, val last: Int)

internal fun nodeRangeOf(startText: String, endText: String): NodeRange? {
    val start = startText.toIntOrNull() ?: return null
    val end = endText.toIntOrNull() ?: return null
    if (start !in 1..MAX_NODE || end !in 1..MAX_NODE) return null
    return NodeRange(minOf(start, end), maxOf(start, end))
}

internal fun nodeSpanText(start: Int, end: Int): String =
    if (start == end) "$start" else "$start-$end"

internal fun formatShortDate(date: LocalDate): String =
    "${date.monthValue}/${date.dayOfMonth}"

/** "MM/DD plus localized weekday", e.g. 11/18 Wed. */
@Composable
internal fun formatLongDate(date: LocalDate): String =
    "${formatShortDate(date)} ${stringResource(weekdayNameRes(date.dayOfWeek.value))}"
