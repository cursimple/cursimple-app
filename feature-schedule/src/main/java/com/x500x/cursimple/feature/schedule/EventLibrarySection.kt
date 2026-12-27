package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.x500x.cursimple.core.kernel.model.ScheduleEvent
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import kotlin.math.abs

internal enum class LibraryTab { Courses, Events }

/** Next occurrence for sorting; null after every occurrence has passed. */
internal fun ScheduleEvent.nextOccurrence(today: LocalDate): LocalDate? {
    val first = localDate ?: return null
    if (weekDates.isNotEmpty()) return pickedDates.firstOrNull { !it.isBefore(today) }
    if (!repeatWeekly) return first.takeIf { !it.isBefore(today) }
    val candidate = if (!first.isBefore(today)) {
        first
    } else {
        val weeks = (ChronoUnit.DAYS.between(first, today) + 6) / 7
        first.plusWeeks(weeks)
    }
    val until = repeatUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return candidate.takeIf { until == null || !it.isAfter(until) }
}

internal enum class EventSourceKind {
    Plugin,
    UserCreated,
}

internal fun ScheduleEvent.eventSourceKind(): EventSourceKind =
    if (source == null) EventSourceKind.UserCreated else EventSourceKind.Plugin

internal fun filterLibraryEvents(
    events: List<ScheduleEvent>,
    selectedSources: Set<EventSourceKind>,
): List<ScheduleEvent> = events.filter { it.eventSourceKind() in selectedSources }

internal fun matchesEventQuery(event: ScheduleEvent, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return event.title.contains(q, ignoreCase = true) ||
        event.location.contains(q, ignoreCase = true) ||
        event.note.contains(q, ignoreCase = true)
}

internal fun chronologicalLibraryEvents(events: List<ScheduleEvent>, today: LocalDate): List<ScheduleEvent> {
    if (events.size < 2) return events
    // Resolving recurrence may parse the end date. Do it once per event, outside the comparator.
    val upcoming = mutableListOf<Pair<LocalDate, ScheduleEvent>>()
    val past = mutableListOf<ScheduleEvent>()
    for (event in events) {
        val next = event.nextOccurrence(today)
        if (next == null) past += event else upcoming += next to event
    }
    upcoming.sortWith(compareBy({ it.first }, { it.second.startMinute }))
    past.sortWith(compareByDescending<ScheduleEvent> { it.localDate }.thenBy { it.startMinute })
    return buildList(events.size) {
        upcoming.mapTo(this) { it.second }
        addAll(past)
    }
}

/** Reorder matching events in their existing slots in the full list. */
internal fun moveLibraryEvent(
    events: List<ScheduleEvent>,
    matching: List<ScheduleEvent>,
    sourceId: String,
    targetId: String,
): List<String> {
    val sourceIndex = matching.indexOfFirst { it.id == sourceId }
    val targetIndex = matching.indexOfFirst { it.id == targetId }
    if (sourceIndex == targetIndex || sourceIndex < 0 || targetIndex < 0) return emptyList()
    val matchingIds = matching.map { it.id }
    val moved = matchingIds.toMutableList().apply { add(targetIndex, removeAt(sourceIndex)) }.iterator()
    val matchingSet = matchingIds.toHashSet()
    return events.map { if (it.id in matchingSet) moved.next() else it.id }
}

private data class EventLibraryDrag(
    val id: String,
    val origin: Offset,
    val grab: Offset,
    val finger: Offset,
) {
    val position get() = finger - grab
}

private fun LazyGridLayoutInfo.dropTarget(drag: EventLibraryDrag): String? {
    // Use the held point, so short and tall neighbours can be reordered in either direction.
    val nearest = visibleItemsInfo.minByOrNull { item ->
        val dx = (abs(drag.finger.x - item.offset.x - item.size.width / 2f) - item.size.width / 2f).coerceAtLeast(0f)
        val dy = (abs(drag.finger.y - item.offset.y - item.size.height / 2f) - item.size.height / 2f).coerceAtLeast(0f)
        dx * dx + dy * dy
    }
    return (nearest?.key as? String)?.takeUnless { it == drag.id }
}

@Composable
internal fun EventLibraryList(
    events: List<ScheduleEvent>,
    grid: Boolean,
    today: LocalDate,
    selectedIds: Set<String>,
    reorderEnabled: Boolean,
    onSelect: (String) -> Unit,
    onClearDragSelection: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onEdit: (ScheduleEvent) -> Unit,
    onDelete: (String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val state = rememberLazyGridState()
    val haptics = rememberAppHaptics()
    val selecting = selectedIds.isNotEmpty()
    val eventIds = remember(events) { events.map { it.id } }
    var drag by remember(eventIds, grid) { mutableStateOf<EventLibraryDrag?>(null) }
    val edge = with(LocalDensity.current) { 48.dp.toPx() }
    LaunchedEffect(drag?.id) {
        if (drag == null) return@LaunchedEffect
        var previousFrame = withFrameNanos { it }
        while (true) {
            val frame = withFrameNanos { it }
            val held = drag ?: break
            val layout = state.layoutInfo
            val distance = when {
                held.finger.y < layout.viewportStartOffset + edge ->
                    held.finger.y - (layout.viewportStartOffset + edge)
                held.finger.y > layout.viewportEndOffset - edge ->
                    held.finger.y - (layout.viewportEndOffset - edge)
                else -> 0f
            }
            if (distance != 0f) {
                val frameSeconds = ((frame - previousFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                state.scrollBy(distance.coerceIn(-edge, edge) * 14 * frameSeconds)
            }
            previousFrame = frame
        }
    }
    var pendingDelete by remember { mutableStateOf<ScheduleEvent?>(null) }
    pendingDelete?.let { target ->
        AppAlertDialog(
            onDismissRequest = { pendingDelete = null },
            tone = AppDialogTone.Danger,
            icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.schedule_event_delete_title)) },
            text = {
                Text(
                    stringResource(
                        if (target.isRecurring) {
                            R.string.schedule_event_delete_body_repeat
                        } else {
                            R.string.schedule_event_delete_body
                        },
                        target.title,
                    ),
                )
            },
            confirmButton = {
                AppDialogDangerButton(onClick = {
                    onDelete(target.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.schedule_action_delete)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
            },
        )
    }

    val targetId = drag?.let { state.layoutInfo.dropTarget(it) }
    LazyVerticalGrid(
        columns = libraryColumns(grid),
        modifier = Modifier.fillMaxSize().testTag(if (grid) "library-grid" else "library-list"),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 10.dp),
    ) {
        itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
            val currentDrag = drag?.takeIf { it.id == event.id }
            var rowPosition by remember { mutableStateOf(Offset.Zero) }
            val pinnable = LocalPinnableContainer.current
            val move = rememberUpdatedState(onMove)
            val select = rememberUpdatedState(onSelect)
            val clearDragSelection = rememberUpdatedState(onClearDragSelection)
            val canReorder = rememberUpdatedState(reorderEnabled)
            val isSelecting = rememberUpdatedState(selecting)
            val gesture = Modifier.pointerInput(event.id, eventIds, pinnable, haptics, grid) {
                var held: EventLibraryDrag? = null
                var movement = Offset.Zero
                var pin: PinnableContainer.PinnedHandle? = null

                fun clearDrag() {
                    pin?.release()
                    pin = null
                    held = null
                    if (drag?.id == event.id) drag = null
                }

                try {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { position ->
                            val item = if (isSelecting.value || !canReorder.value) null else
                                state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == event.id }
                            held = item?.let {
                                val origin = Offset(it.offset.x.toFloat(), it.offset.y.toFloat())
                                EventLibraryDrag(event.id, origin, position, origin + position)
                            }
                            if (held != null) pin = pinnable?.pin()
                            movement = Offset.Zero
                            haptics.heavy()
                            select.value(event.id)
                        },
                        onDrag = { _, delta ->
                            movement += delta
                            val start = held
                            if (start != null && canReorder.value &&
                                (drag?.id == event.id ||
                                    (if (grid) movement.getDistance() > viewConfiguration.touchSlop
                                    else abs(movement.y) > viewConfiguration.touchSlop && abs(movement.y) > abs(movement.x)))
                            ) {
                                if (drag?.id != event.id) clearDragSelection.value(event.id)
                                drag = start.copy(finger = start.finger + movement)
                            }
                        },
                        onDragEnd = {
                            val finished = drag?.takeIf { it.id == event.id }
                            val drop = finished?.let { state.layoutInfo.dropTarget(it) }
                            clearDrag()
                            if (drop != null && canReorder.value) {
                                move.value(event.id, drop)
                            }
                        },
                        onDragCancel = ::clearDrag,
                    )
                } finally {
                    clearDrag()
                }
            }
            val previous = eventIds.getOrNull(index - 1)
            val nextId = eventIds.getOrNull(index + 1)
            Box(
                libraryItemMotion()
                    .zIndex(if (currentDrag != null) 1f else 0f)
                    .onPlaced { rowPosition = it.positionInParent() }
                    .graphicsLayer {
                        translationX = if (grid && currentDrag != null) currentDrag.position.x - currentDrag.origin.x else 0f
                        translationY = currentDrag?.let { it.position.y - state.layoutInfo.viewportStartOffset - rowPosition.y } ?: 0f
                    },
            ) {
                val next = remember(event, today) { event.nextOccurrence(today) }
                EventLibraryRow(
                    event = event,
                    grid = grid,
                    shownDate = next ?: event.localDate,
                    past = next == null,
                    selecting = selecting,
                    isSelected = event.id in selectedIds,
                    highlighted = targetId == event.id || currentDrag != null,
                    dragging = currentDrag != null,
                    gesture = gesture,
                    onClick = { if (selecting) onToggleSelection(event.id) else onEdit(event) },
                    onSelect = { onSelect(event.id) },
                    onMoveUp = if (reorderEnabled && previous != null) ({ onMove(event.id, previous) }) else null,
                    onMoveDown = if (reorderEnabled && nextId != null) ({ onMove(event.id, nextId) }) else null,
                    onDelete = { pendingDelete = event },
                )
            }
        }
    }
}

@Composable
private fun EventLibraryRow(
    event: ScheduleEvent,
    grid: Boolean,
    shownDate: LocalDate?,
    past: Boolean,
    selecting: Boolean,
    isSelected: Boolean,
    highlighted: Boolean,
    dragging: Boolean,
    gesture: Modifier,
    onClick: () -> Unit,
    onSelect: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val colors = eventColors(event)
    val press = remember { MutableInteractionSource() }
    val selectionLabel = stringResource(R.string.library_management_select)
    val moveUp = stringResource(R.string.library_management_move_up)
    val moveDown = stringResource(R.string.library_management_move_down)
    val shape = RoundedCornerShape(if (grid) 20.dp else 18.dp)
    val menu = @Composable {
        LibraryCardMenu(onEdit = onClick, onSelect = onSelect, onDelete = onDelete, inGrid = grid,
            modifier = if (grid) Modifier else Modifier.padding(end = 8.dp)) { dismiss ->
            onMoveUp?.let { action ->
                LibraryMenuAction(moveUp, Icons.Rounded.ArrowUpward) { dismiss(); action() }
            }
            onMoveDown?.let { action ->
                LibraryMenuAction(moveDown, Icons.Rounded.ArrowDownward) { dismiss(); action() }
            }
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (past && !highlighted && !selecting) 0.55f else 1f)
            .pressFeedback(press),
        shape = shape,
        color = when {
            isSelected -> MaterialTheme.colorScheme.secondaryContainer
            grid -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = when {
            highlighted || isSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            grid -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        },
        shadowElevation = if (dragging) 8.dp else 0.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .testTag("event-library-card")
                    .semantics {
                        if (selecting) selected = isSelected
                        onLongClick(label = selectionLabel) { onSelect(); true }
                        customActions = buildList {
                            onMoveUp?.let { action -> add(CustomAccessibilityAction(moveUp) { action(); true }) }
                            onMoveDown?.let { action -> add(CustomAccessibilityAction(moveDown) { action(); true }) }
                        }
                    }
                    .clickable(interactionSource = press, indication = ripple(), role = Role.Button, onClick = onClick)
                    // The inner detector consumes release after a hold before clickable can handle it.
                    .then(gesture)
                    .padding(if (grid) PaddingValues(0.dp)
                        else PaddingValues(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) content@{
                if (grid) {
                    EventTileContent(event, colors, shownDate, past) {
                        if (selecting) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { LibrarySelectionMark(isSelected) }
                        else menu()
                    }
                    return@content
                }
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(colors.container)
                        .border(1.dp, colors.onContainer.copy(alpha = 0.4f), CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val whenText = buildString {
                        shownDate?.let { append(formatPickerDate(it)).append("  ") }
                        append(event.timeRangeText())
                    }
                    Text(
                        text = whenText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val extra = listOfNotNull(
                        if (event.isRecurring) repeatText(event) else null,
                        event.location.takeIf { it.isNotBlank() },
                        if (past) stringResource(R.string.schedule_event_past) else null,
                    ).joinToString("  ")
                    if (extra.isNotEmpty()) {
                        Text(
                            text = extra,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (selecting) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.padding(horizontal = 12.dp)) { LibrarySelectionMark(isSelected) }
                }
            }
            if (!selecting && !grid) menu()
        }
    }
}
