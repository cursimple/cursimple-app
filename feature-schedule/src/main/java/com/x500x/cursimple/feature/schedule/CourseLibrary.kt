package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.CourseTimeSlot
import com.x500x.cursimple.core.kernel.model.locationForWeek
import com.x500x.cursimple.core.kernel.model.teacherForWeek
import com.x500x.cursimple.core.kernel.model.titleForWeek

internal enum class CourseSource { Plugin, Manual }

internal data class CourseLibraryEntry(
    val course: CourseItem,
    val source: CourseSource,
    val overridesPlugin: Boolean = false,
    val importOrigin: ScheduleImportOrigin = ScheduleImportOrigin.Generic,
) {
    val sourceKind = resolveCourseDetailSourceKind(
        manual = source == CourseSource.Manual,
        pluginOverride = overridesPlugin,
        aiRecognized = course.aiRecognized,
        importOrigin = importOrigin,
    )
    val titles = if (course.weekTitles.isEmpty()) setOf(course.title.trim()) else buildSet {
        add(course.title.trim())
        course.weekTitles.keys.forEach { week ->
            if (course.weeks.isEmpty() || week in course.weeks) add(course.titleForWeek(week).trim())
        }
    }
    val editable: Boolean get() = true

    /**
     * Restore plugin data by removing its manual override; plugin originals persist across
     * sync.
     */
    val removable: Boolean get() = source == CourseSource.Manual && !overridesPlugin

    val restorable: Boolean get() = overridesPlugin
}

internal enum class CourseSortMode { ByWeekday, ByTitle }

internal data class CourseLibraryFilters(
    val weekdays: Set<Int> = emptySet(),
    val titles: Set<String> = emptySet(),
    val sources: Set<CourseDetailSourceKind> = emptySet(),
) : java.io.Serializable {
    val active get() = weekdays.isNotEmpty() || titles.isNotEmpty() || sources.isNotEmpty()

    fun matches(entry: CourseLibraryEntry): Boolean =
        (weekdays.isEmpty() || entry.course.time.dayOfWeek in weekdays) &&
            (sources.isEmpty() || entry.sourceKind in sources) &&
            (titles.isEmpty() || entry.titles.any { it in titles })
}

/**
 * Merge sources for display, excluding reminder placeholders and tracking overridden originals
 * for restoration.
 */
internal fun buildCourseLibrary(
    pluginCourses: List<CourseItem>,
    manualCourses: List<CourseItem>,
    importOrigin: ScheduleImportOrigin = ScheduleImportOrigin.Generic,
): List<CourseLibraryEntry> {
    val hiddenIds = hashSetOf<String>()
    val manual = linkedMapOf<String, CourseItem>()
    for (course in manualCourses) {
        if (course.hidden || course.purged || course.reminderOnly) hiddenIds.add(course.id)
        else manual.putIfAbsent(course.id, course)
    }
    val pluginIds = HashSet<String>(pluginCourses.size)
    return buildList(pluginCourses.size + manual.size) {
        for (course in pluginCourses) {
            if (course.hidden || course.purged || course.reminderOnly || course.id in hiddenIds) continue
            if (pluginIds.add(course.id) && course.id !in manual) {
                add(CourseLibraryEntry(course, CourseSource.Plugin, importOrigin = importOrigin))
            }
        }
        for ((id, course) in manual) {
            add(CourseLibraryEntry(course, CourseSource.Manual, overridesPlugin = id in pluginIds))
        }
    }
}

internal fun matchesCourseQuery(course: CourseItem, query: String): Boolean {
    val needle = query.trim()
    return needle.isEmpty() || matchesFields(needle, course.title, course.teacher, course.location) ||
        course.weekTitles.values.any { it.contains(needle, ignoreCase = true) } ||
        course.weekLocations.values.any { it.contains(needle, ignoreCase = true) } ||
        course.weekTeachers.values.any { it.contains(needle, ignoreCase = true) }
}

private fun matchesFields(needle: String, title: String, teacher: String, location: String) =
    title.contains(needle, ignoreCase = true) || teacher.contains(needle, ignoreCase = true) ||
        location.contains(needle, ignoreCase = true)

internal fun prepareCourseCatalog(
    entries: List<CourseLibraryEntry>, mode: CourseSortMode, columnDays: List<Int>,
): List<CourseLibraryGroup> {
    val sorted = sortCourseLibrary(entries, mode)
    val ordered = if (mode == CourseSortMode.ByWeekday) {
        groupCourseLibraryByWeekday(sorted, columnDays).flatMap { it.second }
    } else sorted
    return groupCourseLibrary(ordered)
}

/** A filtered group can move when its first slot is hidden. Retain the catalog's sort order. */
internal fun filterCourseCards(
    cards: List<CourseLibraryGroup>,
    filters: CourseLibraryFilters,
    query: String,
    noteMatches: Set<String>,
    onlyNoted: Boolean,
    notedIds: Set<String>,
): List<CourseLibraryGroup> {
    if (query.isEmpty() && !filters.active && !onlyNoted) return cards
    fun matches(variant: CourseVariant): Boolean {
        val entry = variant.entry
        val id = entry.course.id
        if (onlyNoted && id !in notedIds) return false
        if (filters.weekdays.isNotEmpty() && variant.time.dayOfWeek !in filters.weekdays) return false
        if (filters.sources.isNotEmpty() && entry.sourceKind !in filters.sources) return false
        if (filters.titles.isNotEmpty() && variant.title.trim() !in filters.titles) return false
        return query.isEmpty() || id in noteMatches || matchesFields(query, variant.title, variant.teacher, variant.location)
    }
    var moved = false
    val result = ArrayList<CourseLibraryGroup>()
    for (card in cards) {
        if (!card.hasVariants) {
            if (matches(card.variants.first())) result.add(card)
            continue
        }
        val firstHidden = card.variants.indexOfFirst { !matches(it) }
        if (firstHidden < 0) {
            result.add(card)
            continue
        }
        val visible = ArrayList<CourseVariant>()
        for (i in 0 until firstHidden) visible.add(card.variants[i])
        for (i in firstHidden + 1 until card.variants.size) {
            val variant = card.variants[i]
            if (matches(variant)) visible.add(variant)
        }
        if (visible.isEmpty()) continue
        val base = visible.first().entry.course
        if (base !== card.main.course) {
            moved = true
            visible.replaceAll { it.copy(changed = changedFields(base, it.title, it.time, it.location, it.teacher)) }
        }
        result.add(card.copy(key = "slot|${visible.minOf { it.entry.course.id }}", variants = visible, hasOtherSlots = true))
    }
    if (moved) result.sortBy { it.variants.first().order }
    return result
}

/** Apply day, period and title tie-breakers for stable sorting. */
internal fun sortCourseLibrary(
    entries: List<CourseLibraryEntry>,
    mode: CourseSortMode,
): List<CourseLibraryEntry> {
    val fallback = compareBy<CourseLibraryEntry> { it.course.time.dayOfWeek }
        .thenBy { it.course.time.startNode }.thenBy { it.course.title }.thenBy { it.course.id }
    return when (mode) {
        CourseSortMode.ByWeekday -> entries.sortedWith(fallback)
        CourseSortMode.ByTitle -> entries.sortedWith(compareBy<CourseLibraryEntry> { it.course.title }.then(fallback))
    }
}

internal fun libraryWeekdayOrder(columnDayOfWeeks: List<Int>) =
    columnDayOfWeeks + (1..7).filterNot { it in columnDayOfWeeks }

/** Group by the timetable's [columnDayOfWeeks] display order. */
internal fun groupCourseLibraryByWeekday(
    entries: List<CourseLibraryEntry>,
    columnDayOfWeeks: List<Int>,
): List<Pair<Int, List<CourseLibraryEntry>>> {
    val byDay = entries.groupBy { it.course.time.dayOfWeek }
    return libraryWeekdayOrder(columnDayOfWeeks).mapNotNull { day ->
        byDay[day]?.takeIf { it.isNotEmpty() }?.let { day to it }
    }
}

internal fun CourseItem.hasWeekSettings(): Boolean =
    weekLocations.isNotEmpty() || weekTeachers.isNotEmpty() || weekTitles.isNotEmpty()

internal enum class VariantField { Title, Time, Location, Teacher }

/** One arrangement of a course: the weeks sharing the same title, time, location and teacher. */
internal data class CourseVariant(
    val entry: CourseLibraryEntry,
    /** Empty when the course lists no weeks, i.e. every week. */
    val weeks: List<Int>,
    val title: String,
    val location: String,
    val teacher: String,
    /** Fields that differ from the group's main arrangement. */
    val changed: Set<VariantField>,
    val order: Int,
) {
    val time get() = entry.course.time
    val isWeekOverride get() = title != entry.course.title || teacher != entry.course.teacher || location != entry.course.location
    val hasOtherWeeks get() = entry.course.hasWeekSettings()
    val displayCourse get() = entry.course.copy(
        title = title,
        teacher = teacher,
        location = location,
        weeks = weeks,
        weekTitles = emptyMap(),
        weekTeachers = emptyMap(),
        weekLocations = emptyMap(),
    )
}

/** One card. Weekly overrides share the original ID for notes, reminders and restore. */
internal data class CourseLibraryGroup(
    val key: String,
    val variants: List<CourseVariant>,
    val isVariant: Boolean,
    val weekOverride: Boolean,
    val hasOtherSlots: Boolean,
) {
    val entries = if (variants.size == 1) listOf(variants.first().entry) else variants.map { it.entry }
    val main get() = entries.first()
    val hasVariants get() = variants.size > 1
    val editTarget get() = CourseEditTarget(
        courses = entries.map { it.course },
        weeks = if (weekOverride) variants.single().weeks else emptyList(),
        separateSlot = isVariant || hasOtherSlots,
    )
}

private data class SharedFields(
    val teacher: String,
    val location: String,
    val appearance: ItemAppearance,
)

private fun CourseItem.sharedFields() = SharedFields(
    teacher.trim(), location.trim(), appearance(),
)

/** Decide the main arrangement before filtering or sorting. Prefer unedited imports in a tie. */
private val mainOrder = compareBy<CourseLibraryEntry> { it.overridesPlugin }
    .thenBy { it.course.time.dayOfWeek }.thenBy { it.course.time.startNode }.thenBy { it.course.id }

private fun mainFields(slots: Map<SharedFields, List<CourseLibraryEntry>>): SharedFields? {
    val preferOriginal = slots.values.any { batch -> batch.any { it.course.variantOf == null } }
    var primary: SharedFields? = null
    var best: CourseLibraryEntry? = null
    var bestCount = 0
    for ((fields, batch) in slots) {
        var first: CourseLibraryEntry? = null
        var count = 0
        for (entry in batch) {
            val course = entry.course
            val eligible = if (preferOriginal) course.variantOf == null else course.variantOf?.trim() == course.title.trim()
            if (!eligible) continue
            count++
            if (first == null || mainOrder.compare(entry, first) < 0) first = entry
        }
        if (first == null || count < bestCount) continue
        if (count > bestCount || best == null || mainOrder.compare(first, best) < 0) {
            primary = fields
            best = first
            bestCount = count
        }
    }
    return primary
}

/** Group matching defaults again when edits are reverted. Each weekly override keeps its own card. */
internal fun groupCourseLibrary(entries: List<CourseLibraryEntry>): List<CourseLibraryGroup> {
    val order = HashMap<String, Int>(entries.size)
    entries.forEachIndexed { index, entry -> order[entry.course.id] = index }
    val byName = entries.groupBy { it.course.title.trim() to it.course.category }
    val cards = mutableListOf<CourseLibraryGroup>()
    byName.values.forEach { allSlots ->
        val slots = allSlots.groupBy { it.course.sharedFields() }
        val primary = mainFields(slots)
        slots.forEach { (fields, batch) ->
            val base = batch.first().course
            val defaults = ArrayList<CourseVariant>(batch.size)
            val overrides = ArrayList<CourseVariant>()
            for (entry in batch) {
                for (variant in courseVariants(entry, base, order.getValue(entry.course.id))) {
                    if (variant.isWeekOverride) overrides.add(variant) else defaults.add(variant)
                }
            }
            if (defaults.isNotEmpty()) {
                cards += CourseLibraryGroup(
                    key = "slot|" + defaults.minOf { it.entry.course.id },
                    variants = defaults,
                    isVariant = fields != primary,
                    weekOverride = false,
                    hasOtherSlots = allSlots.size > defaults.size,
                )
            }
            overrides.forEach { override ->
                cards += CourseLibraryGroup(
                    key = "week|${override.weeks.first()}|${override.entry.course.id}",
                    variants = listOf(override),
                    isVariant = true,
                    weekOverride = true,
                    hasOtherSlots = allSlots.size > 1,
                )
            }
        }
    }
    cards.sortBy { it.variants.first().order }
    return cards
}

private fun changedFields(
    base: CourseItem, title: String, time: CourseTimeSlot,
    location: String, teacher: String,
) = buildSet {
    if (title.trim() != base.title.trim()) add(VariantField.Title)
    if (time != base.time) add(VariantField.Time)
    if (location.trim() != base.location.trim()) add(VariantField.Location)
    if (teacher.trim() != base.teacher.trim()) add(VariantField.Teacher)
}

private fun courseVariants(entry: CourseLibraryEntry, base: CourseItem, order: Int): List<CourseVariant> {
    val course = entry.course
    fun variant(weeks: List<Int>, week: Int?): CourseVariant {
        val title = course.titleForWeek(week)
        val location = course.locationForWeek(week)
        val teacher = course.teacherForWeek(week)
        val changed = if (course === base && week == null) emptySet() else changedFields(base, title, course.time, location, teacher)
        return CourseVariant(entry, weeks, title, location, teacher, changed, order)
    }
    val listed = course.weeks
    val ordered = if ((1 until listed.size).all { listed[it - 1] < listed[it] }) listed else listed.distinct().sorted()
    if (!course.hasWeekSettings()) return listOf(variant(ordered, null))
    // Without listed weeks the course runs every week; overrides then carve out their own weeks.
    val weeks = ordered.ifEmpty { (course.weekTitles.keys + course.weekLocations.keys + course.weekTeachers.keys).sorted() }
    val byArrangement = weeks.groupBy { week ->
        Triple(course.titleForWeek(week), course.locationForWeek(week), course.teacherForWeek(week))
    }
    val variants = byArrangement.values.mapTo(ArrayList(byArrangement.size + 1)) { group -> variant(group, group.first()) }
    if (course.weeks.isEmpty()) {
        // The remaining weeks keep the defaults; merge with an override that matches them.
        val defaults = variants.indexOfFirst { it.title == course.title && it.location == course.location && it.teacher == course.teacher }
        if (defaults >= 0) variants[defaults] = variant(emptyList(), null) else variants.add(0, variant(emptyList(), null))
    }
    return variants.ifEmpty { listOf(variant(course.weeks, null)) }
}
