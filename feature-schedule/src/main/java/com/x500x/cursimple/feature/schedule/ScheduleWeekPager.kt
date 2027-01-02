package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
internal fun ScheduleWeekPager(
    state: PagerState,
    userScrollEnabled: Boolean,
    content: @Composable PagerScope.(Int) -> Unit,
) {
    val limit = with(LocalDensity.current) { 24.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val edge = remember(state, state.pageCount, userScrollEnabled, limit, rtl) { WeekEdgePull(state, limit, rtl) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = state,
            modifier = Modifier.testTag("schedule-week-pager").fillMaxSize().nestedScroll(edge),
            beyondViewportPageCount = 1,
            pageSpacing = 8.dp,
            userScrollEnabled = userScrollEnabled,
            pageContent = content,
        )
        WeekEdgeHint(state, edge, Modifier.align(Alignment.BottomCenter))
    }
}

// Keep the first bit of native resistance. Further outward movement should not measure or
// stretch the timetable again. This accumulator is deliberately not observable Compose state.
private class WeekEdgePull(
    private val state: PagerState,
    private val limit: Float,
    private val rtl: Boolean,
) : NestedScrollConnection {
    private var pull = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.x == 0f || !state.isScrollInProgress) return Offset.Zero
        val dx = if (rtl) -available.x else available.x
        if (dx * pull < 0f) pull = 0f
        val canPage = if (dx > 0f) state.canScrollBackward else state.canScrollForward
        if (canPage) return Offset.Zero
        if (abs(pull) >= limit) return Offset(available.x, 0f)
        val remaining = limit - abs(pull)
        if (abs(dx) <= remaining) {
            pull += dx
            return Offset.Zero
        }
        pull = if (dx > 0f) limit else -limit
        return Offset(if (available.x > 0f) available.x - remaining else available.x + remaining, 0f)
    }

    fun finish(cancelled: Boolean): Int? {
        val distance = pull
        pull = 0f
        return when {
            cancelled -> null
            distance >= limit && !state.canScrollBackward -> R.string.schedule_edge_first_week
            distance <= -limit && !state.canScrollForward -> R.string.schedule_edge_last_week
            else -> null
        }
    }
}

@Composable
private fun WeekEdgeHint(state: PagerState, edge: WeekEdgePull, modifier: Modifier) {
    var message by remember(edge) { mutableStateOf<Int?>(null) }
    LaunchedEffect(edge) {
        state.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Stop -> message = edge.finish(cancelled = false)
                is DragInteraction.Cancel -> message = edge.finish(cancelled = true)
            }
        }
    }
    val text = message ?: return
    val movedAway = if (text == R.string.schedule_edge_first_week) state.canScrollBackward else state.canScrollForward
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(text, movedAway) {
        if (!movedAway) {
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 1_500L, containsText = true,
            ) ?: 1_500L
            delay(timeout)
        }
        message = null
    }
    if (movedAway) return
    Text(
        text = stringResource(text),
        modifier = modifier.padding(16.dp)
            .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.inverseOnSurface,
        style = MaterialTheme.typography.bodyMedium,
    )
}
