package com.x500x.cursimple.feature.plugin

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.x500x.cursimple.core.plugin.pluginErrorText
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppSearchField
import com.x500x.cursimple.feature.plugin.ui.appItemMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

/**
 * Full-screen Material 3 review & execution dialog for batch-updating installed plugins and components.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchPluginUpdateDialog(
    state: BatchPluginUpdateState,
    onToggleItem: (String) -> Unit,
    onSetAllSelected: (Boolean, Set<String>?) -> Unit,
    onRetryItem: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(BatchUpdateFilter.All) }
    var expandedKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val visibleItems = remember(state.items, query, filter) {
        filterBatchUpdateItems(state.items, query, filter)
    }
    val visibleInstallableKeys = remember(visibleItems) {
        visibleItems.filter { it.canInstall }.mapTo(linkedSetOf()) { it.installKey }
    }
    val allVisibleSelected = visibleInstallableKeys.isNotEmpty() &&
        visibleItems.filter { it.canInstall }.all { it.selected }

    Dialog(
        onDismissRequest = { if (!state.installing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        com.x500x.cursimple.feature.plugin.extension.ExtensionDialogSystemBars()
        CompositionLocalProvider(LocalContext provides context) {
        val focusManager = LocalFocusManager.current
        val entrance = remember(motionEnabled) { Animatable(if (motionEnabled) 0f else 1f) }
        LaunchedEffect(motionEnabled) {
            if (motionEnabled) {
                entrance.snapTo(0f)
                entrance.animateTo(1f, tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate))
            } else {
                entrance.snapTo(1f)
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = entrance.value
                    alpha = p
                    translationY = with(density) { 24.dp.toPx() } * (1f - p)
                }
                .testTag("batch-update-dialog"),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .wrapContentWidth()
                    .widthIn(max = 720.dp)
                    .fillMaxWidth(),
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppCircleIconButton(
                        onClick = {
                            haptics.click()
                            onDismiss()
                        },
                        enabled = !state.installing,
                        modifier = Modifier.testTag("batch-update-back"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.plugin_action_back),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.plugin_batch_update_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = when {
                            state.completed -> stringResource(R.string.plugin_batch_update_subtitle_done)
                            state.installing -> stringResource(
                                R.string.plugin_batch_update_subtitle_installing,
                                state.succeededCount + state.failedCount,
                                state.items.count { it.selected && (it.canInstall || it.stage == BatchUpdateItemStage.Installing || it.stage == BatchUpdateItemStage.Succeeded || it.stage == BatchUpdateItemStage.Failed) },
                            )
                            state.preparing -> stringResource(
                                R.string.plugin_batch_update_subtitle_preparing,
                                state.preparedCount,
                                state.totalCount,
                            )
                            else -> stringResource(R.string.plugin_batch_update_subtitle_total, state.totalCount)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!state.installing && !state.completed && visibleInstallableKeys.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                haptics.click()
                                onSetAllSelected(!allVisibleSelected, visibleInstallableKeys)
                            },
                            modifier = Modifier.testTag("batch-update-toggle-all"),
                        ) {
                            Text(
                                stringResource(
                                    if (allVisibleSelected) R.string.plugin_batch_update_deselect_all
                                    else R.string.plugin_batch_update_select_all,
                                ),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("batch-update-list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "safety-summary") {
                        BatchUpdateSafetySummaryCard(state = state)
                    }

                    item(key = "search-and-filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppSearchField(
                                query = query,
                                onQueryChange = { query = it },
                                hint = stringResource(R.string.plugin_batch_update_search_hint),
                                clearLabel = stringResource(R.string.plugin_catalog_clear_search),
                                label = stringResource(R.string.plugin_batch_update_search_label),
                                fieldModifier = Modifier.testTag("batch-update-search"),
                                clearModifier = Modifier.testTag("batch-update-search-clear"),
                                cornerRadius = 24.dp,
                                minHeight = 48.dp,
                                borderWidth = 1.2.dp,
                            )
                            if (state.hasPlugins && state.hasExtensions) {
                                val pluginCount = state.items.count { !it.isExtension }
                                val extensionCount = state.items.count { it.isExtension }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BatchFilterPill(
                                        label = stringResource(R.string.plugin_batch_update_filter_all, state.totalCount),
                                        selected = filter == BatchUpdateFilter.All,
                                        onClick = { filter = BatchUpdateFilter.All },
                                        tag = "batch-update-filter-all",
                                    )
                                    BatchFilterPill(
                                        label = stringResource(R.string.plugin_batch_update_filter_plugins, pluginCount),
                                        selected = filter == BatchUpdateFilter.Plugins,
                                        onClick = { filter = BatchUpdateFilter.Plugins },
                                        tag = "batch-update-filter-plugins",
                                    )
                                    BatchFilterPill(
                                        label = stringResource(R.string.plugin_batch_update_filter_extensions, extensionCount),
                                        selected = filter == BatchUpdateFilter.Extensions,
                                        onClick = { filter = BatchUpdateFilter.Extensions },
                                        tag = "batch-update-filter-extensions",
                                    )
                                }
                            }
                        }
                    }

                    if (visibleItems.isEmpty()) {
                        item(key = "empty-search") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.plugin_batch_update_search_empty, query.trim()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                                )
                            }
                        }
                    } else {
                        items(visibleItems, key = { it.installKey }) { item ->
                            val expanded = item.installKey in expandedKeys
                            Box(appItemMotion()) {
                                BatchUpdateItemCard(
                                    item = item,
                                    expanded = expanded,
                                    installing = state.installing,
                                    completed = state.completed,
                                    onToggleExpand = {
                                        haptics.click()
                                        expandedKeys = if (expanded) {
                                            expandedKeys - item.installKey
                                        } else {
                                            expandedKeys + item.installKey
                                        }
                                    },
                                    onToggleSelect = {
                                        haptics.click()
                                        onToggleItem(item.installKey)
                                    },
                                    onRetry = {
                                        haptics.click()
                                        onRetryItem(item.installKey)
                                    },
                                )
                            }
                        }
                    }
                }

                // Sticky bottom bar
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.completed) {
                        Button(
                            onClick = {
                                haptics.click()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("batch-update-done"),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Text(stringResource(R.string.plugin_batch_update_done_action))
                        }
                    } else {
                        AppOutlinedButton(
                            onClick = {
                                haptics.click()
                                onDismiss()
                            },
                            enabled = !state.installing,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch-update-cancel"),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Text(stringResource(R.string.plugin_action_cancel))
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                haptics.click()
                                onConfirm()
                            },
                            enabled = !state.preparing && !state.installing && state.selectedCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("batch-update-confirm"),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            if (state.installing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.plugin_batch_update_confirm_installing))
                            } else if (state.preparing) {
                                Text(
                                    stringResource(
                                        R.string.plugin_batch_update_confirm_preparing,
                                        state.preparedCount,
                                        state.totalCount,
                                    ),
                                )
                            } else if (state.selectedCount > 0) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.plugin_batch_update_confirm, state.selectedCount))
                            } else {
                                Text(stringResource(R.string.plugin_batch_update_confirm_empty))
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private data class SummaryStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val borderColor: Color,
    val iconBgColor: Color,
    val iconTint: Color,
    val titleColor: Color,
    val bodyColor: Color,
    val title: String,
    val body: String,
)

@Composable
private fun BatchUpdateSafetySummaryCard(state: BatchPluginUpdateState) {
    val colors = MaterialTheme.colorScheme
    val style = when {
        state.completed && state.failedCount == 0 -> SummaryStyle(
            icon = Icons.Rounded.CheckCircle,
            containerColor = colors.primaryContainer.copy(alpha = 0.65f),
            borderColor = colors.primary.copy(alpha = 0.28f),
            iconBgColor = colors.primary.copy(alpha = 0.16f),
            iconTint = colors.primary,
            titleColor = colors.onPrimaryContainer,
            bodyColor = colors.onPrimaryContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_done_all_title, state.succeededCount),
            body = stringResource(R.string.plugin_batch_update_done_all_body),
        )
        state.completed -> SummaryStyle(
            icon = Icons.Rounded.GppMaybe,
            containerColor = colors.tertiaryContainer.copy(alpha = 0.68f),
            borderColor = colors.tertiary.copy(alpha = 0.32f),
            iconBgColor = colors.tertiary.copy(alpha = 0.16f),
            iconTint = colors.tertiary,
            titleColor = colors.onTertiaryContainer,
            bodyColor = colors.onTertiaryContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_done_partial_title, state.succeededCount, state.failedCount),
            body = stringResource(R.string.plugin_batch_update_done_partial_body),
        )
        state.preparing -> SummaryStyle(
            icon = Icons.Rounded.VerifiedUser,
            containerColor = colors.surfaceVariant.copy(alpha = 0.65f),
            borderColor = colors.outlineVariant.copy(alpha = 0.6f),
            iconBgColor = colors.primary.copy(alpha = 0.14f),
            iconTint = colors.primary,
            titleColor = colors.onSurface,
            bodyColor = colors.onSurfaceVariant,
            title = stringResource(R.string.plugin_batch_update_safety_checking_title),
            body = stringResource(R.string.plugin_batch_update_safety_checking_body, state.preparedCount, state.totalCount),
        )
        state.readyCount == 0 -> SummaryStyle(
            icon = Icons.Rounded.GppBad,
            containerColor = colors.errorContainer.copy(alpha = 0.65f),
            borderColor = colors.error.copy(alpha = 0.30f),
            iconBgColor = colors.error.copy(alpha = 0.14f),
            iconTint = colors.error,
            titleColor = colors.onErrorContainer,
            bodyColor = colors.onErrorContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_safety_all_blocked_title),
            body = stringResource(R.string.plugin_batch_update_safety_all_blocked_body),
        )
        state.blockedCount > 0 -> SummaryStyle(
            icon = Icons.Rounded.GppMaybe,
            containerColor = colors.tertiaryContainer.copy(alpha = 0.68f),
            borderColor = colors.tertiary.copy(alpha = 0.30f),
            iconBgColor = colors.tertiary.copy(alpha = 0.16f),
            iconTint = colors.tertiary,
            titleColor = colors.onTertiaryContainer,
            bodyColor = colors.onTertiaryContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_safety_blocked_title, state.readyCount, state.blockedCount),
            body = stringResource(R.string.plugin_batch_update_safety_blocked_body),
        )
        state.reviewCount > 0 -> SummaryStyle(
            icon = Icons.Rounded.GppMaybe,
            containerColor = colors.tertiaryContainer.copy(alpha = 0.68f),
            borderColor = colors.tertiary.copy(alpha = 0.30f),
            iconBgColor = colors.tertiary.copy(alpha = 0.16f),
            iconTint = colors.tertiary,
            titleColor = colors.onTertiaryContainer,
            bodyColor = colors.onTertiaryContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_safety_review_title, state.readyCount, state.reviewCount),
            body = stringResource(R.string.plugin_batch_update_safety_review_body),
        )
        else -> SummaryStyle(
            icon = Icons.Rounded.VerifiedUser,
            containerColor = colors.primaryContainer.copy(alpha = 0.65f),
            borderColor = colors.primary.copy(alpha = 0.28f),
            iconBgColor = colors.primary.copy(alpha = 0.16f),
            iconTint = colors.primary,
            titleColor = colors.onPrimaryContainer,
            bodyColor = colors.onPrimaryContainer.copy(alpha = 0.85f),
            title = stringResource(R.string.plugin_batch_update_safety_safe_title, state.readyCount),
            body = stringResource(R.string.plugin_batch_update_safety_safe_body),
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = style.containerColor,
        border = BorderStroke(1.dp, style.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch-update-safety-summary"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(style.iconBgColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(style.icon, contentDescription = null, tint = style.iconTint, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = style.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = style.titleColor,
                    )
                    Text(
                        text = style.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.bodyColor,
                    )
                }
            }
            if (state.preparing && state.totalCount > 0) {
                LinearProgressIndicator(
                    progress = { (state.preparedCount.toFloat() / state.totalCount.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            } else if (state.installing) {
                val activeTotal = state.items.count {
                    it.selected && (it.canInstall || it.stage == BatchUpdateItemStage.Installing || it.stage == BatchUpdateItemStage.Succeeded || it.stage == BatchUpdateItemStage.Failed)
                }.coerceAtLeast(1)
                LinearProgressIndicator(
                    progress = { ((state.succeededCount + state.failedCount).toFloat() / activeTotal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
        }
    }
}

@Composable
private fun BatchFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "batch_filter_bg",
    )
    Surface(
        onClick = {
            if (!selected) {
                haptics.click()
                onClick()
            }
        },
        interactionSource = press,
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .pressFeedback(press)
            .testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchUpdateItemCard(
    item: BatchUpdateItemState,
    expanded: Boolean,
    installing: Boolean,
    completed: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelect: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val chevronRotation = AppMotion.chevronRotation(expanded, motionEnabled)
    val colors = MaterialTheme.colorScheme
    val rowInteraction = remember { MutableInteractionSource() }
    val expandDesc = stringResource(
        if (expanded) R.string.plugin_batch_update_collapse else R.string.plugin_batch_update_expand,
    )

    val (badgeLabel, badgeBg, badgeFg) = when {
        item.stage == BatchUpdateItemStage.Queued || item.stage == BatchUpdateItemStage.Checking ->
            Triple(stringResource(R.string.plugin_batch_update_badge_checking), colors.surfaceVariant, colors.onSurfaceVariant)
        item.stage == BatchUpdateItemStage.Downloading ->
            Triple(stringResource(R.string.plugin_batch_update_badge_downloading), colors.secondaryContainer, colors.onSecondaryContainer)
        item.stage == BatchUpdateItemStage.Installing ->
            Triple(stringResource(R.string.plugin_batch_update_badge_installing), colors.primaryContainer, colors.onPrimaryContainer)
        item.stage == BatchUpdateItemStage.Succeeded ->
            Triple(stringResource(R.string.plugin_batch_update_badge_succeeded), colors.primaryContainer, colors.onPrimaryContainer)
        item.stage == BatchUpdateItemStage.Failed ->
            Triple(stringResource(R.string.plugin_batch_update_badge_failed), colors.errorContainer, colors.onErrorContainer)
        item.safety == BatchUpdateSafety.Safe ->
            Triple(stringResource(R.string.plugin_batch_update_badge_safe), colors.primaryContainer.copy(alpha = 0.72f), colors.onPrimaryContainer)
        item.safety == BatchUpdateSafety.NeedsReview ->
            Triple(stringResource(R.string.plugin_batch_update_badge_review), colors.tertiaryContainer, colors.onTertiaryContainer)
        else ->
            Triple(stringResource(R.string.plugin_batch_update_badge_blocked), colors.errorContainer, colors.onErrorContainer)
    }

    val borderColor = when {
        item.stage == BatchUpdateItemStage.Succeeded ->
            colors.primary.copy(alpha = 0.35f)
        item.stage == BatchUpdateItemStage.Failed || item.safety == BatchUpdateSafety.Blocked ->
            colors.error.copy(alpha = 0.35f)
        item.safety == BatchUpdateSafety.NeedsReview ->
            colors.tertiary.copy(alpha = 0.38f)
        expanded -> colors.primary.copy(alpha = 0.45f)
        else -> colors.outlineVariant.copy(alpha = 0.65f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch-update-item-${item.installKey}"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        interactionSource = rowInteraction,
                        indication = ripple(),
                        onClickLabel = expandDesc,
                    ) { onToggleExpand() }
                    .padding(start = 4.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                    .testTag("batch-update-toggle-${item.installKey}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when (item.stage) {
                        BatchUpdateItemStage.Checking,
                        BatchUpdateItemStage.Downloading,
                        BatchUpdateItemStage.Installing,
                        -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        BatchUpdateItemStage.Succeeded -> Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        BatchUpdateItemStage.Failed -> Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colors.error,
                            modifier = Modifier.size(22.dp),
                        )
                        else -> Checkbox(
                            checked = item.selected && item.canInstall,
                            onCheckedChange = { onToggleSelect() },
                            enabled = item.canInstall && !installing && !completed,
                            modifier = Modifier.testTag("batch-update-check-${item.installKey}"),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = item.preview?.manifest?.name?.takeIf { it.isNotBlank() } ?: item.record.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant,
                        ) {
                            Text(
                                text = stringResource(
                                    if (item.isExtension) R.string.plugin_batch_update_kind_extension
                                    else R.string.plugin_batch_update_kind_plugin,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        val versionLine = if (item.stage == BatchUpdateItemStage.Succeeded) {
                            displayVersion(item.record.version)
                        } else {
                            "${displayVersion(item.record.version)} → ${displayVersion(item.targetVersion)}"
                        }
                        Text(
                            text = versionLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        item.packageSizeBytes?.takeIf { it > 0L }?.let { bytes ->
                            Text(
                                text = Formatter.formatShortFileSize(context, bytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeBg,
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }

                    if (item.stage == BatchUpdateItemStage.Downloading) {
                        val progress = item.downloadProgress
                        val frac = progress?.totalBytes?.takeIf { it > 0L }?.let { total ->
                            (progress.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        }
                        if (frac != null) {
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp).height(3.dp),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp).height(3.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = expandDesc,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                        .semantics { contentDescription = expandDesc },
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) {
                BatchUpdateItemDetails(
                    item = item,
                    installing = installing,
                    completed = completed,
                    onRetry = onRetry,
                )
            }
        }
    }
}

@Composable
private fun BatchUpdateItemDetails(
    item: BatchUpdateItemState,
    installing: Boolean,
    completed: Boolean,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val preview = item.preview
    val manifest = preview?.manifest
    val origin = item.origin

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            .testTag("batch-update-detail-${item.installKey}"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))

        // Failure or blocking reason
        val blockReason = preview?.let(::pluginInstallBlockReason)?.let { context.pluginInstallBlockReasonText(it) }
        val errorMessage = when {
            blockReason != null -> blockReason
            item.releaseAssetMissing -> stringResource(R.string.plugin_batch_update_asset_missing)
            item.failureError != null -> context.pluginErrorText(item.failureError) ?: item.failureError.message
            else -> null
        }
        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.errorContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onErrorContainer,
                    )
                    if (item.stage == BatchUpdateItemStage.Failed && !installing && !completed) {
                        AppOutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("batch-update-retry-${item.installKey}"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.plugin_batch_update_retry_item))
                        }
                    }
                }
            }
        }

        // Description
        val description = origin?.description?.takeIf { it.isNotBlank() }
            ?: manifest?.description?.takeIf { it.isNotBlank() }
            ?: item.repo.description.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.plugin_detail_no_description)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface.copy(alpha = 0.88f),
        )

        // Permission / host delta highlight
        if (preview != null) {
            if (item.newlyAddedPermissions.isNotEmpty() || item.newlyAddedHosts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.tertiaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, colors.tertiary.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.newlyAddedPermissions.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.plugin_batch_update_new_permissions),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onTertiaryContainer,
                            )
                            context.pluginPermissionListText(pluginPermissionList(item.newlyAddedPermissions)).forEach { perm ->
                                Text(
                                    text = perm,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onTertiaryContainer,
                                )
                            }
                        }
                        if (item.newlyAddedHosts.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.plugin_batch_update_new_hosts),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onTertiaryContainer,
                            )
                            item.newlyAddedHosts.forEach { host ->
                                Text(
                                    text = host,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = colors.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            } else if (item.safety == BatchUpdateSafety.Safe) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.plugin_batch_update_no_permission_changes),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                    )
                }
            }

            // Integrity, source & technical details card
            val loadedManifest = preview.manifest
            val source = origin?.registrySource?.takeIf { it.isNotBlank() }
                ?: origin?.repoSlug?.takeIf { it.isNotBlank() }
                ?: item.repo.fullName
            val sourceLabel = if (isPublicMarketSource(source)) {
                stringResource(R.string.plugin_catalog_public_source)
            } else source
            val undeclared = stringResource(R.string.plugin_detail_value_undeclared)

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_install_field_checksum),
                        value = stringResource(pluginChecksumLabelRes(preview.checksumVerified)),
                        valueColor = if (preview.checksumVerified) colors.primary else colors.error,
                    )
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_install_field_signature),
                        value = context.pluginSignatureText(pluginSignatureLabel(preview.signatureStatus, preview.signerFingerprint)),
                    )
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_install_section_source),
                        value = sourceLabel,
                    )
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_detail_field_plugin_id),
                        value = loadedManifest.id,
                        monospace = true,
                    )
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_detail_field_publisher),
                        value = loadedManifest.publisher.ifBlank { undeclared },
                    )
                    BatchMetaRow(
                        label = stringResource(R.string.plugin_repo_field_full_name),
                        value = origin?.repoSlug ?: item.repo.fullName,
                        monospace = true,
                    )
                }
            }

            // Full permissions & allowed hosts
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.plugin_install_section_permissions),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                context.pluginPermissionListText(pluginPermissionList(loadedManifest.permissions)).forEach { label ->
                    Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                }
            }
            val allowedHosts = loadedManifest.allowedHosts.filter { it.isNotBlank() }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.plugin_install_section_allowed_hosts),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                if (allowedHosts.isEmpty()) {
                    Text(
                        stringResource(R.string.plugin_install_allowed_hosts_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    allowedHosts.forEach { host ->
                        Text(
                            host,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchMetaRow(
    label: String,
    value: String,
    monospace: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp)
            } else {
                MaterialTheme.typography.bodySmall
            },
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
