package com.x500x.cursimple.app.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.TermProfileUiState
import com.x500x.cursimple.app.mcp.TimetableContent
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.DEFAULT_TERM_WEEK_COUNT
import com.x500x.cursimple.core.plugin.ui.PluginUiSchema
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

internal class AiTimetables(
    val state: TermProfileUiState,
    val load: suspend (String) -> TimetableContent,
    val append: suspend (TimetableContent, List<CourseItem>) -> Int,
    val create: suspend (String, TimetableContent, List<CourseItem>) -> String,
    val itemName: suspend (String, String) -> String? = { _, _ -> null },
    val recycledCourse: suspend (String, String) -> CourseItem? = { _, _ -> null },
)

internal data class AiChatPreviewRequest(
    val courses: List<CourseItem>,
    val showingSelection: Boolean = false,
    val alreadyAppended: Boolean = false,
    val existingWeek: Int? = null,
    val termId: String? = null,
    val newTerm: Boolean = false,
    val comparisonOnly: Boolean = false,
    val sourceTruncated: Boolean = false,
)

internal fun AiSchedulePreviewContext.forTimetable(content: TimetableContent) = copy(
    schedule = content.snapshot.schedule,
    manualCourses = content.snapshot.manualCourses,
    termStart = content.snapshot.termStart,
    timingProfile = content.timing,
    extraWeekCount = content.snapshot.extraWeeks,
    events = content.events,
    temporaryOverrides = temporaryOverrides.takeIf { content.active }.orEmpty(),
    uiSchema = if (content.active) uiSchema else PluginUiSchema(),
)

/** Stable timetable name without transient localized active/archived status badges. */
internal fun TermProfile.aiStableName(state: TermProfileUiState): String =
    if (state.terms.count { it.name == name } > 1) {
        listOfNotNull(name, termStartDate, id.takeLast(6)).joinToString("  ")
    } else name

@Composable
internal fun TermProfile.aiDisplayName(state: TermProfileUiState): String {
    val label = aiStableName(state)
    return when {
        id == state.activeTermId -> "$label  ${stringResource(R.string.term_badge_current)}"
        archived -> "$label  ${stringResource(R.string.term_archived_title)}"
        else -> label
    }
}

@Composable
internal fun AiTermList(
    state: TermProfileUiState,
    today: LocalDate,
    enabled: Boolean,
    onPreview: (AiChatPreviewRequest) -> Unit,
) {
    if (state.terms.isEmpty()) {
        Text(stringResource(R.string.term_mgmt_empty_title))
        return
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.terms, key = TermProfile::id) { term ->
            AppOutlinedButton(
                onClick = {
                    val week = term.termStartDate?.let { runCatching { resolveTermWeekNumber(LocalDate.parse(it), today) }.getOrNull() }
                        ?.takeIf { it in 1..(DEFAULT_TERM_WEEK_COUNT + term.extraWeekCount) } ?: 1
                    onPreview(AiChatPreviewRequest(emptyList(), existingWeek = week, termId = term.id))
                },
                modifier = Modifier.fillMaxWidth().testTag("ai-term-${term.id}"),
                enabled = enabled,
            ) { Text(term.aiDisplayName(state)) }
        }
    }
}

@Composable
private fun AiTargetPicker(term: TermProfile?, state: TermProfileUiState, select: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        AppOutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().testTag("ai-preview-target")) {
            Text(term?.aiDisplayName(state) ?: stringResource(R.string.ai_choose_timetable),
                Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ExpandMore, null)
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 320.dp)) {
            state.terms.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.aiDisplayName(state)) },
                    onClick = { expanded = false; select(item.id) },
                    modifier = Modifier.testTag("ai-preview-target-${item.id}"),
                )
            }
        }
    }
}

@Composable
internal fun AiTargetPreview(
    request: AiChatPreviewRequest,
    source: AiSchedulePreviewContext,
    timetables: AiTimetables,
    saving: Boolean,
    onChange: (AiChatPreviewRequest) -> Unit,
    onConfirm: (TimetableContent, List<CourseItem>, Boolean, Boolean) -> Unit,
    onReview: () -> Unit,
    onClose: () -> Unit,
) {
    val state = timetables.state
    val targetId = request.termId ?: state.activeTermId
    var retry by remember { mutableIntStateOf(0) }
    val term = state.terms.firstOrNull { it.id == targetId }
    var result by remember(targetId, retry) { mutableStateOf<Result<TimetableContent>?>(null) }
    LaunchedEffect(targetId, retry) {
        result = try {
            Result.success(timetables.load(targetId).also { check(it.term.id == targetId) })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }
    val content = result?.getOrNull()
    val editable = !request.alreadyAppended && request.existingWeek == null
    val picker: @Composable () -> Unit = {
        AiTargetPicker(term, state) { if (!saving) onChange(request.copy(termId = it, newTerm = false)) }
    }
    if (content == null || content.term != term || content.active != (targetId == state.activeTermId)) {
        AppAlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.ai_chat_preview)) },
            text = {
                if (result == null) CircularProgressIndicator() else Column {
                    Text(stringResource(R.string.ai_timetable_unavailable))
                    if (editable) picker()
                }
            },
            confirmButton = {
                if (result != null) AppDialogSecondaryButton(onClick = { retry++ }) { Text(stringResource(R.string.ie_retry)) }
            },
            dismissButton = { AppDialogSecondaryButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } },
        )
        return
    }
    val courses = remember(request.courses, content.timing) {
        if (editable) normalizeAiCoursesWithTimingProfile(request.courses, content.timing) else request.courses
    }
    key(targetId) {
        AiSchedulePreview(
            courses, request.showingSelection, source.forTimetable(content), request.alreadyAppended, request.existingWeek,
            newTerm = request.newTerm, comparisonOnly = request.comparisonOnly, saving = saving,
            sourceTruncated = request.sourceTruncated,
            targetName = content.term.aiDisplayName(state),
            targetPicker = picker.takeIf { editable },
            onSwitch = { onChange(request.copy(newTerm = it)) },
            onSave = { items, hasDuplicates -> onConfirm(content, items, request.newTerm, hasDuplicates) },
            onReview = onReview,
            onClose = onClose,
        )
    }
}
