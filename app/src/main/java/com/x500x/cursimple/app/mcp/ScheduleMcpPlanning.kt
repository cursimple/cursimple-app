package com.x500x.cursimple.app.mcp

import android.content.Context
import com.x500x.cursimple.app.AppContainer
import com.x500x.cursimple.app.util.ScheduleIcsBuilder
import com.x500x.cursimple.app.util.ScheduleShareCodec
import com.x500x.cursimple.app.util.ScheduleSharePayload
import com.x500x.cursimple.app.util.icsTextLabels
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.attendance.AttendanceStatus
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.data.term.planTermCopy
import com.x500x.cursimple.core.data.widget.SlotDraftInput
import com.x500x.cursimple.core.data.widget.buildTimingSlots
import com.x500x.cursimple.core.kernel.model.*
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import com.x500x.cursimple.feature.schedule.computeTermStats
import com.x500x.cursimple.feature.schedule.termLastWeek
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.Instant

private val termName = mapOf("name" to field("string", "Timetable name."))
private val startDate = mapOf("startDate" to field("string", "Term start date YYYY-MM-DD. Null clears it.", nullable = true))
private val dayField = mapOf("date" to field("string", "Calendar date YYYY-MM-DD."))
internal val courseId = mapOf("courseId" to field("string", "Course ID from list_courses."))
private val attendanceKey = mapOf("courseTitle" to field("string", "Course title used by the attendance log."))
private val slotFields = mapOf(
    "startNode" to field("integer", "First period, 1 through 32."),
    "endNode" to field("integer", "Last period, inclusive."),
    "startTime" to field("string", "Start time HH:mm."),
    "endTime" to field("string", "End time HH:mm."),
    "label" to field("string", "Optional slot label."),
)

internal val planningMcpDefinitions = listOf(
    McpToolDefinition("create_term", "Create an empty timetable with an optional start date.", termName + startDate, listOf("name"), write = true),
    McpToolDefinition("update_term", "Rename, archive, set the start date, extra weeks or timing profile for a timetable.",
        termField + termName + startDate + mapOf(
            "archived" to field("boolean", "Set the archived state."),
            "extraWeeks" to field("integer", "Extra teaching weeks, 0 through 60."),
            "timingProfileId" to field("string", "ID from list_timing_profiles. Null clears the binding.", nullable = true),
        ), listOf("termId"), write = true, destructive = true),
    McpToolDefinition("activate_term", "Switch the active timetable.", termField, listOf("termId"), write = true),
    McpToolDefinition("copy_term", "Copy a timetable with the app's course copy rules.", termField + termName + startDate +
        mapOf("keepReminders" to field("boolean", "Keep custom course clock times.")),
        listOf("termId", "name"), write = true),
    McpToolDefinition("merge_terms", "Merge timetables into a new active timetable, aligned by date or teaching week.",
        termName + mapOf(
            "termIds" to textArray("Timetable IDs to merge."),
            "alignment" to field("string", "date or week. Defaults to date."),
            "anchorTermId" to field("string", "Optional anchor from the selected timetables."),
        ), listOf("name", "termIds"), write = true),
    McpToolDefinition("remove_term", "Remove a timetable. At least one timetable must remain.", termField, listOf("termId"), write = true, destructive = true),
    McpToolDefinition("get_term_stats", "Read teaching-week and attendance statistics for a timetable.", termField),
    McpToolDefinition("export_schedule_ics", "Export timetable courses and exams as an iCalendar text file.", termField),
    McpToolDefinition("export_schedule_code", "Export a CurSimple timetable sharing code containing courses and period times.", termField),
    McpToolDefinition("import_schedule_code", "Import a CurSimple share code into a new timetable.",
        termName + mapOf("code" to field("string", "CurSimple CSV1 or CSV2 sharing code.")), listOf("code"), write = true),
    McpToolDefinition("list_timing_profiles", "List period-time profiles and their slots."),
    McpToolDefinition("save_timing_profile", "Create a period-time profile or update one by ID. A new profile is available for binding to a timetable.",
        itemId + termName + mapOf("slots" to field("array", "Period slots.", items = buildJsonObject {
            put("type", "object")
            put("properties", JsonObject(slotFields))
            put("required", JsonArray(listOf("startNode", "endNode", "startTime", "endTime").map(::JsonPrimitive)))
            put("additionalProperties", false)
        })), write = true, destructive = true),
    McpToolDefinition("remove_timing_profile", "Remove an unused period-time profile. At least one profile must remain.",
        itemId, listOf("id"), write = true, destructive = true),
    McpToolDefinition("list_schedule_adjustments", "List temporary cancellations, single-course moves and make-up days for the active timetable.", pageFields),
    McpToolDefinition("move_course_occurrence", "Move a course occurrence in the active timetable to another date or period.",
        courseId + dayField + mapOf(
            "targetDate" to field("string", "Destination date."),
            "startNode" to slotFields.getValue("startNode"),
            "endNode" to slotFields.getValue("endNode"),
        ), listOf("courseId", "date", "targetDate", "startNode", "endNode"), write = true, destructive = true),
    McpToolDefinition("cancel_course_occurrence", "Cancel a single course occurrence on a date in the active timetable.",
        courseId + dayField, listOf("courseId", "date"), write = true, destructive = true),
    McpToolDefinition("set_make_up_day", "Use another day's timetable on a date in the active timetable.",
        dayField + mapOf("sourceDate" to field("string", "The date whose classes should be used.")),
        listOf("date", "sourceDate"), write = true, destructive = true),
    McpToolDefinition("remove_schedule_adjustment", "Remove a temporary override by ID.",
        itemId, listOf("id"), write = true, destructive = true),
    McpToolDefinition("list_holidays", "List effective holidays and make-up workdays in a year.",
        mapOf("year" to field("integer", "Calendar year. Defaults to the current year."))),
    McpToolDefinition("set_holiday", "Add or replace a custom holiday or workday, or clear the custom entry to restore the built-in result.",
        dayField + mapOf(
            "kind" to field("string", "holiday, workday or null to remove the custom entry.", nullable = true),
            "name" to field("string", "Display label."),
        ), listOf("date", "kind"), write = true, destructive = true),
    McpToolDefinition("list_attendance", "Read attendance records and absence allowance for a course.", attendanceKey + pageFields, listOf("courseTitle")),
    McpToolDefinition("set_attendance", "Record attendance or set the absence allowance for a course.",
        attendanceKey + dayField + mapOf(
            "status" to field("string", "present, absent, leave or null to clear. Requires date.", nullable = true),
            "allowance" to field("integer", "Absence allowance 0 through 999, or null to clear.", nullable = true),
        ), listOf("courseTitle"), write = true),
)

internal class ScheduleMcpPlanning(
    private val app: AppContainer,
    private val context: Context,
    private val prefs: DataStoreUserPreferencesRepository,
) {
    private val terms = app.termProfileRepository
    private val timing = app.widgetPreferencesRepository

    suspend fun call(name: String, args: JsonObject): JsonObject = when (name) {
        "create_term", "copy_term", "update_term", "activate_term", "remove_term", "merge_terms" -> editTerms(name, args)
        "get_term_stats" -> stats(args)
        "export_schedule_ics" -> exportIcs(args)
        "export_schedule_code" -> exportShareCode(args)
        "import_schedule_code" -> importShareCode(args)
        "list_timing_profiles" -> Json.encodeToJsonElement(TimingProfileLibrary.serializer(), timing.timingProfileLibraryFlow.first()).jsonObject
        "save_timing_profile", "remove_timing_profile" -> editTiming(name, args)
        "list_holidays", "set_holiday" -> holidays(name, args)
        "list_attendance", "set_attendance" -> attendance(name, args)
        else -> adjustments(name, args)
    }

    private suspend fun editTerms(name: String, args: JsonObject): JsonObject {
        if (name == "create_term") return termResult(terms.createTerm(args.required("name", 120).trim(), args.startDate()))
        if (name == "merge_terms") return merge(args)
        val termId = app.mcpTermId(args)
        val active = terms.activeTermId() == termId
        when (name) {
            "copy_term" -> {
                val title = args.required("name", 120).trim()
                val source = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
                val start = if ("startDate" in args) args.startDate() else source.termStart?.toString()
                val keepReminders = args.boolean("keepReminders") ?: false
                val copied = withContext(NonCancellable) {
                    val term = terms.createTerm(title, start)
                    try {
                        source.timingProfileId?.let { terms.setTermTimingProfile(term.id, it) }
                        terms.setTermExtraWeekCount(term.id, source.extraWeeks)
                        val visibleIds = source.courses.mapTo(hashSetOf(), CourseItem::id)
                        val schedule = source.schedule?.let { old ->
                            old.copy(dailySchedules = old.dailySchedules.map { day ->
                                day.copy(courses = day.courses.filter { it.id in visibleIds })
                            })
                        }
                        val plan = planTermCopy(source.courses, schedule, keepReminders, term.id)
                        app.writeTermCopy(term.id, plan.manualCourses, plan.schedule)
                        currentTerm(term.id)
                    } catch (failure: Exception) {
                        runCatching { terms.deleteTerm(term.id) }.onFailure(failure::addSuppressed)
                        throw failure
                    }
                }
                return termResult(copied)
            }
            "update_term" -> {
                val title = args.string("name", 120)?.trim()
                if (title != null && title.isBlank()) fail("Name cannot be blank.")
                val start = args.startDate()
                val archived = args.boolean("archived")
                if (archived == true && active) fail("Switch to a different timetable before archiving this one.")
                val extraWeeks = args.integer("extraWeeks", 0..60)
                val timingId = args.nullableText("timingProfileId", 160)
                if (timingId != null && timing.timingProfileLibraryFlow.first().entryOf(timingId) == null) fail("Timing profile not found.")
                withContext(NonCancellable) {
                    title?.let { terms.renameTerm(termId, it) }
                    archived?.let { terms.setTermArchived(termId, it) }
                    if ("startDate" in args) terms.setTermStartDate(termId, start)
                    extraWeeks?.let { terms.setTermExtraWeekCount(termId, it) }
                    if ("timingProfileId" in args) terms.setTermTimingProfile(termId, timingId)
                    if (terms.activeTermId() == termId) {
                        if ("startDate" in args) {
                            prefs.setTermStartUserDecided(true)
                            prefs.setTermStartDate(start?.let(::date))
                        }
                        if ("timingProfileId" in args) app.applyActiveTermTimingProfile()
                        app.refreshScheduleMcpOutputs()
                    }
                }
            }
            "activate_term" -> withContext(NonCancellable) {
                if (currentTerm(termId).archived) fail("Unarchive the timetable before activating it.")
                terms.setActiveTerm(termId)
                app.syncActiveTerm()
            }
            "remove_term" -> {
                if (terms.termsFlow.first().size <= 1) fail("Keep at least one timetable.")
                withContext(NonCancellable) {
                    terms.deleteTerm(termId)
                    if (active) app.syncActiveTerm()
                }
                return removed(termId, termId)
            }
        }
        return termResult(currentTerm(termId))
    }

    private suspend fun merge(args: JsonObject): JsonObject {
        val ids = args.textList("termIds").distinct()
        if (ids.size > 20) fail("Select up to 20 timetables.")
        val existing = terms.termsFlow.first().mapTo(hashSetOf(), TermProfile::id)
        if (ids.size < 2 || !existing.containsAll(ids)) fail("Select at least two existing timetables.")
        val anchor = args.string("anchorTermId", 160)
        if (anchor != null && anchor !in ids) fail("The anchor must be one of the selected timetables.")
        val alignment = when (args.string("alignment", 10)) {
            null, "date" -> TermMergeAlignment.ByRealDate
            "week" -> TermMergeAlignment.ByWeekNumber
            else -> fail("alignment must be date or week.")
        }
        val title = args.required("name", 120).trim()
        return withContext(NonCancellable) {
            val id = app.termMerger.merge(ids, title, alignment, anchor) ?: fail("Terms could not be merged.")
            app.syncActiveTerm()
            termResult(currentTerm(id))
        }
    }

    private suspend fun currentTerm(id: String): TermProfile =
        terms.termsFlow.first().firstOrNull { it.id == id } ?: fail("Timetable not found.")

    private suspend fun stats(args: JsonObject): JsonObject {
        val id = app.mcpTermId(args)
        val snapshot = app.readTermSnapshot(id) ?: fail("Timetable not found.")
        val settings = prefs.preferencesFlow.first()
        val stats = computeTermStats(
            courses = snapshot.courses,
            termStart = snapshot.termStart,
            today = LocalDate.now(resolveAppTimeZone(settings.appTimeZoneId)),
            lastWeek = termLastWeek(snapshot.courses, snapshot.extraWeeks, DEFAULT_TERM_WEEK_COUNT).coerceAtMost(520),
            overrides = settings.temporaryScheduleOverrides.takeIf { id == terms.activeTermId() }.orEmpty(),
            holidayCalendar = settings.holidayCalendar,
            attendance = app.attendanceRepository.attendanceFlow.first(),
        )
        return buildJsonObject {
            put("termId", id)
            put("hasStartDate", stats != null)
            if (stats != null) {
                put("totalSessions", stats.totalSessions)
                put("doneSessions", stats.doneSessions)
                put("perWeek", JsonArray(stats.perWeek.map(::JsonPrimitive)))
                put("perDay", JsonArray(stats.perDay.map(::JsonPrimitive)))
                put("earlyMorningSessions", stats.earlyMorningSessions)
                put("eveningSessions", stats.eveningSessions)
                put("attendanceRate", stats.attendanceRate)
                put("attended", stats.attended)
                put("missed", stats.missed)
                put("leave", stats.leave)
                putJsonArray("courses") {
                    stats.courses.forEach { course ->
                        add(buildJsonObject { put("title", course.title); put("total", course.total); put("done", course.done) })
                    }
                }
            }
        }
    }

    private suspend fun editTiming(name: String, args: JsonObject): JsonObject {
        val library = timing.timingProfileLibraryFlow.first()
        val id = args.string("id", 160)
        if (name == "remove_timing_profile") {
            if (library.entryOf(id.orEmpty()) == null) fail("Timing profile not found.")
            if (library.profiles.size <= 1 || terms.termsFlow.first().any { it.timingProfileId == id }) {
                fail("Keep at least one profile and unbind this profile from all timetables first.")
            }
            timing.deleteTimingProfile(id.orEmpty())
            app.refreshScheduleMcpOutputs()
            return buildJsonObject { put("id", id); put("removed", true) }
        }
        val title = args.string("name", 120)?.trim()
        if (title != null && title.isBlank()) fail("Name cannot be blank.")
        val slots = args["slots"]?.let(::parseSlots)
        if (id == null && (title == null || slots == null)) fail("Provide a name and slots to create a profile.")
        val result = timing.saveTimingProfileEntry(id, title, slots) ?: fail("Timing profile not found.")
        app.refreshScheduleMcpOutputs()
        return Json.encodeToJsonElement(TimingProfileEntry.serializer(), result).jsonObject
    }

    private suspend fun exportIcs(args: JsonObject): JsonObject {
        val id = app.mcpTermId(args)
        val term = currentTerm(id)
        val snapshot = app.readTermSnapshot(id) ?: fail("Timetable not found.")
        val start = snapshot.termStart ?: fail("Set the timetable start date before exporting.")
        val active = id == terms.activeTermId()
        val settings = prefs.preferencesFlow.first()
        val profile = timing.timingProfileLibraryFlow.first().entryOf(snapshot.timingProfileId.orEmpty())?.resolveWith(start.toString())
            ?: (if (active) timing.timingProfileFlow.first() else null)
            ?: fail("Bind a period-time profile before exporting.")
        val horizon = start.plusWeeks(104)
        if (snapshot.courses.any { course -> course.weeks.any { it > 104 } }) fail("This timetable spans too many weeks for MCP export.")
        val overrides = settings.temporaryScheduleOverrides.takeIf { active }.orEmpty().filter { rule ->
            listOf(rule.targetDate, rule.sourceDate, rule.startDate, rule.endDate)
                .filter(String::isNotBlank).all { value -> runCatching { LocalDate.parse(value) in start.minusWeeks(1)..horizon }.getOrDefault(false) }
        }
        val result = ScheduleIcsBuilder.build(
            term.name, start, null, snapshot.courses, profile, overrides, resolveAppTimeZone(settings.appTimeZoneId),
            Instant.now(), icsTextLabels(context), settings.holidayCalendar,
            defaultWeekCount = (DEFAULT_TERM_WEEK_COUNT + snapshot.extraWeeks.toLong()).coerceIn(1, 104).toInt(),
        )
        return buildJsonObject {
            put("termId", id)
            put("mimeType", "text/calendar")
            put("content", result.content)
            put("eventCount", result.eventCount)
            put("occurrenceCount", result.occurrenceCount)
            put("skippedCourseCount", result.skipped.size)
        }
    }

    private suspend fun exportShareCode(args: JsonObject): JsonObject {
        val id = app.mcpTermId(args)
        val term = currentTerm(id)
        val snapshot = app.readTermSnapshot(id) ?: fail("Timetable not found.")
        val library = timing.timingProfileLibraryFlow.first()
        val slots = library.entryOf(term.timingProfileId.orEmpty())?.slotTimes
            ?: library.active?.slotTimes?.takeIf { id == terms.activeTermId() }.orEmpty()
        val payload = ScheduleSharePayload(
            termName = term.name,
            termStartDate = term.termStartDate,
            manualCourses = snapshot.courses.filter { !it.hidden && !it.reminderOnly },
            timingSlots = slots,
        )
        val code = ScheduleShareCodec.encode(payload)
        if (code.length > MAX_SHARE_CODE) fail("The timetable exceeds the MCP share-code limit.")
        return buildJsonObject { put("termId", id); put("code", code) }
    }

    private suspend fun importShareCode(args: JsonObject): JsonObject {
        val encoded = args.required("code", MAX_SHARE_CODE)
        val payload = ScheduleShareCodec.decode(encoded).getOrElse { fail("Invalid or oversized CurSimple sharing code.") }
        val title = (args.string("name", 120) ?: payload.termName?.take(120)).orEmpty().trim()
        if (title.isBlank()) fail("Provide a name for the imported timetable.")
        val start = payload.termStartDate?.takeIf(String::isNotBlank)?.let(::date)?.toString()
        val courses = payload.schedule.allCoursesWith(payload.manualCourses).filter { !it.hidden && !it.reminderOnly }
        if (courses.size > 2_000 || payload.timingSlots.size > 128) fail("The sharing code contains too many courses or slots.")
        if (courses.any {
                it.title.isBlank() || it.time.dayOfWeek !in 1..7 || it.time.startNode !in 1..32 ||
                    it.time.endNode !in it.time.startNode..32
            }) fail("The sharing code contains invalid courses.")
        return withContext(NonCancellable) {
            val term = terms.createTerm(title, start)
            var newTimingId: String? = null
            try {
                if (payload.timingSlots.isNotEmpty()) {
                    newTimingId = timing.saveTimingProfileEntry(null, title, payload.timingSlots)?.id
                        ?: fail("Could not save the period-time profile.")
                    terms.setTermTimingProfile(term.id, newTimingId)
                }
                val independent = courses.mapIndexed { index, item ->
                    item.copy(id = "mcp-share-${term.id}-$index")
                }
                app.writeTermCopy(term.id, independent, null)
                termResult(currentTerm(term.id)).also { app.scheduleImports.completed(term.id) }
            } catch (failure: Exception) {
                runCatching { terms.deleteTerm(term.id) }.onFailure(failure::addSuppressed)
                newTimingId?.let { id -> runCatching { timing.deleteTimingProfile(id) }.onFailure(failure::addSuppressed) }
                throw failure
            }
        }
    }

    private suspend fun adjustments(name: String, args: JsonObject): JsonObject {
        val termId = app.activeMcpTermId(args)
        val settings = prefs.preferencesFlow.first()
        if (name == "list_schedule_adjustments") {
            return args.page("adjustments", settings.temporaryScheduleOverrides, ::adjustmentResult, "termId" to JsonPrimitive(termId))
        }
        if (name == "remove_schedule_adjustment") {
            val id = args.required("id", 200)
            prefs.editTemporaryScheduleOverrides { current ->
                if (current.none { it.id == id }) fail("Adjustment not found.")
                current.filterNot { it.id == id }
            }
            app.refreshScheduleMcpOutputs()
            return removed(termId, id)
        }
        val day = date(args.required("date", 10))
        val snapshot = app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val course = if (name == "set_make_up_day") null else
            snapshot.visibleCourse(args.required("courseId", 200)) ?: fail("Visible course not found.")
        var result: TemporaryScheduleOverride? = null
        prefs.editTemporaryScheduleOverrides { current ->
            if (name == "set_make_up_day") {
                val source = date(args.required("sourceDate", 10))
                if (day == source) fail("Select a different source date.")
                val existing = current.lastOrNull { it.type == TemporaryScheduleOverrideType.MakeUp && it.targetDate == day.toString() }
                val rule = TemporaryScheduleOverride(
                    id = existing?.id ?: newId(termId, name, args), targetDate = day.toString(), sourceDate = source.toString(),
                )
                result = rule
                current.filterNot { it.id == rule.id } + rule
            } else {
                checkNotNull(course)
                val scheduled = coursesScheduledOn(day, snapshot.courses, current, settings.holidayCalendar, snapshot.termStart)
                    .firstOrNull { it.id == course.id }
                if (name == "cancel_course_occurrence") {
                    val existing = current.lastOrNull { it.cancelsCourseOn(day, course) }
                    val rule = existing ?: planCancelCourse(day, scheduled ?: fail("Course is not scheduled on that date.")) {
                        newId(termId, name, args)
                    }.upserts.single()
                    result = rule
                    if (existing == null) current + rule else current
                } else {
                    if (scheduled == null) fail("Course is not scheduled on that date.")
                    val target = date(args.required("targetDate", 10))
                    val first = args.integer("startNode", 1..32) ?: fail("startNode is required.")
                    val last = args.integer("endNode", first..32) ?: fail("endNode is required.")
                    val plan = planCourseMove(current, course.id, day, target, first, last, course.time.startNode, course.time.endNode) {
                        newId(termId, name, args)
                    }
                    result = plan.upsert
                    current.filterNot { it.id in plan.removeIds || it.id == plan.upsert?.id } + listOfNotNull(plan.upsert)
                }
            }
        }
        app.refreshScheduleMcpOutputs()
        return buildJsonObject { put("termId", termId); put("adjustment", result?.let(::adjustmentResult) ?: JsonNull) }
    }

    private suspend fun holidays(name: String, args: JsonObject): JsonObject {
        if (name == "set_holiday") {
            val day = date(args.required("date", 10)).toString()
            val label = args.string("name", 120).orEmpty()
            when (args.nullableText("kind", 10)) {
                null -> prefs.removeHolidayCalendarEntry(day)
                "holiday" -> prefs.upsertHolidayCalendarEntry(HolidayCalendarEntry(day, HolidayEntryKind.Holiday, if (label.isBlank()) "Holiday" else label))
                "workday" -> prefs.upsertHolidayCalendarEntry(HolidayCalendarEntry(day, HolidayEntryKind.Workday, if (label.isBlank()) "Workday" else label))
                else -> fail("kind must be holiday, workday or null.")
            }
            app.refreshScheduleMcpOutputs()
            return buildJsonObject { put("date", day); put("updated", true) }
        }
        val settings = prefs.preferencesFlow.first()
        val year = args.integer("year", 1900..9998) ?: LocalDate.now(resolveAppTimeZone(settings.appTimeZoneId)).year
        val calendar = settings.holidayCalendar
        val entries = (0L until LocalDate.of(year, 1, 1).lengthOfYear()).mapNotNull { offset ->
            calendar.entryOn(LocalDate.of(year, 1, 1).plusDays(offset))
        }
        return buildJsonObject {
            put("year", year)
            put("builtInEnabled", calendar.builtInEnabled)
            putJsonArray("entries") {
                entries.forEach { add(Json.encodeToJsonElement(HolidayCalendarEntry.serializer(), it)) }
            }
        }
    }

    private suspend fun attendance(name: String, args: JsonObject): JsonObject {
        val key = memoCourseKey(args.required("courseTitle", 160))
        val repository = app.attendanceRepository
        if (name == "set_attendance") {
            if ("status" !in args && "allowance" !in args) fail("Provide a status or allowance.")
            val day = args.string("date", 10)?.let(::date)
            val allowance = args.integer("allowance", 0..999, nullable = true)
            val status = args.nullableText("status", 12)?.let { value ->
                AttendanceStatus.entries.firstOrNull { it.name.equals(value, true) } ?: fail("Unknown attendance status.")
            }
            if ("status" in args) repository.mark(key, (day ?: fail("date is required with status.")).toString(), status)
            if ("allowance" in args) repository.setAllowance(key, allowance)
            return buildJsonObject { put("courseKey", key); put("updated", true) }
        }
        val attendance = repository.attendanceFlow.first()
        val records = attendance.records.filter { it.courseKey == key }.sortedByDescending { it.date }
        val summary = attendance.summaryOf(key)
        return args.page("records", records, { record ->
            buildJsonObject { put("date", record.date); put("status", record.status.name.lowercase()); put("updatedAt", record.updatedAt) }
        }, "courseKey" to JsonPrimitive(key), "summary" to buildJsonObject {
            put("present", summary.present); put("absent", summary.absent); put("leave", summary.leave)
            put("allowance", summary.allowance); put("remaining", summary.remaining)
        })
    }
}

private const val MAX_SHARE_CODE = 100_000

private fun JsonObject.startDate() = nullableText("startDate", 10)?.let(::date)?.toString()

private fun termResult(term: TermProfile) = buildJsonObject {
    put("id", term.id)
    put("name", term.name)
    put("startDate", term.termStartDate)
    put("archived", term.archived)
    put("timingProfileId", term.timingProfileId)
    put("extraWeeks", term.extraWeekCount)
}

private fun adjustmentResult(rule: TemporaryScheduleOverride) =
    Json.encodeToJsonElement(TemporaryScheduleOverride.serializer(), rule)

private fun parseSlots(value: JsonElement): List<ClassSlotTime> {
    val list = value as? JsonArray ?: fail("slots must be an array.")
    if (list.size !in 1..128) fail("Provide between 1 and 128 slots.")
    val slots = list.map { row ->
        val obj = row as? JsonObject ?: fail("Each slot must be an object.")
        if (obj.keys.any { it !in slotFields }) fail("Unknown slot field.")
        SlotDraftInput(
            startNode = (obj.integer("startNode", 1..32) ?: fail("startNode is required.")).toString(),
            endNode = (obj.integer("endNode", 1..32) ?: fail("endNode is required.")).toString(),
            startTime = obj.required("startTime", 5),
            endTime = obj.required("endTime", 5),
            label = obj.string("label", 120).orEmpty(),
        )
    }
    val result = buildTimingSlots(slots)
    if (!result.isValid) fail("Use nonoverlapping period ranges and valid, ascending clock times for each slot.")
    return result.slots
}
