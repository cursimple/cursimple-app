package com.x500x.cursimple.app.mcp

import com.x500x.cursimple.app.AppContainer
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.findSlot
import com.x500x.cursimple.core.kernel.model.typedClock
import com.x500x.cursimple.core.reminder.model.ReminderRule
import com.x500x.cursimple.feature.schedule.buildCourseReminderRule
import com.x500x.cursimple.feature.schedule.buildExamReminderRule
import com.x500x.cursimple.feature.schedule.isCourseReminderRule
import com.x500x.cursimple.feature.schedule.isExamReminderRule
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*
import java.time.OffsetDateTime

internal val reminderMcpDefinitions = listOf(
    McpToolDefinition("list_course_reminders", "List reminders attached to courses and exams in the active timetable.", pageFields),
    McpToolDefinition("set_course_reminder", "Create or update a course or exam reminder in the active timetable.",
        courseId + mapOf(
            "advanceMinutes" to field("integer", "Minutes before class, 0 through 720. Defaults to 10 for a new reminder."),
            "enabled" to field("boolean", "Enable or pause the reminder."),
        ), listOf("courseId"), write = true),
    McpToolDefinition("remove_course_reminder", "Delete an active timetable course or exam reminder by rule ID.",
        itemId, listOf("id"), write = true, destructive = true),
)

internal class ScheduleMcpReminders(private val app: AppContainer) {
    suspend fun call(name: String, args: JsonObject): JsonObject {
        val termId = app.activeMcpTermId(args)
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val pluginId = app.scheduleRepository.lastPluginIdFlow.first()
        val courseIds = snapshot.courses.mapTo(hashSetOf()) { it.id }
        val coordinator = app.reminderCoordinator
        val rules = coordinator.getRules().filter {
            it.pluginId == pluginId && it.courseId in courseIds && (it.isCourseReminderRule() || it.isExamReminderRule())
        }
        if (name == "list_course_reminders") {
            return args.page("reminders", rules, ::reminderResult, "termId" to JsonPrimitive(termId))
        }
        if (name == "remove_course_reminder") {
            val id = args.required("id", 200)
            if (rules.none { it.ruleId == id }) fail("Course reminder not found.")
            coordinator.deleteRule(id)
            app.refreshScheduleMcpOutputs()
            return removed(termId, id)
        }
        val course = snapshot.visibleCourse(args.required("courseId", 200)) ?: fail("Visible course not found.")
        val existing = rules.firstOrNull { it.courseId == course.id }
        val enabled = args.boolean("enabled") ?: existing?.enabled ?: true
        val advance = args.integer("advanceMinutes", 0..720) ?: existing?.advanceMinutes ?: 10
        if (enabled && course.typedClock() == null && app.widgetPreferencesRepository.timingProfileFlow.first()
                ?.findSlot(course.time.startNode, course.time.endNode) == null
        ) fail("Set the course clock time or configure its periods first.")
        val now = OffsetDateTime.now().toString()
        val id = existing?.ruleId ?: newId(termId, "$name:${course.id}", args)
        val rule = if (course.category == CourseCategory.Exam) {
            buildExamReminderRule(existing, course, pluginId, advance, existing?.ringtoneUri, now, id)
        } else {
            buildCourseReminderRule(existing, course, pluginId, advance, existing?.ringtoneUri, now, id)
        }
        coordinator.saveRule(rule.copy(enabled = enabled, mutedCourseIds = rule.mutedCourseIds - course.id))
        val saved = if (enabled) rule.copy(enabled = true) else coordinator.setRuleEnabled(id, false) ?: fail("Course reminder not found.")
        app.refreshScheduleMcpOutputs()
        return reminderResult(saved)
    }
}

private fun reminderResult(rule: ReminderRule) = buildJsonObject {
    put("id", rule.ruleId)
    put("courseId", rule.courseId)
    put("name", rule.displayName)
    put("advanceMinutes", rule.advanceMinutes)
    put("enabled", rule.enabled)
    put("category", if (rule.isExamReminderRule()) "exam" else "course")
}
