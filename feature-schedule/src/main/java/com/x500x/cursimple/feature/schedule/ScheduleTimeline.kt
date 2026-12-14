package com.x500x.cursimple.feature.schedule

import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.core.kernel.model.typedClock

/**
 * Map period rows and actual event minutes onto one vertical axis. Insert only event-occupied
 * gaps and remove them when events disappear.
 */
internal class GridTimeline private constructor(
    val rows: List<TimelineRow>,
    private val anchors: List<TimelineRow>,
    private val slotRows: Map<Int, TimelineRow.Slot>,
) {
    val totalUnits: Float = rows.lastOrNull()?.let { it.top + it.height } ?: 0f

    val hasInsertedRows: Boolean = rows.any { it is TimelineRow.Gap }

    val hasTimedAnchors: Boolean get() = anchors.isNotEmpty()
    val minMinute: Int? get() = anchors.firstOrNull()?.startMinute
    val maxMinute: Int? get() = anchors.lastOrNull()?.endMinute

    fun indicatorVisibleAt(minute: Float): Boolean = hasTimedAnchors &&
        minute >= (minMinute ?: 0) - 15 && minute <= (maxMinute ?: 1440) + 15

    fun slotTop(slotIndex: Int): Float = slotRows[slotIndex]?.top ?: slotIndex.toFloat()

    fun slotBottom(slotIndex: Int): Float = slotRows[slotIndex]?.let { it.top + it.height } ?: (slotIndex + 1f)

    fun yOf(minute: Int): Float = yOf(minute.toFloat())

    fun yOf(minute: Float): Float {
        if (anchors.isEmpty()) return 0f
        val first = anchors.first()
        if (minute <= first.startMinute!!) return first.top
        var previousBottom = first.top
        for (row in anchors) {
            val start = row.startMinute!!
            val end = row.endMinute!!
            if (minute < start) return previousBottom
            if (minute <= end) {
                val fraction = (minute - start) / (end - start).coerceAtLeast(1)
                return row.top + row.height * fraction
            }
            previousBottom = row.top + row.height
        }
        return previousBottom
    }

    /** Courses with a typed [clock] sit at their minutes like events; the rest fill their period rows. */
    fun courseSpan(rowIndex: Int, rowSpan: Int, clock: MinuteRange?, minUnits: Float): Pair<Float, Float> {
        if (clock == null) return slotTop(rowIndex) to slotBottom(rowIndex + rowSpan - 1)
        val top = yOf(clock.start)
        return top to maxOf(yOf(clock.end), top + minUnits).coerceAtMost(maxOf(totalUnits, top + minUnits))
    }

    /** Minutes a course occupies: its typed [clock], else the start of its first and end of its last period. */
    fun courseMinutes(rowIndex: Int, rowSpan: Int, clock: MinuteRange?): MinuteRange? {
        if (clock != null) return clock
        val start = slotRows[rowIndex]?.startMinute ?: return null
        val end = slotRows[rowIndex + rowSpan - 1]?.endMinute ?: return null
        return MinuteRange(start, end)
    }

    fun slotIndexAt(units: Float): Int? {
        val row = rows.firstOrNull { units >= it.top && units < it.top + it.height } ?: rows.lastOrNull()
        return (row as? TimelineRow.Slot)?.index
    }

    /**
     * Snap [units] to the nearest actual period boundary before converting to row displacement.
     */
    fun nearestSlotIndex(units: Float): Int =
        slotRows.values.minByOrNull { kotlin.math.abs(it.top - units) }?.index ?: 0

    companion object {
        internal const val MIN_GAP_MINUTES = 15

        internal const val MIN_GAP_UNITS = 0.6f
        internal const val MAX_GAP_UNITS = 2f

        private const val DEFAULT_SLOT_MINUTES = 45

        /**
         * Slots follow display order with null untimed rows; events provide shared weekly
         * minute ranges so columns align.
         */
        fun build(slots: List<SlotClock>, events: List<MinuteRange>): GridTimeline {
            val timed = slots.withIndex().filter { (_, s) -> s.isTimed }
            val slotMinutes = timed.map { it.value.end!! - it.value.start!! }.average()
                .takeIf { !it.isNaN() && it > 0 } ?: DEFAULT_SLOT_MINUTES.toDouble()

            val inserts = sortedMapOf<Int, MinuteRange>()
            if (timed.isEmpty()) {
                coverAll(events)?.let { inserts[slots.size] = it }
            } else {
                val firstStart = timed.first().value.start!!
                coverBefore(events, firstStart)?.let { inserts[timed.first().index] = it }
                timed.zipWithNext().forEach { (a, b) ->
                    val gapStart = a.value.end!!
                    val gapEnd = b.value.start!!
                    if (gapEnd > gapStart) coverBetween(events, gapStart, gapEnd)?.let { inserts[b.index] = it }
                }
                val lastEnd = timed.last().value.end!!
                coverAfter(events, lastEnd)?.let { inserts[timed.last().index + 1] = it }
            }

            val rows = mutableListOf<TimelineRow>()
            var top = 0f
            fun addGap(range: MinuteRange) {
                val height = ((range.end - range.start) / slotMinutes).toFloat()
                    .coerceIn(MIN_GAP_UNITS, MAX_GAP_UNITS)
                rows += TimelineRow.Gap(range.start, range.end, top, height)
                top += height
            }
            slots.forEachIndexed { index, slot ->
                inserts[index]?.let(::addGap)
                rows += TimelineRow.Slot(index, slot.start, slot.end, top, 1f)
                top += 1f
            }
            inserts[slots.size]?.let(::addGap)

            val anchors = rows.filter { it.startMinute != null && it.endMinute != null && it.endMinute!! > it.startMinute!! }
                .sortedBy { it.startMinute }
            val slotRows = rows.filterIsInstance<TimelineRow.Slot>().associateBy { it.index }
            return GridTimeline(rows, anchors, slotRows)
        }

        private fun coverAll(events: List<MinuteRange>): MinuteRange? {
            if (events.isEmpty()) return null
            return MinuteRange(events.minOf { it.start }, events.maxOf { it.end })
        }

        private fun coverBefore(events: List<MinuteRange>, firstStart: Int): MinuteRange? {
            val hits = events.filter { it.start < firstStart && qualifies(it, Int.MIN_VALUE, firstStart) }
            if (hits.isEmpty()) return null
            return MinuteRange(hits.minOf { it.start }, minOf(firstStart, hits.maxOf { it.end }))
        }

        private fun coverAfter(events: List<MinuteRange>, lastEnd: Int): MinuteRange? {
            val hits = events.filter { it.end > lastEnd && qualifies(it, lastEnd, Int.MAX_VALUE) }
            if (hits.isEmpty()) return null
            return MinuteRange(maxOf(lastEnd, hits.minOf { it.start }), hits.maxOf { it.end })
        }

        /** Expand only event-occupied gap intervals. */
        private fun coverBetween(events: List<MinuteRange>, gapStart: Int, gapEnd: Int): MinuteRange? {
            val hits = events.filter { it.start < gapEnd && it.end > gapStart && qualifies(it, gapStart, gapEnd) }
            if (hits.isEmpty()) return null
            return MinuteRange(
                maxOf(gapStart, hits.minOf { it.start }),
                minOf(gapEnd, hits.maxOf { it.end }),
            )
        }

        private fun qualifies(event: MinuteRange, gapStart: Int, gapEnd: Int): Boolean {
            val inside = event.start >= gapStart && event.end <= gapEnd
            val overlap = minOf(event.end, gapEnd) - maxOf(event.start, gapStart)
            return inside || overlap >= MIN_GAP_MINUTES
        }
    }
}

internal sealed interface TimelineRow {
    val top: Float
    val height: Float
    val startMinute: Int?
    val endMinute: Int?

    data class Slot(
        val index: Int,
        override val startMinute: Int?,
        override val endMinute: Int?,
        override val top: Float,
        override val height: Float,
    ) : TimelineRow

    data class Gap(
        override val startMinute: Int,
        override val endMinute: Int,
        override val top: Float,
        override val height: Float,
    ) : TimelineRow
}

internal data class SlotClock(val start: Int?, val end: Int?) {
    val isTimed: Boolean get() = start != null && end != null && end > start
}

internal data class MinuteRange(val start: Int, val end: Int)

/** The typed clock of a course as grid minutes; null when it follows its periods. */
internal fun CourseItem.clockRange(): MinuteRange? =
    typedClock()?.let { (start, end) -> MinuteRange(start.hour * 60 + start.minute, end.hour * 60 + end.minute) }

internal fun clockMinute(raw: String): Int? {
    val parts = raw.trim().split(':')
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

internal fun DisplaySlot.clock(): SlotClock = SlotClock(clockMinute(startTime), clockMinute(endTime))

/** Assign parallel lanes to overlapping courses and events, placing courses first. */
internal data class LaneItem<K>(
    val key: K,
    val top: Float,
    val bottom: Float,
    val order: Int,
    /** Lower is shown first when a crowded cluster has to fold items away. */
    val priority: Float = 0f,
)

internal data class LanePosition(val lane: Int, val laneCount: Int)

internal fun <K> assignLanes(items: List<LaneItem<K>>): Map<K, LanePosition> {
    if (items.isEmpty()) return emptyMap()
    val epsilon = 0.001f
    val sorted = items.sortedWith(compareBy({ it.top }, { it.order }, { -it.bottom }))
    val result = HashMap<K, LanePosition>()
    var cluster = mutableListOf<Pair<LaneItem<K>, Int>>()
    val laneBottoms = mutableListOf<Float>()
    var clusterBottom = Float.NEGATIVE_INFINITY

    fun flush() {
        val count = laneBottoms.size.coerceAtLeast(1)
        cluster.forEach { (item, lane) -> result[item.key] = LanePosition(lane, count) }
        cluster = mutableListOf()
        laneBottoms.clear()
    }

    for (item in sorted) {
        if (item.top >= clusterBottom - epsilon) flush()
        val lane = laneBottoms.indexOfFirst { it <= item.top + epsilon }
            .takeIf { it >= 0 } ?: laneBottoms.size.also { laneBottoms += item.bottom }
        laneBottoms[lane] = item.bottom
        cluster += item to lane
        clusterBottom = maxOf(clusterBottom, item.bottom)
    }
    flush()
    return result
}

/** A day holds at most this many lanes, so a seven-day week never exceeds 14 columns. */
internal const val MAX_DAY_LANES = 2

/** Tablets and landscape have room for a third lane per day. */
internal const val WIDE_DAY_LANES = 3

/** The "more" chip of a crowded cluster: sits on the last lane over [top, bottom] and holds [hidden]. */
internal data class LaneOverflow<K>(
    val top: Float,
    val bottom: Float,
    val hidden: List<K>,
    val position: LanePosition,
)

internal data class CollapsedLanes<K>(
    val positions: Map<K, LanePosition>,
    val overflows: List<LaneOverflow<K>>,
    /** Last-lane items shortened so the chip fits below them; maps to their new bottom. */
    val trimmedBottoms: Map<K, Float> = emptyMap(),
    val hasTwoLaneCluster: Boolean = false,
)

/**
 * Like [assignLanes], but never uses more than [maxLanes] lanes (at most [WIDE_DAY_LANES]). A cluster that
 * fits keeps its lanes. In a cluster that needs more, the nearest items (lowest priority value) fill every
 * lane but the last, left first, and everything else folds into one "more" chip that owns the last lane.
 * Only the stretches where more than the limit run at once fold: items outside them keep their own lane, so a
 * card on the left with two stacked on the right is fine, and the chip appears only where a third really
 * conflicts. With a single lane the nearest items keep the full width instead and the chip overlays the bottom
 * edge: the last card is shortened by [chipUnits], or folds away when that would leave it
 * shorter than [minCardUnits].
 */
internal fun <K> assignLanesCollapsing(
    items: List<LaneItem<K>>,
    maxLanes: Int = MAX_DAY_LANES,
    chipUnits: Float = 0.5f,
    minCardUnits: Float = 0.6f,
): CollapsedLanes<K> {
    val epsilon = 0.001f
    val laneLimit = maxLanes.coerceIn(1, WIDE_DAY_LANES)
    fun LaneItem<K>.overlaps(other: LaneItem<K>) = top < other.bottom - epsilon && other.top < bottom - epsilon
    val positions = HashMap<K, LanePosition>()
    val overflows = mutableListOf<LaneOverflow<K>>()
    val trimmed = HashMap<K, Float>()
    var hasTwoLaneCluster = false

    /** Folded result of one crowd: the card lanes it keeps and the chip over its full height. */
    class Fold(val laneItems: List<List<LaneItem<K>>>, val overflow: LaneOverflow<K>, val trimmed: Map<K, Float>)

    // With room for two lanes or more the chip gets a lane of its own; one lane has to share it.
    fun fold(group: List<LaneItem<K>>): Fold {
        val cardLanes = if (laneLimit > 1) laneLimit - 1 else 1
        val laneItems = List(cardLanes) { mutableListOf<LaneItem<K>>() }
        val hidden = mutableListOf<LaneItem<K>>()
        for (item in group.sortedWith(compareBy({ it.priority }, { it.top }, { it.order }))) {
            val lane = laneItems.firstOrNull { l -> l.none { it.overlaps(item) } }
            if (lane != null) lane += item else hidden += item
        }
        // The chip spans what it holds, so a clear card before or after the crowd keeps the lane beside it.
        val folded = hidden.ifEmpty { group }
        val chipBottom = if (laneLimit > 1) folded.maxOf { it.bottom } else group.maxOf { it.bottom }
        val chipTop: Float
        val cut = HashMap<K, Float>()
        if (laneLimit > 1) {
            chipTop = folded.minOf { it.top }
        } else {
            chipTop = chipBottom - chipUnits
            for (item in laneItems.last()) {
                val room = chipTop - item.top
                // Single lane: a card that cannot spare the room keeps its height and the chip overlays its edge.
                if (item.bottom > chipTop + epsilon && room >= minCardUnits) cut[item.key] = chipTop
            }
        }
        val overflow = LaneOverflow(
            top = chipTop,
            bottom = chipBottom,
            hidden = hidden.sortedWith(compareBy({ it.top }, { it.order })).map { it.key },
            position = LanePosition(laneLimit - 1, laneLimit),
        )
        return Fold(laneItems, overflow, cut)
    }

    fun apply(fold: Fold) {
        fold.laneItems.forEachIndexed { lane, list ->
            list.forEach { positions[it.key] = LanePosition(lane, laneLimit) }
        }
        overflows += fold.overflow
        trimmed += fold.trimmed
    }

    /**
     * Fold only the stretches where more than [laneLimit] items run at once. Items clear of those stretches keep
     * a lane of their own beside the chip (for example one card on the left and two stacked on the right).
     * Returns false when such an item finds no free lane, so the caller folds the whole cluster instead.
     */
    fun foldCrowdedStretches(cluster: List<LaneItem<K>>): Boolean {
        val edges = cluster.flatMap { listOf(it.top, it.bottom) }.distinct().sorted()
        val crowded = edges.zipWithNext().filter { (from, to) ->
            to - from > epsilon &&
                cluster.count { it.top < to - epsilon && from < it.bottom - epsilon } > laneLimit
        }
        val members = cluster.filter { item -> crowded.any { (from, to) -> item.top < to - epsilon && from < item.bottom - epsilon } }
        val memberSet = members.toSet()
        val folds = clusterByOverlap(members, { it.top }, { it.bottom }).map(::fold)
        val taken = List(laneLimit) { mutableListOf<Pair<Float, Float>>() }
        folds.forEach { fold ->
            fold.laneItems.forEachIndexed { lane, list -> list.forEach { taken[lane] += it.top to it.bottom } }
            taken[laneLimit - 1] += fold.overflow.top to fold.overflow.bottom
        }
        val placed = HashMap<K, Int>()
        for (item in cluster.filter { it !in memberSet }.sortedWith(compareBy({ it.top }, { it.order }, { -it.bottom }))) {
            val lane = taken.indexOfFirst { spans -> spans.none { (top, bottom) -> item.top < bottom - epsilon && top < item.bottom - epsilon } }
            if (lane < 0) return false
            taken[lane] += item.top to item.bottom
            placed[item.key] = lane
        }
        folds.forEach(::apply)
        placed.forEach { (key, lane) -> positions[key] = LanePosition(lane, laneLimit) }
        return true
    }

    for (cluster in clusterByOverlap(items, { it.top }, { it.bottom })) {
        val lanes = assignLanes(cluster)
        val clusterLaneCount = lanes.values.maxOfOrNull { it.laneCount } ?: 1
        if (clusterLaneCount == 2) hasTwoLaneCluster = true
        if (clusterLaneCount <= laneLimit) {
            positions += lanes
            continue
        }
        if (laneLimit > 1 && foldCrowdedStretches(cluster)) continue
        apply(fold(cluster))
    }
    return CollapsedLanes(positions, overflows, trimmed, hasTwoLaneCluster)
}

/**
 * Pick how many lanes each day may use. Every day starts with [maxLanes]; while the weights need more than
 * [budgetUnits] columns, the day with the fewest items that still uses more than one lane loses one lane
 * (its overlaps fold into the chip), later days first on ties. Only [foldable] days may lose a lane: a day
 * whose overlaps are all crowds of three or more, since a pair of courses must never fold into a chip.
 */
internal fun chooseLaneLimits(
    weights: List<Float>,
    itemCounts: List<Int>,
    budgetUnits: Float,
    maxLanes: Int = MAX_DAY_LANES,
    foldable: List<Boolean> = List(weights.size) { true },
): List<Int> {
    val limits = MutableList(weights.size) { maxLanes }
    val current = weights.toMutableList()
    while (current.sum() > budgetUnits) {
        val day = current.indices
            .filter { current[it] > 1f && foldable[it] }
            .minWithOrNull(compareBy({ itemCounts[it] }, { -it }))
            ?: break
        limits[day] = (limits[day] - 1).coerceAtLeast(1)
        current[day] = minOf(current[day], limits[day].toFloat())
    }
    return limits
}

/**
 * Rank an item for staying visible in a crowded cluster. Ongoing comes first, then upcoming by how soon
 * it starts, then finished ones; with no [nowUnits] (other days) the earliest start wins. Items that are
 * not active this week go last.
 */
internal fun lanePriority(top: Float, bottom: Float, nowUnits: Float?, inactive: Boolean = false): Float {
    val base = when {
        nowUnits == null -> top
        nowUnits >= top && nowUnits < bottom -> 0f
        top > nowUnits -> top - nowUnits
        else -> 1_000f + (nowUnits - bottom)
    }
    return base + if (inactive) 10_000f else 0f
}

/** Axis-aligned rectangle in grid dp, used to hit-test blank space between drawn cards. */
internal data class GridRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
}

/**
 * The largest free rectangle around ([x], [y]) inside [bounds] that touches none of [occupied], or null when
 * the point sits on a drawn card or the free area is thinner than [minSize] on either side. The free height
 * is found at the tap column first, then the width across that height, so the result never overlaps a card.
 */
internal fun findBlankRect(
    x: Float,
    y: Float,
    bounds: GridRect,
    occupied: List<GridRect>,
    minSize: Float,
): GridRect? {
    if (!bounds.contains(x, y)) return null
    if (occupied.any { it.contains(x, y) }) return null
    var top = bounds.top
    var bottom = bounds.bottom
    for (r in occupied) {
        if (x < r.left || x >= r.right) continue
        if (r.bottom <= y) top = maxOf(top, r.bottom)
        if (r.top > y) bottom = minOf(bottom, r.top)
    }
    var left = bounds.left
    var right = bounds.right
    for (r in occupied) {
        if (r.bottom <= top || r.top >= bottom) continue
        if (r.right <= x) left = maxOf(left, r.right)
        if (r.left > x) right = minOf(right, r.left)
    }
    val rect = GridRect(left, top, right, bottom)
    return rect.takeIf { it.width >= minSize && it.height >= minSize }
}

/** Express lanes as column fractions; every overlap gets equal width without occlusion. */
internal fun laneFraction(position: LanePosition): Pair<Float, Float> {
    val n = position.laneCount.coerceAtLeast(1)
    return position.lane.toFloat() / n to 1f / n
}

/** Bound expanded day weights by [MAX_COLUMN_WEIGHT] so one day cannot consume the week. */
internal class DayColumns private constructor(private val weights: List<Float>) {
    private val starts: List<Float> = weights.runningFold(0f) { acc, w -> acc + w }

    val totalUnits: Float = starts.last()

    val isUniform: Boolean = weights.all { it == 1f }

    fun start(index: Int): Float = starts.getOrElse(index.coerceIn(0, weights.size)) { 0f }

    fun width(index: Int): Float = weights.getOrElse(index) { 1f }

    fun indexAt(units: Float): Int {
        val i = starts.indexOfFirst { it > units } - 1
        return (if (i < 0) weights.size - 1 else i).coerceIn(0, (weights.size - 1).coerceAtLeast(0))
    }

    /**
     * Fit all days within [availableDp]; normalize common expansion and shrink extra widths
     * toward equal columns if necessary.
     */
    fun fitInto(availableDp: Float, minUnitDp: Float): DayColumns {
        if (weights.isEmpty()) return this
        val base = weights.min()
        val normalized = weights.map { it / base }
        val count = normalized.size
        val extra = normalized.sumOf { (it - 1f).toDouble() }.toFloat()
        if (extra <= 0f) return DayColumns(normalized)
        // Enforce minUnitDp while distributing extra column weight.
        val k = ((availableDp / minUnitDp - count) / extra).coerceIn(0f, 1f)
        return DayColumns(normalized.map { 1f + (it - 1f) * k })
    }

    companion object {
        const val MAX_COLUMN_WEIGHT = WIDE_DAY_LANES

        fun of(laneCounts: List<Int>): DayColumns =
            DayColumns(laneCounts.map { it.coerceIn(1, MAX_COLUMN_WEIGHT).toFloat() })

    }
}

/**
 * Group overlapping rendered event bounds, including minimum-height expansion; adjacent
 * nonoverlapping bounds stay separate.
 */
internal fun <T> clusterByOverlap(items: List<T>, top: (T) -> Float, bottom: (T) -> Float): List<List<T>> {
    val epsilon = 0.001f
    val clusters = mutableListOf<MutableList<T>>()
    var clusterBottom = Float.NEGATIVE_INFINITY
    for (item in items.sortedBy(top)) {
        if (clusters.isEmpty() || top(item) >= clusterBottom - epsilon) {
            clusters += mutableListOf(item)
            clusterBottom = bottom(item)
        } else {
            clusters.last() += item
            clusterBottom = maxOf(clusterBottom, bottom(item))
        }
    }
    return clusters
}
