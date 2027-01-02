package com.x500x.cursimple.core.kernel.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.LocalDate
import java.time.LocalTime

fun formatScheduleNumberRange(start: Int, end: Int, separator: String = "-"): String =
    if (start == end) start.toString() else "$start$separator$end"

@Serializable
data class ClassSlotTime(
    @SerialName("startNode") val startNode: Int,
    @SerialName("endNode") val endNode: Int,
    @SerialName("startTime") val startTime: String,
    @SerialName("endTime") val endTime: String,
    @SerialName("label") val label: String = "",
    /**
     * [label] text remains a stable reminder key; built-in IDs supply localized display labels.
     */
    @SerialName("labelKey") val labelKey: String? = null,
) {
    @Transient internal val parsedStart = parseSlotClock(startTime)
    @Transient internal val parsedEnd = parseSlotClock(endTime)
}

private fun parseSlotClock(raw: String): LocalTime? =
    if (raw.isEmpty()) null else runCatching { LocalTime.parse(raw) }.getOrNull()

@Serializable
data class TermTimingProfile(
    @SerialName("termStartDate") val termStartDate: String,
    @SerialName("slotTimes") val slotTimes: List<ClassSlotTime>,
    @SerialName("timezone") val timezone: String = "",
) {
    @Transient internal val parsedTermStart = termStartDate.takeIf { it.isNotBlank() }?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
    @Transient internal val orderedSlots = slotTimes.filter { it.endNode >= it.startNode }
        .sortedWith(compareBy({ it.startNode }, { it.endNode }))
        .mapIndexed { index, slot -> IndexedValue(index, slot) }

    /** First exact period in [slotTimes] order. */
    @Transient internal val exactSlots: Map<Long, ClassSlotTime> = buildMap {
        for (slot in slotTimes) {
            val key = slotKey(slot.startNode, slot.endNode)
            if (key !in this) put(key, slot)
        }
    }

    /**
     * First containing period in [orderedSlots] order, for node numbers up to 512.
     * Larger or negative nodes fall back to a scan.
     */
    @Transient internal val slotByNode: Array<ClassSlotTime?> = buildSlotByNode(orderedSlots)
}

internal fun slotKey(startNode: Int, endNode: Int): Long =
    (startNode.toLong() shl 32) or (endNode.toLong() and 0xffffffffL)

private fun buildSlotByNode(slots: List<IndexedValue<ClassSlotTime>>): Array<ClassSlotTime?> {
    if (slots.isEmpty()) return emptyArray()
    var maxNode = -1
    for ((_, slot) in slots) if (slot.endNode > maxNode) maxNode = slot.endNode
    if (maxNode < 0) return emptyArray()
    val limit = minOf(maxNode, 512)
    val table = arrayOfNulls<ClassSlotTime>(limit + 1)
    for ((_, slot) in slots) {
        val start = maxOf(slot.startNode, 0)
        val end = minOf(slot.endNode, limit)
        for (node in start..end) {
            if (table[node] == null) table[node] = slot
        }
    }
    return table
}

/** First period in sorted order whose node range contains [node]. */
internal fun TermTimingProfile.slotContaining(node: Int): ClassSlotTime? {
    val table = slotByNode
    if (node in table.indices) return table[node]
    return orderedSlots.firstOrNull { (_, slot) -> node in slot.startNode..slot.endNode }?.value
}

/** Null for absent or invalid term dates; timing profiles can exist without a date. */
fun TermTimingProfile.termStartLocalDate(): LocalDate? = parsedTermStart

fun ClassSlotTime.startLocalTime(): LocalTime = parsedStart ?: LocalTime.parse(startTime)

fun ClassSlotTime.endLocalTime(): LocalTime = parsedEnd ?: LocalTime.parse(endTime)

/**
 * Return null for invalid imported times so one bad period cannot abort reminder
 * synchronization.
 */
fun ClassSlotTime.startLocalTimeOrNull(): LocalTime? = parsedStart

fun ClassSlotTime.endLocalTimeOrNull(): LocalTime? = parsedEnd

fun TermTimingProfile.findSlot(startNode: Int, endNode: Int): ClassSlotTime? =
    exactSlots[slotKey(startNode, endNode)]

/** Both typed clock times when they are set and in order; null means the course follows its periods. */
fun CourseItem.typedClock(): Pair<LocalTime, LocalTime>? = parsedClock

internal fun parseCourseClock(startTime: String?, endTime: String?): Pair<LocalTime, LocalTime>? {
    if (startTime == null || endTime == null) return null
    val start = parseSlotClock(startTime.trim()) ?: return null
    val end = parseSlotClock(endTime.trim()) ?: return null
    return if (start < end) start to end else null
}

/** The times [course] actually runs: its typed clock first, then the period matching its nodes. */
fun TermTimingProfile.slotFor(course: CourseItem): ClassSlotTime? {
    val period = findSlot(course.time.startNode, course.time.endNode)
    val (start, end) = course.typedClock() ?: return period
    return ClassSlotTime(
        startNode = course.time.startNode,
        endNode = course.time.endNode,
        startTime = start.toString(),
        endTime = end.toString(),
        label = period?.label.orEmpty(),
        labelKey = period?.labelKey,
    )
}

/** Resolve covered timing slots with sorted zero-based indices for localized display labels. */
fun TermTimingProfile.slotsCovering(startNode: Int, endNode: Int): List<IndexedValue<ClassSlotTime>> {
    if (endNode < startNode) return emptyList()
    return orderedSlots.filter { (_, slot) -> slot.startNode <= endNode && slot.endNode >= startNode }
}

fun TermTimingProfile.findSlotByLabel(label: String): ClassSlotTime? {
    val normalized = label.trim()
    if (normalized.isBlank()) return null
    return slotTimes.firstOrNull { it.label == normalized }
}

fun CourseItem.reminderSlotLabel(timingProfile: TermTimingProfile): String? =
    slotLabelOverride?.takeIf { it.isNotBlank() }
        ?: timingProfile.findSlot(time.startNode, time.endNode)?.label?.takeIf { it.isNotBlank() }
