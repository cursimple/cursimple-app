package com.x500x.cursimple.app.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.app.mcp.McpToolDefinition
import com.x500x.cursimple.app.mcp.fail
import com.x500x.cursimple.app.mcp.string
import com.x500x.cursimple.app.mcp.textList
import com.x500x.cursimple.app.TermProfileUiState
import com.x500x.cursimple.app.readPermissionState
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.feature.schedule.R as ScheduleR
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.booleanOrNull

internal class PendingAction(
    val tool: McpToolDefinition,
    val args: JsonObject,
    val terms: List<TermProfile>,
    val target: String?,
    val course: CourseItem?,
) {
    val approved = CompletableDeferred<Boolean>()
}

@Composable
internal fun stackAiDialogActions(): Boolean = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.width < 360.dp.roundToPx() || fontScale >= 1.2f
}

internal fun Modifier.aiDialogAction(stacked: Boolean): Modifier =
    (if (stacked) fillMaxWidth() else this).heightIn(min = 48.dp)

internal fun bindAiTerm(tool: McpToolDefinition, args: JsonObject, state: TermProfileUiState): JsonObject {
    if ("termId" !in tool.fields) return args
    val id = args.string("termId", 160) ?: state.activeTermId
    if (state.terms.none { it.id == id }) fail("Timetable not found. Read list_terms again.")
    if (tool.name in aiActiveOnlyTools && id != state.activeTermId) fail("Only available on the active timetable.")
    return JsonObject(args + ("termId" to JsonPrimitive(id)))
}

private val fieldNames = mapOf(
    "title" to R.string.settings_timing_profile_name_label, "name" to R.string.settings_timing_profile_name_label,
    "location" to R.string.settings_display_summary_location, "teacher" to R.string.settings_display_summary_teacher,
    "courseTitle" to R.string.ie_image_options_courses, "date" to R.string.settings_date,
    "startDate" to R.string.settings_term_start_title, "archived" to R.string.term_action_archive,
    "extraWeeks" to R.string.ai_field_extra_weeks, "timingProfileId" to R.string.settings_dest_timing_profile,
    "targetDate" to R.string.ai_field_target_date, "sourceDate" to R.string.ai_field_source_date,
    "dayOfWeek" to R.string.ai_field_day, "weeks" to R.string.ai_field_weeks,
    "startTime" to R.string.ai_field_start_time, "endTime" to R.string.ai_field_end_time,
    "startNode" to R.string.ai_field_start_node, "endNode" to R.string.ai_field_end_node,
    "advanceMinutes" to R.string.settings_event_reminder_advance_title, "reminderMinutes" to R.string.settings_event_reminder_advance_title,
    "text" to R.string.ai_field_text, "body" to R.string.ai_field_text, "note" to R.string.ai_field_text,
    "query" to R.string.ai_field_query, "keepReminders" to R.string.term_copy_keep_reminders,
    "alignment" to R.string.term_merge_alignment_mode_title, "anchorTermId" to R.string.term_merge_anchor_term_title,
    "priority" to R.string.memo_quick_priority, "dueAt" to R.string.memo_quick_due,
    "pinned" to ScheduleR.string.memo_pin, "completed" to ScheduleR.string.memo_share_completed,
    "checked" to ScheduleR.string.memo_share_completed, "reminders" to R.string.screen_reminders,
    "status" to ScheduleR.string.attendance_title, "allowance" to ScheduleR.string.attendance_allowance_label,
    "category" to ScheduleR.string.schedule_course_category_label, "kind" to ScheduleR.string.schedule_course_category_label,
    "repeatWeekly" to ScheduleR.string.schedule_event_repeat_forever, "repeatUntil" to ScheduleR.string.schedule_event_repeat_until_label,
    "weekDates" to ScheduleR.string.schedule_event_field_date, "enabled" to R.string.settings_auto_silence_status_section,
    "weekTitles" to ScheduleR.string.schedule_week_title_dialog_title, "weekTeachers" to ScheduleR.string.schedule_week_teacher_title,
    "weekLocations" to ScheduleR.string.schedule_week_location_title,
)

private val fieldValues = mapOf(
    "status" to mapOf("present" to ScheduleR.string.attendance_present, "absent" to ScheduleR.string.attendance_absent,
        "leave" to ScheduleR.string.attendance_leave),
    "alignment" to mapOf("date" to R.string.term_merge_align_by_date, "week" to R.string.term_merge_align_by_week),
    "priority" to mapOf("none" to ScheduleR.string.memo_priority_none, "low" to ScheduleR.string.memo_priority_low,
        "medium" to ScheduleR.string.memo_priority_medium, "high" to ScheduleR.string.memo_priority_high),
    "kind" to mapOf("holiday" to R.string.settings_holiday_kind_holiday, "workday" to R.string.settings_holiday_kind_workday),
    "category" to mapOf("course" to R.string.ie_image_options_courses, "exam" to R.string.ie_image_options_exams),
)

@Composable
internal fun rememberAiChatTools(
    execute: AiMcpToolExecutor?,
    source: AiSchedulePreviewContext,
    timetables: AiTimetables?,
    session: AiChatSession,
    visible: Boolean,
): AiMcpToolExecutor? {
    if (execute == null) return null
    val latest by rememberUpdatedState(timetables)
    if (visible) session.approval?.let { write ->
        val stacked = stackAiDialogActions()
        val label = stringResource(aiToolLabels.getValue(write.tool.name))
        val confirm: () -> Unit = { write.approved.complete(true) }
        val cancel: () -> Unit = { write.approved.complete(false) }
        AppAlertDialog(
            onDismissRequest = cancel,
            stackActions = stacked,
            tone = if (write.tool.destructive) AppDialogTone.Danger else AppDialogTone.Primary,
            title = { Text(label) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (write.tool.name in aiPrivateReads) Text(stringResource(R.string.ai_private_read))
                    if (write.tool.name == "merge_terms") Text(stringResource(R.string.term_merge_dialog_subtitle))
                    if (write.tool.name == "copy_term") Text(stringResource(R.string.term_copy_hint))
                    if (write.tool.name == "remove_event") Text(stringResource(R.string.ai_remove_event_warning))
                    write.terms.forEach { term ->
                        Text(term.aiDisplayName(checkNotNull(timetables).state), style = MaterialTheme.typography.titleMedium)
                    }
                    write.course?.let { AiCourseSummary(it) }
                    write.target?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    write.args.forEach { (key, value) ->
                        if (key in setOf("requestId", "revision") ||
                            (write.terms.isNotEmpty() && key in setOf("termId", "termIds")) ||
                            ((write.target != null || write.course != null) && key in setOf("id", "courseId", "ids"))) return@forEach
                        val field = fieldNames[key]?.let { stringResource(it) } ?: key
                        val text = when {
                            value == JsonNull -> stringResource(R.string.settings_clear)
                            value !is JsonPrimitive -> value.toString()
                            key == "anchorTermId" -> write.terms.firstOrNull { it.id == value.content }?.name ?: value.content
                            !value.isString && value.booleanOrNull != null -> stringResource(
                                if (value.booleanOrNull == true) R.string.ai_field_yes else R.string.ai_field_no)
                            value.content.isEmpty() -> stringResource(R.string.settings_clear)
                            else -> fieldValues[key]?.get(value.content)?.let { stringResource(it) } ?: value.content
                        }
                        Text("$field  $text")
                    }
                }
            },
            confirmButton = {
                val modifier = Modifier.aiDialogAction(stacked).testTag("ai-chat-approve-write")
                if (write.tool.destructive) AppDialogDangerButton(confirm, modifier, adaptiveHeight = true) {
                    Text(stringResource(if (write.tool.name.startsWith("remove_")) R.string.settings_delete else R.string.ai_chat_confirm_change))
                } else AppDialogPrimaryButton(confirm, modifier) {
                    Text(stringResource(if (write.tool.name in aiPrivateReads) R.string.ai_allow_once else R.string.ai_chat_confirm_change))
                }
            },
            dismissButton = {
                AppDialogSecondaryButton(cancel, Modifier.aiDialogAction(stacked).testTag("ai-chat-decline-write")) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
    return { name, input ->
        val tool = aiInternalTools.getValue(name)
        if (name in aiImportTools || name in aiSettingsTools) fail("Use the native preview or settings entry.")
        val catalog = latest
        val args = if (catalog == null) input else bindAiTerm(tool, input, catalog.state)
        if (tool.write || name in aiPrivateReads) {
            val termId = args.string("termId", 160)
            val termIds = if (name == "merge_terms") args.textList("termIds").distinct() else listOfNotNull(termId)
            val snapshots = if (catalog == null) emptyList() else termIds.map { id ->
                val term = catalog.state.terms.firstOrNull { it.id == id } ?: fail("Timetable not found.")
                val content = catalog.load(id)
                if (content.term != term || content.active != (id == catalog.state.activeTermId)) fail("Timetable changed. Read list_terms again.")
                content
            }
            val content = snapshots.singleOrNull()
            val events = content?.events ?: source.events
            val id = args.string("id", 200) ?: args.string("courseId", 200)
            val course = when {
                id == null -> null
                name == "restore_course" && termId != null -> content?.snapshot?.manualCourses?.firstOrNull { it.id == id && it.hidden }
                    ?: catalog?.recycledCourse?.invoke(termId, id)
                "courseId" in args || name == "update_course" || name == "remove_course" ->
                    (content?.snapshot?.courses ?: source.schedule.allCoursesWith(source.manualCourses)).firstOrNull { it.id == id }
                else -> null
            }
            val target = when {
                name == "reorder_events" -> {
                    val byId = events.associateBy { it.id }
                    args.textList("ids").mapIndexed { index, eventId ->
                        val event = byId[eventId] ?: fail("Event no longer exists.")
                        "${index + 1}) ${event.title}  ${event.date} ${event.startTime}"
                    }.joinToString("\n")
                }
                id == null || course != null -> null
                name.endsWith("_event") -> events.firstOrNull { it.id == id }?.let { "${it.title}  ${it.date} ${it.startTime}" }
                else -> catalog?.itemName?.invoke(name, id)
            }
            if (catalog != null && id != null && course == null && target == null) fail("The requested item no longer exists.")
            val write = PendingAction(tool, args, snapshots.map { it.term }, target, course)
            val accepted = withContext(Dispatchers.Main.immediate) {
                check(session.approval == null)
                session.approval = write
                try {
                    write.approved.await()
                } finally {
                    session.approval = null
                }
            }
            if (!accepted) throw CancellationException("Change declined")
            if (catalog != null && snapshots.any { latest?.load?.invoke(it.term.id) != it }) fail("Timetable changed. Review again.")
            if (catalog != null && target != null && id != null && !name.endsWith("_event") &&
                latest?.itemName?.invoke(name, id) != target) fail("Item changed. Review again.")
        }
        aiToolResult(name, args, execute(name, args))
    }
}

@Composable
internal fun AiSettingsPrompt(topic: AiSetting, settings: AiSettings, dismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val stacked = stackAiDialogActions()
    AppAlertDialog(
        onDismissRequest = dismiss,
        stackActions = stacked,
        title = { Text(topic.title()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("ai-setting-prompt"),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                settings.describe(topic, resources).takeIf(String::isNotBlank)?.let { Text(it) }
                if (topic == AiSetting.Permissions) {
                    val status by produceState<com.x500x.cursimple.app.AppPermissionState?>(null, context) {
                        value = withContext(Dispatchers.IO) { runCatching { readPermissionState(context) }.getOrNull() }
                    }
                    status?.let { state ->
                        listOf(
                            R.string.settings_permission_notification to state.notification,
                            R.string.settings_permission_exact_alarm to state.exactAlarm,
                            R.string.settings_permission_full_screen to state.fullScreenIntent,
                            R.string.settings_permission_battery_title to state.batteryOptimizationIgnored,
                            R.string.settings_permission_camera to state.camera,
                            R.string.settings_permission_install to state.installPackages,
                            R.string.settings_dnd_permission_title to state.notificationPolicy,
                            R.string.notice_guide_step_overlay_title to state.overlay,
                            R.string.calendar_export_title to state.calendar,
                        ).forEach { (label, allowed) ->
                            val value = stringResource(if (allowed) R.string.settings_permission_status_on else R.string.settings_permission_status_off)
                            Text("${stringResource(label)}  $value")
                        }
                    }
                }
                Text(stringResource(if (topic == AiSetting.Permissions) R.string.ai_permission_manual else R.string.ai_setting_manual),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = { dismiss(); settings.open(topic) }, modifier = Modifier.aiDialogAction(stacked).testTag("ai-setting-open")) {
                Text(stringResource(when (topic) {
                    AiSetting.Timetables, AiSetting.ImportExport -> R.string.ai_open_page
                    else -> R.string.ai_setting_open
                }))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = dismiss, modifier = Modifier.aiDialogAction(stacked).testTag("ai-setting-cancel")) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
