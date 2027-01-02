package com.x500x.cursimple.app.mcp

import android.content.Context
import com.x500x.cursimple.app.AppContainer
import com.x500x.cursimple.app.TermSnapshot
import com.x500x.cursimple.core.data.term.TermProfile
import com.x500x.cursimple.core.data.visibleTimetableCourses
import com.x500x.cursimple.core.kernel.model.TermTimingProfile
import com.x500x.cursimple.core.kernel.model.TermSchedule
import com.x500x.cursimple.core.data.DataStoreManualCourseRepository
import com.x500x.cursimple.core.data.DataStoreUserPreferencesRepository
import com.x500x.cursimple.core.data.event.DataStoreScheduleEventRepository
import com.x500x.cursimple.core.data.memo.DataStoreMemoRepository
import com.x500x.cursimple.core.data.note.DataStoreCourseNoteRepository
import com.x500x.cursimple.core.kernel.model.allCoursesWith
import com.x500x.cursimple.core.kernel.model.CourseCategory
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.core.kernel.model.occurrencesOn
import com.x500x.cursimple.core.kernel.model.occurrencesByDay
import com.x500x.cursimple.core.kernel.model.CourseOccurrenceIndex
import com.x500x.cursimple.core.kernel.model.resolveWith
import com.x500x.cursimple.core.kernel.model.resolveTermWeekNumber
import com.x500x.cursimple.core.kernel.model.scheduledCourseOccurrencesOn
import com.x500x.cursimple.core.kernel.time.BeijingTime
import com.x500x.cursimple.core.kernel.time.resolveAppTimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

internal data class TimetableContent(
    val term: TermProfile,
    val active: Boolean,
    val snapshot: TermSnapshot,
    val timing: TermTimingProfile?,
    val events: List<ScheduleEvent>,
)

internal class ScheduleMcpTools(
    private val app: AppContainer,
    context: Context,
    private val courses: DataStoreManualCourseRepository,
    private val events: DataStoreScheduleEventRepository,
    courseNotes: DataStoreCourseNoteRepository,
    memos: DataStoreMemoRepository,
    preferences: DataStoreUserPreferencesRepository,
) {
    private val writes = Mutex()
    private val library = ScheduleMcpLibrary(app, courses, events, courseNotes)
    private val memo = ScheduleMcpMemos(app, context, memos)
    private val planning = ScheduleMcpPlanning(app, context, preferences)
    private val reminders = ScheduleMcpReminders(app)

    suspend fun call(name: String, args: JsonObject, writable: () -> Boolean): JsonObject {
        val tool = scheduleMcpToolsByName[name] ?: fail("Unknown tool.")
        app.bootstrapJob.join()
        return if (tool.write) {
            writes.withLock {
                if (!writable()) fail("Write access is disabled in CurSimple.")
                dispatch(name, args)
            }
        } else dispatch(name, args)
    }

    private suspend fun dispatch(name: String, args: JsonObject): JsonObject =
        when (name) {
            "list_terms" -> listTerms()
            "get_schedule" -> getSchedule(args)
            "list_courses" -> listCourses(args)
            "add_courses" -> addCourses(args)
            "add_course", "update_course", "remove_course" -> changeCourse(name, args)
            "add_event", "update_event", "remove_event" -> changeEvent(name, args)
            else -> when {
                libraryMcpDefinitions.any { it.name == name } -> library.call(name, args)
                memoMcpDefinitions.any { it.name == name } -> memo.call(name, args)
                planningMcpDefinitions.any { it.name == name } -> planning.call(name, args)
                reminderMcpDefinitions.any { it.name == name } -> reminders.call(name, args)
                else -> fail("Unknown tool: $name")
            }
        }

    private suspend fun listTerms(): JsonObject {
        val active = app.termProfileRepository.activeTermId()
        val terms = app.termProfileRepository.termsFlow.first()
        return buildJsonObject {
            put("activeTermId", active)
            putJsonArray("terms") {
                terms.forEach { term ->
                    add(buildJsonObject {
                        put("id", term.id)
                        put("name", term.name)
                        put("startDate", term.termStartDate)
                        put("archived", term.archived)
                        put("timingProfileId", term.timingProfileId)
                        put("extraWeeks", term.extraWeekCount)
                    })
                }
            }
        }
    }

    suspend fun timetable(id: String): TimetableContent {
        val term = app.readTermProfile(id) ?: fail("Timetable not found.")
        val snapshot = app.readTermSnapshot(term)
        val active = id == app.termProfileRepository.activeTermId()
        val library = app.widgetPreferencesRepository.timingProfileLibraryFlow.first()
        val timing = library.profiles.firstOrNull { it.id == snapshot.timingProfileId }
            ?.resolveWith(snapshot.termStart?.toString().orEmpty())
            ?: if (active) app.widgetPreferencesRepository.timingProfileFlow.first() else null
        return TimetableContent(term, active, snapshot, timing, events.eventsFor(id))
    }

    suspend fun appendReviewedCourses(expected: TimetableContent, selected: List<CourseItem>): Int = writes.withLock {
        val id = expected.term.id
        if (timetable(id) != expected) fail("The timetable changed. Preview it again.")
        val wasEmpty = visibleTimetableCourses(expected.snapshot.schedule, expected.snapshot.manualCourses).isEmpty()
        val added = courses.appendDistinctCoursesFor(id, selected, expected.snapshot.manualCourses)
        if (added > 0) {
            if (expected.active) app.refreshScheduleMcpOutputs()
            app.scheduleImports.completedIncremental(id, wasEmpty)
        }
        added
    }

    suspend fun createReviewedTerm(name: String, reference: TimetableContent, schedule: TermSchedule) = writes.withLock {
        if (timetable(reference.term.id) != reference) fail("The timetable changed. Preview it again.")
        app.createRecognizedTerm(name, schedule, reference.snapshot.termStart, reference.term.timingProfileId)
    }

    private suspend fun getSchedule(args: JsonObject): JsonObject {
        val id = app.mcpTermId(args)
        val content = timetable(id)
        val snapshot = content.snapshot
        val prefs = app.userPreferencesRepository.preferencesFlow.first()
        val zone = resolveAppTimeZone(prefs.appTimeZoneId)
        val days = args.integer("days", 1..14) ?: 1
        val today = BeijingTime.today(zone)
        val date = args.string("date", 10)?.let(::date) ?: today
        val overrides = prefs.temporaryScheduleOverrides.takeIf { content.active }.orEmpty()
        val courseIndex = if (days == 1) null else CourseOccurrenceIndex(
            snapshot.courses, content.timing, snapshot.termStart, overrides, prefs.holidayCalendar,
        )
        val dailyEvents = if (days == 1) null else content.events.occurrencesByDay(date, days)
        return buildJsonObject {
            put("termId", id)
            put("timeZone", zone.id)
            put("termStartMissing", snapshot.termStart == null)
            putJsonArray("days") {
                repeat(days) { index ->
                    val day = date.plusDays(index.toLong())
                    val occurrences = courseIndex?.on(day) ?: scheduledCourseOccurrencesOn(day, snapshot.courses, content.timing, snapshot.termStart,
                        overrides, prefs.holidayCalendar)
                    add(buildJsonObject {
                        put("date", day.toString())
                        put("week", snapshot.termStart?.let { resolveTermWeekNumber(it, day) })
                        put("courses", JsonArray(occurrences.map { lesson ->
                            buildJsonObject {
                                put("id", lesson.course.id)
                                put("title", lesson.title)
                                put("teacher", lesson.teacher)
                                put("location", lesson.location)
                                put("category", lesson.course.category.name.lowercase())
                                put("startNode", lesson.course.time.startNode)
                                put("endNode", lesson.course.time.endNode)
                                put("startTime", lesson.start?.toString())
                                put("endTime", lesson.end?.toString())
                                put("sourceDate", lesson.sourceDate.toString())
                            }
                        }))
                        val events = dailyEvents?.get(index) ?: content.events.occurrencesOn(day)
                        put("events", JsonArray(events.map(::eventResult)))
                    })
                }
            }
        }
    }

    private suspend fun listCourses(args: JsonObject): JsonObject {
        val id = app.mcpTermId(args)
        val snapshot = app.readTermSnapshot(id) ?: fail("Timetable not found.")
        val query = args.string("query", 120)?.trim().orEmpty()
        val day = args.integer("dayOfWeek", 1..7)
        val offset = args.integer("offset", 0..100_000) ?: 0
        val limit = args.integer("limit", 1..100) ?: 50
        val pluginIds = snapshot.schedule?.dailySchedules.orEmpty().flatMap { it.courses }.mapTo(hashSetOf(), CourseItem::id)
        val matching = snapshot.courses.filter { course ->
            !course.hidden && !course.reminderOnly && (day == null || course.time.dayOfWeek == day) &&
                (query.isEmpty() || course.title.contains(query, true) || course.teacher.contains(query, true) ||
                    course.location.contains(query, true) || course.weekTitles.values.any { it.contains(query, true) } ||
                    course.weekTeachers.values.any { it.contains(query, true) } || course.weekLocations.values.any { it.contains(query, true) })
        }.sortedWith(compareBy({ it.time.dayOfWeek }, { it.time.startNode }, { it.title }, { it.id }))
        return buildJsonObject {
            put("termId", id)
            put("total", matching.size)
            if (offset + limit < matching.size) put("nextOffset", offset + limit)
            put("courses", JsonArray(matching.drop(offset).take(limit).map { course ->
                JsonObject(courseResult(course) + mapOf(
                    "editable" to JsonPrimitive(true),
                    "source" to JsonPrimitive(if (course.id in pluginIds) "synced" else "manual"),
                ))
            }))
        }
    }

    private suspend fun addCourses(args: JsonObject): JsonObject {
        val termId = app.mcpTermId(args)
        val snapshot = app.readTermSnapshot(termId)
        val wasEmpty = visibleTimetableCourses(snapshot?.schedule, snapshot?.manualCourses.orEmpty()).isEmpty()
        val batchId = newId(termId, "add_courses", args)
        val drafts = args.courseDrafts(batchId)
        val created = courses.appendDistinctCoursesFor(termId, drafts)
        if (created > 0) {
            app.refreshScheduleMcpOutputs()
            app.scheduleImports.completedIncremental(termId, wasEmpty)
        }

        return buildJsonObject {
            put("termId", termId)
            put("createdCount", created)
            put("ids", JsonArray(drafts.map { JsonPrimitive(it.id) }))
        }
    }

    private suspend fun changeCourse(name: String, args: JsonObject): JsonObject {
        val termId = app.mcpTermId(args)
        val id = if (name == "add_course") newId(termId, name, args) else args.required("id", 200)
        val snapshot = if (name == "add_course") null else app.readTermSnapshot(termId) ?: fail("Timetable not found.")
        val synced = snapshot?.schedule.allCoursesWith(emptyList()).firstOrNull { it.id == id }
        return when (name) {
            "add_course" -> {
                val draft = args.courseDraft(id)
                val created = courses.appendDistinctCoursesFor(termId, listOf(draft)) == 1
                val stored = if (created) draft else courses.coursesFor(termId).firstOrNull { it.id == id }
                    ?: fail("Course no longer exists.")
                if (created) app.refreshScheduleMcpOutputs()
                changeResult(termId, courseResult(stored), "created", created)
            }
            "update_course" -> {
                val course = courses.editCourseFor(termId, id, fallback = synced) { current ->
                    current.takeUnless { it.hidden || it.reminderOnly }?.let(args::applyCourse)
                } ?: fail("Visible course not found.")
                if (termId == app.termProfileRepository.activeTermId()) app.refreshScheduleMcpOutputs(course)
                changeResult(termId, courseResult(course), "updated", true)
            }
            else -> {
                if (synced != null) {
                    snapshot?.visibleCourse(id) ?: fail("Visible course not found.")
                    courses.removeFromLibrary(termId, setOf(id), listOf(synced))
                } else if (!courses.removeCourseFor(termId, id, visibleOnly = true)) {
                    fail("Visible course not found.")
                }
                app.refreshScheduleMcpOutputs()
                JsonObject(removed(termId, id) + ("hidden" to JsonPrimitive(synced != null)))
            }
        }
    }

    private suspend fun changeEvent(name: String, args: JsonObject): JsonObject {
        val termId = app.mcpTermId(args)
        val id = if (name == "add_event") newId(termId, name, args) else args.required("id", 200)
        return when (name) {
            "add_event" -> {
                val event = args.applyEvent(ScheduleEvent(id, "", "", "", ""))
                val created = events.upsertFor(termId, event, insertOnly = true)
                val stored = if (created) event else events.eventsFor(termId).firstOrNull { it.id == id }
                    ?: fail("Event no longer exists.")
                changeResult(termId, eventResult(stored), "created", created)
            }
            "update_event" -> {
                val stored = events.editUnownedEventFor(termId, id, args::applyEvent)
                    ?: fail("Editable event not found.")
                changeResult(termId, eventResult(stored), "updated", true)
            }
            else -> {
                events.editUnownedEventFor(termId, id) { null } ?: fail("Editable event not found.")
                removed(termId, id)
            }
        }
    }
}

internal class McpToolFailure(message: String) : IllegalArgumentException(message)

internal fun fail(message: String): Nothing = throw McpToolFailure(message)

private fun JsonObject.courseDraft(id: String) = applyCourse(CourseItem(id, "", time = CourseTimeSlot(0, 0, 0)))

private fun JsonObject.courseDrafts(batchId: String): List<CourseItem> {
    val entries = get("courses") as? JsonArray ?: fail("courses must be an array.")
    if (entries.size !in 1..100) fail("Provide between 1 and 100 courses.")
    return entries.mapIndexed { index, item ->
        val row = item as? JsonObject ?: fail("Each course must be an object.")
        if (row.keys.any { it !in importCourseFields }) fail("Unknown field in course ${index + 1}.")
        row.courseDraft("$batchId-$index")
    }
}

private fun JsonObject.applyCourse(course: CourseItem): CourseItem {
    val title = string("title", 160)?.trim() ?: course.title
    if (title.isBlank()) fail("title is required.")
    val day = integer("dayOfWeek", 1..7) ?: course.time.dayOfWeek
    val start = integer("startNode", 1..32) ?: course.time.startNode
    val end = integer("endNode", 1..32) ?: course.time.endNode
    if (day !in 1..7 || start !in 1..32 || end !in start..32) fail("Provide a weekday and a valid period range.")
    val weeks = get("weeks")?.let { value ->
        val list = value as? JsonArray ?: fail("weeks must be an array.")
        if (list.size > 60) fail("weeks is too long.")
        list.map { item ->
            (item as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.intOrNull?.takeIf { it in 1..60 }
                ?: fail("Weeks must be integers from 1 to 60.")
        }.distinct().sorted()
    } ?: course.weeks
    val category = when (string("category", 12)) {
        null -> course.category
        "course" -> CourseCategory.Course
        "exam" -> CourseCategory.Exam
        else -> fail("category must be course or exam.")
    }
    val startTime = if (containsKey("startTime")) clock(string("startTime", 5)) else course.reminderStartTime
    val endTime = if (containsKey("endTime")) clock(string("endTime", 5)) else course.reminderEndTime
    if ((startTime == null) != (endTime == null) || (startTime != null && endTime != null && startTime >= endTime)) {
        fail("Provide both clock times in ascending order, or clear both.")
    }
    return course.copy(title = title, teacher = string("teacher", 120) ?: course.teacher,
        location = string("location", 160) ?: course.location, weeks = weeks, category = category,
        weekTitles = weekFields("weekTitles", course.weekTitles, 160),
        weekTeachers = weekFields("weekTeachers", course.weekTeachers, 120),
        weekLocations = weekFields("weekLocations", course.weekLocations, 160),
        time = CourseTimeSlot(day, start, end), reminderStartTime = startTime, reminderEndTime = endTime)
}

internal fun JsonObject.weekFields(key: String, current: Map<Int, String>, limit: Int): Map<Int, String> {
    val input = get(key) ?: return current
    val weeks = input as? JsonObject ?: fail("$key must be an object.")
    if (weeks.size > 60) fail("$key contains too many weeks.")
    return current.toMutableMap().apply {
        weeks.keys.forEach { raw ->
            val week = raw.toIntOrNull()?.takeIf { it in 1..60 && it.toString() == raw } ?: fail("Use a week number from 1 to 60 in $key.")
            val value = weeks.string(raw, limit)?.trim().orEmpty()
            if (value.isEmpty()) remove(week) else put(week, value)
        }
    }
}

private fun JsonObject.applyEvent(event: ScheduleEvent): ScheduleEvent {
    val selected = if ("weekDates" in this) textList("weekDates").map { date(it).toString() }.distinct().sorted() else null
    val onDate = selected?.firstOrNull() ?: string("date", 10)?.let(::date)?.toString() ?: event.date
    val start = clock(string("startTime", 5)) ?: event.startTime
    val end = clock(string("endTime", 5)) ?: event.endTime
    val repeat = (boolean("repeatWeekly") ?: event.repeatWeekly) && selected.isNullOrEmpty()
    val dateChanged = event.date != onDate
    val until = if (containsKey("repeatUntil")) string("repeatUntil", 10)?.let(::date)?.toString() else event.repeatUntil
    if (repeat && until != null && until < onDate) fail("repeatUntil must be on or after date.")
    val updated = event.copy(
        title = string("title", 160)?.trim() ?: event.title, date = onDate,
        startTime = start, endTime = end, location = string("location", 160) ?: event.location,
        note = string("note", 1600) ?: event.note, repeatWeekly = repeat,
        repeatUntil = until.takeIf { repeat },
        weekDates = selected ?: if (dateChanged || containsKey("repeatWeekly")) emptyList() else event.weekDates,
        reminderMinutes = if ("reminderMinutes" in this) integer("reminderMinutes", 0..720, nullable = true) else event.reminderMinutes,
    )
    if (!updated.isValid) fail("Provide a title, date and an ascending clock range.")
    return updated
}

internal fun courseResult(course: CourseItem): JsonObject = buildJsonObject {
    put("id", course.id)
    put("title", course.title)
    put("teacher", course.teacher)
    put("location", course.location)
    put("dayOfWeek", course.time.dayOfWeek)
    put("startNode", course.time.startNode)
    put("endNode", course.time.endNode)
    put("startTime", course.reminderStartTime)
    put("endTime", course.reminderEndTime)
    put("category", course.category.name.lowercase())
    put("weeks", JsonArray(course.weeks.map(::JsonPrimitive)))
    put("weekLocations", JsonObject(course.weekLocations.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value) }))
    put("weekTeachers", JsonObject(course.weekTeachers.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value) }))
    put("weekTitles", JsonObject(course.weekTitles.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value) }))
}

internal fun eventResult(event: ScheduleEvent): JsonObject = buildJsonObject {
    put("id", event.id)
    put("title", event.title)
    put("date", event.date)
    put("startTime", event.startTime)
    put("endTime", event.endTime)
    put("location", event.location)
    put("note", event.note)
    put("repeatWeekly", event.repeatWeekly)
    put("repeatUntil", event.repeatUntil)
    put("weekDates", JsonArray(event.weekDates.map(::JsonPrimitive)))
    put("editable", event.source == null)
    put("source", if (event.source == null) "manual" else "plugin")
    put("reminderMinutes", event.reminderMinutes)
}

internal fun changeResult(termId: String, item: JsonObject, action: String, changed: Boolean) = buildJsonObject {
    put("termId", termId)
    put(action, changed)
    put("item", item)
}

internal fun removed(termId: String, id: String) = buildJsonObject {
    put("termId", termId)
    put("id", id)
    put("removed", true)
}

internal fun newId(termId: String, name: String, args: JsonObject): String {
    val requestId = args.string("requestId", 100)?.takeIf { it.isNotBlank() }
    val uuid = if (requestId == null) UUID.randomUUID()
    else UUID.nameUUIDFromBytes("$termId\n$name\n$requestId".encodeToByteArray())
    return "mcp-$uuid"
}

internal fun date(value: String): LocalDate =
    runCatching { LocalDate.parse(value) }.getOrNull()?.takeIf { it.year in 1900..9998 } ?: fail("Use date YYYY-MM-DD.")

internal fun clock(value: String?): String? {
    if (value == null) return null
    if (value.length != 5) fail("Use clock time HH:mm.")
    return runCatching { LocalTime.parse(value) }.getOrNull()?.toString() ?: fail("Use clock time HH:mm.")
}

internal fun JsonObject.required(key: String, limit: Int): String =
    string(key, limit)?.takeIf { it.isNotBlank() } ?: fail("$key is required.")

internal fun JsonObject.string(key: String, limit: Int): String? {
    val value = get(key) ?: return null
    if (value == JsonNull && key in setOf("startTime", "endTime", "repeatUntil")) return null
    return (value as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
        ?.takeIf { it.length <= limit && it.none { char -> char.isISOControl() && char !in "\n\r\t" } }
        ?: fail("$key must be a string of at most $limit characters.")
}

internal fun JsonObject.integer(key: String, range: IntRange, nullable: Boolean = false): Int? = get(key)?.let {
    if (nullable && it == JsonNull) return@let null
    (it as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.intOrNull?.takeIf { value -> value in range }
        ?: fail("$key must be an integer from ${range.first} to ${range.last}.")
}

internal fun JsonObject.boolean(key: String): Boolean? = get(key)?.let {
    (it as? JsonPrimitive)?.takeUnless(JsonPrimitive::isString)?.booleanOrNull ?: fail("$key must be a boolean.")
}
