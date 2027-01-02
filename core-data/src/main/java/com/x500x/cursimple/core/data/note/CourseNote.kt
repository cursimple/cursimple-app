package com.x500x.cursimple.core.data.note

import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Maximum note length in Unicode code points. */
const val COURSE_NOTE_MAX_LENGTH = 500

/** Maximum retained course notes per term. */
const val COURSE_NOTE_MAX_COUNT = 400

/** Use [courseId] first; stored course characteristics support reimported IDs. */
@Serializable
data class CourseNoteAnchor(
    @SerialName("courseId") val courseId: String,
    @SerialName("title") val title: String,
    @SerialName("dayOfWeek") val dayOfWeek: Int,
    @SerialName("startNode") val startNode: Int,
    @SerialName("endNode") val endNode: Int,
    @SerialName("weeks") val weeks: List<Int> = emptyList(),
    @SerialName("teacher") val teacher: String = "",
    @SerialName("location") val location: String = "",
)

@Serializable
data class CourseNote(
    @SerialName("anchor") val anchor: CourseNoteAnchor,
    @SerialName("text") val text: String,
    @SerialName("updatedAt") val updatedAt: Long = 0L,
    /** ISO local date (yyyy-MM-dd) when this note targets one specific session; null applies to the whole course. */
    @SerialName("sessionDate") val sessionDate: String? = null,
)

val CourseNote.isSessionScoped: Boolean
    get() = !sessionDate.isNullOrBlank()

/** [byCourseId] holds whole-course notes; [sessionNotesByCourseId] holds per-session notes sorted by date. */
data class CourseNoteIndex(
    val byCourseId: Map<String, CourseNote> = emptyMap(),
    val sessionNotesByCourseId: Map<String, List<CourseNote>> = emptyMap(),
    val orphans: List<CourseNote> = emptyList(),
) {
    fun textOf(courseId: String): String = byCourseId[courseId]?.text.orEmpty()

    fun sessionTextOf(courseId: String, sessionDate: String): String {
        val cleanDate = sessionDate.trim()
        if (cleanDate.isEmpty()) return ""
        return sessionNotesByCourseId[courseId]?.firstOrNull { it.sessionDate == cleanDate }?.text.orEmpty()
    }

    fun sessionNotesOf(courseId: String): List<CourseNote> =
        sessionNotesByCourseId[courseId].orEmpty()

    fun hasNote(courseId: String): Boolean =
        byCourseId[courseId]?.text?.isNotBlank() == true ||
            sessionNotesByCourseId[courseId]?.any { it.text.isNotBlank() } == true

    fun hasNoteOn(courseId: String, sessionDate: String?): Boolean {
        if (byCourseId[courseId]?.text?.isNotBlank() == true) return true
        val cleanDate = sessionDate?.trim().orEmpty()
        if (cleanDate.isEmpty()) return false
        return sessionNotesByCourseId[courseId]?.any { it.sessionDate == cleanDate && it.text.isNotBlank() } == true
    }

    fun noteCountOf(courseId: String): Int =
        (if (byCourseId[courseId]?.text?.isNotBlank() == true) 1 else 0) +
            sessionNotesByCourseId[courseId].orEmpty().count { it.text.isNotBlank() }
}

sealed interface CourseNoteInput {
    data class Accepted(val text: String) : CourseNoteInput

    data class TooLong(val length: Int, val limit: Int) : CourseNoteInput
}

fun courseNoteSignature(title: String, dayOfWeek: Int, startNode: Int, endNode: Int): String =
    "${normalizeNoteTitle(title)}|$dayOfWeek|$startNode|$endNode"

val CourseNoteAnchor.signature: String
    get() = courseNoteSignature(title, dayOfWeek, startNode, endNode)

val CourseItem.noteSignature: String
    get() = courseNoteSignature(title, time.dayOfWeek, time.startNode, time.endNode)

fun CourseItem.noteAnchor(): CourseNoteAnchor = CourseNoteAnchor(
    courseId = id,
    title = title,
    dayOfWeek = time.dayOfWeek,
    startNode = time.startNode,
    endNode = time.endNode,
    weeks = weeks.distinct().sorted(),
    teacher = teacher,
    location = location,
)

/** Count Unicode code points rather than UTF-16 units. */
fun courseNoteLength(text: String): Int =
    if (text.isEmpty()) 0 else text.codePointCount(0, text.length)

fun normalizeCourseNoteText(raw: String): String =
    raw.replace("\r\n", "\n").replace('\r', '\n').trim()

fun validateCourseNote(raw: String, limit: Int = COURSE_NOTE_MAX_LENGTH): CourseNoteInput {
    val normalized = normalizeCourseNoteText(raw)
    val length = courseNoteLength(normalized)
    return if (length > limit) {
        CourseNoteInput.TooLong(length = length, limit = limit)
    } else {
        CourseNoteInput.Accepted(normalized)
    }
}

/**
 * Match IDs first, then title/day/periods. Resolve duplicates by weeks, teacher and location,
 * then stable order; retain unmatched notes as orphans.
 */
private fun firstCoursesById(courses: List<CourseItem>): LinkedHashMap<String, CourseItem> {
    val byId = LinkedHashMap<String, CourseItem>(courses.size)
    for (course in courses) if (course.id !in byId) byId[course.id] = course
    return byId
}

fun resolveCourseNotes(courses: List<CourseItem>, notes: List<CourseNote>): CourseNoteIndex {
    if (notes.isEmpty() || courses.isEmpty()) {
        return CourseNoteIndex(orphans = notes)
    }
    val courseById = firstCoursesById(courses)
    val coursesBySignature by lazy(LazyThreadSafetyMode.NONE) { courseById.values.groupBy { it.noteSignature } }
    val usedAll = HashSet<Int>(notes.size)

    fun bindBucket(bucketNotes: List<IndexedValue<CourseNote>>): Map<String, CourseNote> {
        if (bucketNotes.isEmpty()) return emptyMap()
        val bound = LinkedHashMap<String, CourseNote>()
        var matchedById = 0

        for (entry in bucketNotes) {
            val course = courseById[entry.value.anchor.courseId] ?: continue
            if (bound.containsKey(course.id)) continue
            bound[course.id] = entry.value
            usedAll += entry.index
            matchedById++
        }

        if (matchedById < bucketNotes.size) {
            val unmatchedBySig = LinkedHashMap<String, ArrayList<IndexedValue<CourseNote>>>()
            for (entry in bucketNotes) {
                if (entry.index !in usedAll) {
                    unmatchedBySig.getOrPut(entry.value.anchor.signature) { ArrayList(1) }.add(entry)
                }
            }
            for ((signature, groupNotes) in unmatchedBySig) {
                val groupCourses = coursesBySignature[signature]
                    ?.filterNot { bound.containsKey(it.id) }
                    .orEmpty()
                if (groupCourses.isEmpty()) continue
                if (groupNotes.size == 1 && groupCourses.size == 1) {
                    bound[groupCourses[0].id] = groupNotes[0].value
                    usedAll += groupNotes[0].index
                } else {
                    bindContestedGroup(groupNotes, groupCourses, bound, usedAll)
                }
            }
        }
        return bound
    }

    val courseWideNotes = ArrayList<IndexedValue<CourseNote>>(notes.size)
    var sessionBuckets: LinkedHashMap<String, ArrayList<IndexedValue<CourseNote>>>? = null
    for (i in notes.indices) {
        val note = notes[i]
        val date = note.sessionDate?.trim()
        if (date.isNullOrEmpty()) {
            courseWideNotes.add(IndexedValue(i, note))
        } else {
            val map = sessionBuckets ?: LinkedHashMap<String, ArrayList<IndexedValue<CourseNote>>>().also { sessionBuckets = it }
            map.getOrPut(date) { ArrayList(1) }.add(IndexedValue(i, note))
        }
    }

    val boundCourseWide = bindBucket(courseWideNotes)
    val sessionMap = LinkedHashMap<String, ArrayList<CourseNote>>()
    sessionBuckets?.forEach { (dateKey, dateNotes) ->
        for ((courseId, note) in bindBucket(dateNotes)) {
            val normalized = if (note.sessionDate == dateKey) note else note.copy(sessionDate = dateKey)
            sessionMap.getOrPut(courseId) { ArrayList() }.add(normalized)
        }
    }
    for (list in sessionMap.values) {
        if (list.size > 1) list.sortWith(sessionNoteOrder)
    }

    val orphans = if (usedAll.size == notes.size) {
        emptyList()
    } else {
        notes.filterIndexed { index, _ -> index !in usedAll }
    }

    return CourseNoteIndex(
        byCourseId = boundCourseWide,
        sessionNotesByCourseId = sessionMap,
        orphans = orphans,
    )
}

private val sessionNoteOrder = compareBy<CourseNote>({ it.sessionDate.orEmpty() }, { it.updatedAt })

/**
 * Refresh matched anchors; enforce [limit] by evicting oldest orphans before associated notes.
 */
fun reconcileCourseNotes(
    courses: List<CourseItem>,
    notes: List<CourseNote>,
    limit: Int = COURSE_NOTE_MAX_COUNT,
): List<CourseNote> {
    if (notes.isEmpty()) return notes
    val index = resolveCourseNotes(courses, notes)
    val courseById = firstCoursesById(courses)
    val reboundCourseWide = index.byCourseId.mapNotNull { (courseId, note) ->
        val course = courseById[courseId] ?: return@mapNotNull null
        val anchor = course.noteAnchor()
        if (anchor == note.anchor && note.sessionDate == null) note else note.copy(anchor = anchor, sessionDate = null)
    }
    val reboundSessions = index.sessionNotesByCourseId.flatMap { (courseId, list) ->
        val course = courseById[courseId] ?: return@flatMap emptyList()
        val anchor = course.noteAnchor()
        list.map { note ->
            val cleanDate = note.sessionDate?.trim()?.takeIf { it.isNotEmpty() }
            if (anchor == note.anchor && cleanDate == note.sessionDate) note else note.copy(anchor = anchor, sessionDate = cleanDate)
        }
    }
    val rebound = reboundCourseWide + reboundSessions
    val keptOrphans = index.orphans
        .sortedByDescending { it.updatedAt }
        .take((limit - rebound.size).coerceAtLeast(0))
        .sortedBy { it.updatedAt }
    return rebound + keptOrphans
}

fun upsertCourseNote(
    courses: List<CourseItem>,
    notes: List<CourseNote>,
    course: CourseItem,
    text: String,
    updatedAt: Long,
    limit: Int = COURSE_NOTE_MAX_COUNT,
    sessionDate: String? = null,
): List<CourseNote> {
    val allCourses = if (courses.any { it.id == course.id }) courses else courses + course
    val cleanDate = sessionDate?.trim()?.takeIf { it.isNotEmpty() }
    val index = resolveCourseNotes(allCourses, notes)
    val existing = if (cleanDate == null) {
        index.byCourseId[course.id]
    } else {
        index.sessionNotesByCourseId[course.id]?.firstOrNull { it.sessionDate == cleanDate }
    }
    val remaining = if (existing == null) notes else notes.filterNot { it == existing }
    val normalized = normalizeCourseNoteText(text)
    if (normalized.isEmpty()) {
        return reconcileCourseNotes(allCourses, remaining, limit)
    }
    val updated = remaining + CourseNote(
        anchor = course.noteAnchor(),
        text = normalized,
        updatedAt = updatedAt,
        sessionDate = cleanDate,
    )
    return reconcileCourseNotes(allCourses, updated, limit)
}

private class AnchorMatch(
    val note: IndexedValue<CourseNote>,
    val course: CourseItem,
    val courseIndex: Int,
    val score: Int,
)

private fun bindContestedGroup(
    groupNotes: List<IndexedValue<CourseNote>>,
    groupCourses: List<CourseItem>,
    bound: MutableMap<String, CourseNote>,
    usedNotes: MutableSet<Int>,
) {
    val normalizedWeeks = Array(groupCourses.size) { groupCourses[it].weeks.distinct().sorted() }
    val pairs = ArrayList<AnchorMatch>()
    for (note in groupNotes) {
        for (courseIndex in groupCourses.indices) {
            val course = groupCourses[courseIndex]
            val score = anchorMatchScore(note.value.anchor, course, normalizedWeeks[courseIndex])
            if (score > 0) pairs.add(AnchorMatch(note, course, courseIndex, score))
        }
    }
    if (pairs.size > 1) pairs.sortWith(anchorMatchOrder)

    for (candidate in pairs) {
        if (candidate.note.index in usedNotes || bound.containsKey(candidate.course.id)) continue
        bound[candidate.course.id] = candidate.note.value
        usedNotes += candidate.note.index
    }

    // Use stable order for otherwise indistinguishable courses rather than losing their notes.
    val leftoverCourses = groupCourses.filterNot { bound.containsKey(it.id) }.iterator()
    for (note in groupNotes) {
        if (note.index in usedNotes) continue
        if (!leftoverCourses.hasNext()) return
        val course = leftoverCourses.next()
        bound[course.id] = note.value
        usedNotes += note.index
    }
}

private val anchorMatchOrder = compareByDescending<AnchorMatch> { it.score }
    .thenBy { it.note.index }
    .thenBy { it.courseIndex }

private fun anchorMatchScore(anchor: CourseNoteAnchor, course: CourseItem, courseWeeks: List<Int>): Int {
    var score = 0
    if (anchor.weeks.isNotEmpty() && courseWeeks.isNotEmpty()) {
        score += when {
            anchor.weeks == courseWeeks -> 4
            anchor.weeks.any { courseWeeks.binarySearch(it) >= 0 } -> 2
            else -> 0
        }
    }
    if (anchor.teacher.isNotBlank() && anchor.teacher.trim() == course.teacher.trim()) score += 2
    if (anchor.location.isNotBlank() && anchor.location.trim() == course.location.trim()) score += 1
    return score
}

private val NOTE_TITLE_WHITESPACE = Regex("\\s+")

private fun normalizeNoteTitle(title: String): String =
    (if (title.any { it <= ' ' }) title.replace(NOTE_TITLE_WHITESPACE, "") else title).lowercase()
