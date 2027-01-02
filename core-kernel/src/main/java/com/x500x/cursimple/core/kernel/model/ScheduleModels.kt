package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class CourseTimeSlot(
    @SerialName("dayOfWeek") val dayOfWeek: Int,
    @SerialName("startNode") val startNode: Int,
    @SerialName("endNode") val endNode: Int,
)

@Serializable
enum class CourseCategory {
    @SerialName("course")
    Course,

    @SerialName("exam")
    Exam,
}

@Serializable
data class CourseItem(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("teacher") val teacher: String = "",
    @SerialName("location") val location: String = "",
    /** Sparse per-week locations override [location]; missing legacy data defaults empty. */
    @SerialName("weekLocations") val weekLocations: Map<Int, String> = emptyMap(),
    @SerialName("weeks") val weeks: List<Int> = emptyList(),
    @SerialName("category") val category: CourseCategory = CourseCategory.Course,
    @SerialName("time") val time: CourseTimeSlot,
    @SerialName("reminderOnly") val reminderOnly: Boolean = false,
    @SerialName("slotLabelOverride") val slotLabelOverride: String? = null,
    /**
     * Typed clock times. Placeholders always use them; a course with both set in order takes
     * them over its periods' times (see [typedClock]).
     */
    @SerialName("reminderStartTime") val reminderStartTime: String? = null,
    @SerialName("reminderEndTime") val reminderEndTime: String? = null,
    /**
     * Manual tombstones override plugin courses by ID; [mergeCourseSources] filters them
     * consistently.
     */
    @SerialName("hidden") val hidden: Boolean = false,
    /**
     * Plugin-defined additional fields keep their supplied labels and order; legacy data
     * defaults empty.
     */
    @SerialName("details") val details: List<CourseDetailField> = emptyList(),
    /** Sparse per-week teachers override [teacher]; legacy data keeps the default. */
    @SerialName("weekTeachers") val weekTeachers: Map<Int, String> = emptyMap(),
    /** Sparse per-week titles override [title]; legacy data keeps the default. */
    @SerialName("weekTitles") val weekTitles: Map<Int, String> = emptyMap(),
    /**
     * A permanently deleted tombstone still masks its plugin course but leaves the restoration
     * list; removing it instead would let the next sync bring the course back.
     */
    @SerialName("purged") val purged: Boolean = false,
    /** Own fill color (ARGB); null follows the palette or a color picked in the course detail. */
    @SerialName("colorArgb") val colorArgb: Long? = null,
    /** With [colorArgb]: blend from the fill to this color, top to bottom. */
    @SerialName("colorEndArgb") val colorEndArgb: Long? = null,
    /** Outline color (ARGB); null draws no outline. */
    @SerialName("borderArgb") val borderArgb: Long? = null,
    /** Set by the host when a user saves a reviewed image-recognition result. */
    @SerialName("aiRecognized") val aiRecognized: Boolean = false,
    /** Original course name when the user edited one slot independently, even after a rename. */
    @SerialName("variantOf") val variantOf: String? = null,
) {
    @Transient internal val parsedClock = parseCourseClock(reminderStartTime, reminderEndTime)

    /** Short week lists stay a linear scan. [copy] rebuilds this, so a set is only cheaper once the list grows. */
    @Transient internal val activeWeekSet: Set<Int>? = if (weeks.size < 6) null else weeks.toHashSet()
}

@Serializable
data class CourseDetailField(
    @SerialName("label") val label: String,
    @SerialName("value") val value: String,
)

@Serializable
data class DailySchedule(
    @SerialName("dayOfWeek") val dayOfWeek: Int,
    @SerialName("courses") val courses: List<CourseItem> = emptyList(),
)

@Serializable
data class TermSchedule(
    @SerialName("termId") val termId: String,
    @SerialName("updatedAt") val updatedAt: String,
    @SerialName("dailySchedules") val dailySchedules: List<DailySchedule> = emptyList(),
    /** Assigned by the host after plugin execution, never inherited from shared imports. */
    @SerialName("sourcePluginId") val sourcePluginId: String? = null,
    /** Display name of the plugin that produced this timetable; kept when shared, unlike the id. */
    @SerialName("sourceName") val sourceName: String? = null,
    /** User-confirmed legacy display binding; it does not claim recorded plugin execution. */
    @SerialName("legacyDisplayPluginId") val legacyDisplayPluginId: String? = null,
    @SerialName("externalImport") val externalImport: Boolean = false,
)

fun TermSchedule.asExternalImport(): TermSchedule = copy(sourcePluginId = null, legacyDisplayPluginId = null, externalImport = true)

fun TermSchedule.coursesOfDay(dayOfWeek: Int): List<CourseItem> {
    return dailySchedules.firstOrNull { it.dayOfWeek == dayOfWeek }?.courses.orEmpty()
}

fun CourseItem.isReminderOnly(): Boolean = reminderOnly

/** Use a nonblank per-week location, otherwise default [location]. */
fun CourseItem.locationForWeek(week: Int?): String =
    week?.let { weekLocations[it] }?.takeIf { it.isNotBlank() } ?: location

fun CourseItem.teacherForWeek(week: Int?): String =
    week?.let { weekTeachers[it] }?.takeIf { it.isNotBlank() } ?: teacher

fun CourseItem.titleForWeek(week: Int?): String =
    week?.let { weekTitles[it] }?.takeIf { it.isNotBlank() } ?: title

fun List<CourseItem>.visibleScheduleCourses(): List<CourseItem> =
    filterNot { it.reminderOnly }

/**
 * Manual courses override plugin courses by ID. Every consumer must merge sources to avoid
 * duplicate edited courses and reminders.
 */
fun mergeCourseSources(
    pluginCourses: List<CourseItem>,
    manualCourses: List<CourseItem>,
): List<CourseItem> {
    if (manualCourses.isEmpty()) return pluginCourses
    val overriddenIds = manualCourses.mapTo(HashSet(manualCourses.size)) { it.id }
    return buildList(pluginCourses.size + manualCourses.size) {
        for (course in pluginCourses) if (!course.hidden && course.id !in overriddenIds) add(course)
        for (course in manualCourses) if (!course.hidden) add(course)
    }
}

/** Retain deleted-course tombstones for restoration UI. */
fun List<CourseItem>.hiddenCourses(): List<CourseItem> = filter { it.hidden && !it.purged }

/** Nullable-schedule convenience for [mergeCourseSources]. */
fun TermSchedule?.allCoursesWith(manualCourses: List<CourseItem>): List<CourseItem> {
    val days = this?.dailySchedules
    if (days.isNullOrEmpty()) return if (manualCourses.isEmpty()) emptyList() else manualCourses.filterNot { it.hidden }
    if (manualCourses.isEmpty()) return days.flatMap { it.courses }
    val overriddenIds = manualCourses.mapTo(HashSet(manualCourses.size)) { it.id }
    return buildList {
        for (day in days) for (course in day.courses) if (!course.hidden && course.id !in overriddenIds) add(course)
        for (course in manualCourses) if (!course.hidden) add(course)
    }
}

private val coursePeriodOrder = compareBy<CourseItem> { it.time.startNode }
    .thenBy { it.time.endNode }
    .thenBy { it.title }

fun groupCourses(courses: List<CourseItem>): List<DailySchedule> =
    courses.groupByTo(sortedMapOf()) { it.time.dayOfWeek }.map { (day, items) ->
        items.sortWith(coursePeriodOrder)
        DailySchedule(day, items)
    }

