package com.x500x.cursimple.app.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.R
import com.x500x.cursimple.app.derivedWeekCount
import com.x500x.cursimple.core.data.ScheduleBackgroundPreferences
import com.x500x.cursimple.core.data.ScheduleCardStylePreferences
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.data.ScheduleTextStylePreferences
import com.x500x.cursimple.core.kernel.model.*
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import com.x500x.cursimple.feature.schedule.CourseDetailDialog
import com.x500x.cursimple.feature.schedule.ScheduleImportWeekPreview
import com.x500x.cursimple.feature.schedule.toImportOrigin
import java.time.LocalDate
import java.util.UUID

internal data class AiSchedulePreviewContext(
    val schedule: TermSchedule? = null,
    val manualCourses: List<CourseItem> = emptyList(),
    val termStart: LocalDate? = null,
    val timingProfile: TermTimingProfile? = null,
    val textStyle: ScheduleTextStylePreferences = ScheduleTextStylePreferences(),
    val cardStyle: ScheduleCardStylePreferences = ScheduleCardStylePreferences(),
    val background: ScheduleBackgroundPreferences = ScheduleBackgroundPreferences(),
    val display: ScheduleDisplayPreferences = ScheduleDisplayPreferences(),
    val adaptColors: Boolean = false,
    val temporaryOverrides: List<TemporaryScheduleOverride> = emptyList(),
    val holidays: HolidayCalendarSettings = HolidayCalendarSettings.NONE,
    val uiSchema: PluginUiSchema = PluginUiSchema(),
    val events: List<ScheduleEvent> = emptyList(),
    val showEvents: Boolean = false,
    val extraWeekCount: Int = 0,
)

@Composable
internal fun AiSchedulePreview(
    courses: List<CourseItem>,
    showingSelection: Boolean,
    source: AiSchedulePreviewContext,
    alreadyAppended: Boolean = false,
    existingWeek: Int? = null,
    newTerm: Boolean = false,
    comparisonOnly: Boolean = false,
    sourceTruncated: Boolean = false,
    saving: Boolean = false,
    targetName: String? = null,
    targetPicker: (@Composable () -> Unit)? = null,
    onSwitch: (Boolean) -> Unit = {},
    onSave: (List<CourseItem>, Boolean) -> Unit = { _, _ -> },
    onReview: () -> Unit = {},
    onClose: () -> Unit,
) {
    var requestedWeek by rememberSaveable { mutableIntStateOf(existingWeek ?: 0) }
    val withCurrent = !newTerm
    val reviewingImport = !alreadyAppended && existingWeek == null
    val editable = reviewingImport && !comparisonOnly
    var menuOpen by remember { mutableStateOf(false) }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    val menuRotation by animateFloatAsState(
        if (menuOpen) 180f else 0f,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "previewWeekArrow",
    )
    var detail by remember { mutableStateOf<Pair<List<CourseItem>, LocalDate>?>(null) }
    val schedule = source.schedule.takeIf { withCurrent }
    val comparison = remember(courses, source.schedule, source.manualCourses, source.timingProfile, source.extraWeekCount) {
        if (reviewingImport) {
            val weeks = derivedWeekCount(source.schedule, source.manualCourses + courses, currentWeek = 1)
            compareAiImport(courses, source.schedule.allCoursesWith(source.manualCourses), source.timingProfile,
                weeks + source.extraWeekCount.coerceAtLeast(0))
        } else emptyList()
    }
    val counts = remember(comparison) { comparison.groupingBy(AiImportComparisonRow::match).eachCount() }
    val hasMatches = counts.keys.any { it != AiImportMatch.Missing }
    var selectedRows by rememberSaveable(comparison) {
        mutableStateOf(ArrayList(comparison.filter { it.match == AiImportMatch.Missing }.map { it.key }))
    }
    var showComparison by rememberSaveable { mutableStateOf(false) }
    val importToken = rememberSaveable { UUID.randomUUID().toString() }
    val selectedMatches = remember(comparison, selectedRows) { comparison.filter { it.key in selectedRows } }
    val savedIds = remember(source.schedule, source.manualCourses) {
        (source.schedule.allCoursesWith(emptyList()) + source.manualCourses).mapTo(hashSetOf(), CourseItem::id)
    }
    val plannedCourses = remember(courses, selectedMatches, savedIds, importToken) {
        val original = courses.associateBy(CourseItem::id)
        selectedMatches.map { row ->
            val course = if (original[row.course.id]?.weeks == row.course.weeks) row.course else canonicalAiCourse(row.course)
            if (row.match == AiImportMatch.Missing && course.id !in savedIds) course
            else course.copy(id = "${course.id}-$importToken-${row.match.ordinal}")
        }
    }
    val freshCourses = if (reviewingImport && !comparisonOnly) plannedCourses else emptyList()
    val importedCourses = if (withCurrent && reviewingImport) freshCourses else courses
    val manual = remember(courses, source.manualCourses, freshCourses, withCurrent) {
        if (withCurrent) source.manualCourses + freshCourses else courses
    }
    fun weekCount(term: TermSchedule?, items: List<CourseItem>, current: Boolean): Int {
        val extra = if (current) source.extraWeekCount.coerceAtLeast(0) else 0
        return maxOf(existingWeek ?: 1, derivedWeekCount(term, items, currentWeek = 1) + extra)
    }
    val totalWeeks = remember(schedule, manual, withCurrent, source.extraWeekCount, existingWeek) {
        weekCount(schedule, manual, withCurrent)
    }
    val importedWeeks = remember(importedCourses, totalWeeks) { importPreviewWeeks(importedCourses, totalWeeks) }
    val defaultWeek = importedWeeks.firstOrNull() ?: importPreviewWeeks(courses, totalWeeks).firstOrNull() ?: 1
    val week = requestedWeek.takeIf { it in 1..totalWeeks } ?: defaultWeek
    val overrides = if (withCurrent) source.temporaryOverrides else emptyList()
    val density = LocalDensity.current
    val entrance = remember(motionEnabled) { Animatable(if (motionEnabled) 0f else 1f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            entrance.snapTo(0f)
            entrance.animateTo(1f, tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate))
        } else entrance.snapTo(1f)
    }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        AiChatDialogSystemBars()
        Surface(
            Modifier.fillMaxSize().graphicsLayer {
                val p = entrance.value
                alpha = p
                translationY = with(density) { 24.dp.toPx() } * (1f - p)
            }.testTag("ai-schedule-preview"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppCircleIconButton(onClick = { haptics.click(); onClose() }, enabled = !saving, modifier = Modifier.testTag("ai-preview-close")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_back))
                    }
                    Text(stringResource(when {
                        existingWeek != null -> R.string.week_picker_title
                        comparisonOnly -> R.string.ai_import_comparison
                        alreadyAppended -> R.string.ai_chat_preview_current
                        else -> R.string.ai_chat_preview
                    }),
                        style = MaterialTheme.typography.titleLarge)
                }
                val compact = stackAiDialogActions()
                if (editable) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    listOf(R.string.ai_chat_preview_current, R.string.ai_chat_preview_new).forEachIndexed { index, label ->
                        val active = withCurrent == (index == 0)
                        SegmentedButton(
                            enabled = !saving,
                            selected = active,
                            onClick = {
                                if (!active) {
                                    haptics.click()
                                    requestedWeek = 0
                                    onSwitch(index == 1)
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            modifier = Modifier.heightIn(min = 48.dp),
                            icon = { if (!compact) SegmentedButtonDefaults.Icon(active) },
                        ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                if (withCurrent && targetName != null) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (targetPicker != null && !saving) targetPicker() else Text(targetName, style = MaterialTheme.typography.titleSmall)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (reviewingImport && withCurrent) Text(
                            pluralStringResource(R.plurals.ai_chat_preview_all, courses.size, courses.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(when {
                            existingWeek != null -> stringResource(R.string.ai_chat_assistant)
                            alreadyAppended -> pluralStringResource(R.plurals.ai_chat_added, importedCourses.size, importedCourses.size)
                            withCurrent -> stringResource(
                                R.string.ai_import_comparison_counts,
                                counts[AiImportMatch.Missing] ?: 0,
                                counts[AiImportMatch.AlreadyPresent] ?: 0,
                                counts[AiImportMatch.PossibleDuplicate] ?: 0,
                            )
                            else -> pluralStringResource(if (showingSelection) R.plurals.ai_chat_preview_selected else R.plurals.ai_chat_preview_all,
                                importedCourses.size, importedCourses.size)
                        }, style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        val importedWeek = existingWeek == null && week in importedWeeks
                        AppOutlinedButton(
                            onClick = { haptics.click(); menuOpen = true },
                            modifier = Modifier.testTag("ai-preview-week").heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            border = BorderStroke(1.dp, if (importedWeek) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(stringResource(R.string.ai_chat_preview_week, week), maxLines = 1,
                                color = if (importedWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(menuRotation),
                                tint = if (importedWeek) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(menuOpen, { menuOpen = false }, Modifier.heightIn(max = 320.dp)) {
                            val otherWeeks = remember(totalWeeks, importedWeeks) { (1..totalWeeks).filterNot { it in importedWeeks } }
                            listOf(importedWeeks.toList() to true, otherWeeks to false).forEach { (weeks, imported) ->
                                if (weeks.isNotEmpty()) {
                                    if (existingWeek == null) Text(stringResource(if (imported) R.string.ai_chat_preview_import_weeks else R.string.ai_chat_preview_other_weeks),
                                        Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    weeks.forEach { item ->
                                        val status = stringResource(if (imported) R.string.ai_chat_preview_week_has_import else R.string.ai_chat_preview_week_no_import)
                                        DropdownMenuItem(
                                            text = {
                                                Text(stringResource(R.string.ai_chat_preview_week, item),
                                                    color = if (imported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (imported) FontWeight.SemiBold else FontWeight.Normal)
                                            },
                                            onClick = { haptics.tick(); requestedWeek = item; menuOpen = false },
                                            modifier = Modifier.testTag("ai-import-preview-week-$item").semantics {
                                                selected = item == week
                                                if (existingWeek == null) stateDescription = status
                                            },
                                            trailingIcon = if (item == week) {
                                                { Icon(Icons.Rounded.Check, null) }
                                            } else null,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (source.termStart == null) {
                    Text(stringResource(R.string.ai_chat_preview_no_date), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (sourceTruncated && reviewingImport) Text(
                    stringResource(R.string.ai_chat_partial_source), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
                AnimatedContent(
                    targetState = withCurrent to week,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    transitionSpec = {
                        if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                        else fadeIn(tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate)) togetherWith
                            fadeOut(tween(140, easing = AppMotion.EmphasizedAccelerate))
                    },
                    label = "previewGrid",
                ) { (targetWithCurrent, targetWeek) ->
                    val targetSchedule = source.schedule.takeIf { targetWithCurrent }
                    val targetImported = if (targetWithCurrent && reviewingImport) freshCourses else courses
                    val targetManual = if (targetWithCurrent) source.manualCourses + freshCourses else courses
                    val targetTotalWeeks = weekCount(targetSchedule, targetManual, targetWithCurrent)
                    ScheduleImportWeekPreview(
                        targetSchedule, targetManual, targetWeek, source.termStart, source.timingProfile,
                        source.textStyle, source.cardStyle, source.background, source.display, source.adaptColors,
                        if (targetWithCurrent) source.temporaryOverrides else emptyList(), source.holidays,
                        if (targetWithCurrent) source.uiSchema else PluginUiSchema(),
                        events = if (targetWithCurrent) source.events else emptyList(),
                        showEvents = source.showEvents,
                        importedCourseIds = if (existingWeek == null) targetImported.mapTo(hashSetOf(), CourseItem::id) else null,
                        termWeekCount = targetTotalWeeks,
                        onOpenCourse = { cell, date -> detail = cell to date },
                        modifier = Modifier.fillMaxSize().testTag("ai-preview-grid"),
                    )
                }
                if (reviewingImport) {
                    val showDetails = withCurrent && (hasMatches || comparisonOnly)
                    val detailsText = stringResource(if (showDetails) R.string.ai_import_comparison_details else R.string.ai_select_courses)
                    val confirmText = stringResource(when {
                        saving -> R.string.ai_chat_saving
                        newTerm -> R.string.ai_chat_new_term
                        hasMatches -> R.string.ai_import_add_selected
                        else -> R.string.ie_import_confirm_action
                    })
                    val onConfirmSave = {
                        onSave(importedCourses, withCurrent && selectedMatches.any { it.match != AiImportMatch.Missing })
                    }
                    if (compact && editable) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onConfirmSave,
                                enabled = !saving && importedCourses.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-preview-confirm"),
                            ) { Text(confirmText, textAlign = TextAlign.Center) }
                            AppOutlinedButton(
                                onClick = { if (showDetails) showComparison = true else onReview() },
                                enabled = !saving,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-preview-select"),
                            ) { Text(detailsText, textAlign = TextAlign.Center) }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppOutlinedButton(
                                onClick = { if (showDetails) showComparison = true else onReview() },
                                enabled = !saving,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = (if (editable) Modifier.fillMaxHeight() else Modifier.fillMaxWidth())
                                    .heightIn(min = 48.dp).testTag("ai-preview-select"),
                            ) { Text(detailsText, textAlign = TextAlign.Center) }
                            if (editable) {
                                Button(
                                    onClick = onConfirmSave,
                                    enabled = !saving && importedCourses.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).testTag("ai-preview-confirm"),
                                ) { Text(confirmText, textAlign = TextAlign.Center) }
                            }
                        }
                    }
                }

            }
        }
    }
    detail?.let { (cell, date) ->
        CourseDetailDialog(
            courses = cell, timingProfile = source.timingProfile, visibleWeekNumber = week,
            isManual = { it.aiRecognized || source.manualCourses.any { saved -> saved.id == it.id } },
            sourceName = source.schedule?.sourceName,
            importOrigin = source.schedule.toImportOrigin(),
            targetDate = date.takeIf { source.termStart != null }, existingCourses = schedule.allCoursesWith(manual),
            termStartDate = source.termStart, temporaryScheduleOverrides = overrides, holidayCalendar = source.holidays,
            onDismiss = { detail = null }, onSetReminder = {}, onMuteExamReminder = {}, onRestoreExamReminder = {},
            onDelete = {}, readOnly = true, scheduleCardStyle = source.cardStyle, showPersonalSections = false,
        )
    }
    if (showComparison) AiImportComparisonDialog(
        comparison, selectedRows, comparisonOnly,
        onToggle = { key, checked ->
            selectedRows = ArrayList(if (checked) selectedRows + key else selectedRows - key)
        },
        onClose = { showComparison = false },
    )
}

@Composable
private fun AiImportComparisonDialog(
    rows: List<AiImportComparisonRow>,
    selected: List<String>,
    comparisonOnly: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onClose,
        modifier = Modifier.testTag("ai-import-comparison-details"),
        title = { Text(stringResource(R.string.ai_import_comparison)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp).testTag("ai-import-comparison-list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!comparisonOnly) item { Text(stringResource(R.string.ai_import_comparison_hint)) }
                rows.groupBy(AiImportComparisonRow::match).forEach { (match, entries) ->
                    item(key = match.name) {
                        Text(stringResource(when (match) {
                            AiImportMatch.Missing -> R.string.ai_import_missing
                            AiImportMatch.PossibleDuplicate -> R.string.ai_import_possible_duplicate
                            AiImportMatch.AlreadyPresent -> R.string.ai_import_already_present
                        }), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    items(entries, key = AiImportComparisonRow::key) { row ->
                        val checked = row.key in selected
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).then(
                                    if (comparisonOnly) Modifier else Modifier.toggleable(checked, role = Role.Checkbox) {
                                        onToggle(row.key, it)
                                    },
                                ).testTag("ai-import-match-${row.key}").padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!comparisonOnly) Checkbox(checked, onCheckedChange = null)
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    AiCourseSummary(row.course, compactWeeks = true)
                                    row.matchedTitle?.takeIf {
                                        row.match == AiImportMatch.PossibleDuplicate || it != row.course.title
                                    }?.let { title ->
                                        Text(stringResource(R.string.ai_import_match_example, title),
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onClose, modifier = Modifier.testTag("ai-import-comparison-done")) {
                Text(stringResource(R.string.settings_close))
            }
        },
    )
}

internal fun importPreviewWeeks(courses: List<CourseItem>, totalWeeks: Int): Set<Int> =
    if (courses.any { it.weeks.isEmpty() }) (1..totalWeeks).toSet()
    else courses.flatMap(CourseItem::weeks).filter { it in 1..totalWeeks }.toSortedSet()
