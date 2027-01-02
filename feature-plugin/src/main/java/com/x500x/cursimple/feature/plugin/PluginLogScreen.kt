package com.x500x.cursimple.feature.plugin

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedTextField
import com.x500x.cursimple.feature.plugin.ui.AppAssistChip
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.x500x.cursimple.core.plugin.logging.PluginLogBuffer
import com.x500x.cursimple.core.plugin.logging.PluginLogEntry
import com.x500x.cursimple.core.plugin.logging.PluginLogLevel
import com.x500x.cursimple.core.plugin.logging.PluginLogSource
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginLogScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    buffer: PluginLogBuffer = PluginLogBuffer.instance,
) {
    val revision by buffer.revision.collectAsStateWithLifecycle()
    val entries = remember(buffer, revision) { buffer.snapshot() }
    var levelFilter by rememberSaveable { mutableStateOf<PluginLogLevel?>(null) }
    var sourceFilter by rememberSaveable { mutableStateOf<PluginLogSource?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var pinnedTraceId by rememberSaveable { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.plugin_log_title)
    val clearedText = stringResource(R.string.plugin_log_cleared)
    val copiedOneText = stringResource(R.string.plugin_log_copied_one)
    val listState = rememberLazyListState()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    val filtered = remember(entries, levelFilter, sourceFilter, query, pinnedTraceId) {
        val search = query.trim()
        if (levelFilter == null && sourceFilter == null && pinnedTraceId == null && search.isEmpty()) {
            return@remember entries.asReversed()
        }
        entries.asReversed().filter { entry ->
            (levelFilter == null || entry.level == levelFilter) &&
                (sourceFilter == null || entry.source == sourceFilter) &&
                (pinnedTraceId == null || entry.traceId == pinnedTraceId) &&
                (search.isEmpty() || entry.matches(search))
        }
    }
    val copiedCountText = pluralStringResource(R.plurals.plugin_log_copied_count, filtered.size, filtered.size)

    val haptics = rememberAppHaptics()
    if (confirmClear) {
        AppAlertDialog(
            onDismissRequest = { confirmClear = false },
            tone = AppDialogTone.Danger,
            title = { Text(stringResource(R.string.plugin_log_clear_title)) },
            text = { Text(stringResource(R.string.plugin_log_clear_confirm)) },
            confirmButton = {
                AppDialogDangerButton(onClick = {
                    confirmClear = false
                    buffer.clear()
                    pinnedTraceId = null
                    Toast.makeText(context, clearedText, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.plugin_log_action_clear)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.plugin_action_cancel)) }
            },
        )
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(clipLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    AppCircleIconButton(
                        onClick = { haptics.click(); onBack() },
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.plugin_action_back),
                        )
                    }
                },
                actions = {
                    Box(Modifier.padding(end = 8.dp)) {
                        AppCircleIconButton(onClick = { haptics.click(); menuOpen = true }) {
                            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.plugin_log_actions))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plugin_log_action_copy_all)) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                enabled = filtered.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    coroutineScope.launch {
                                        val lines = withContext(Dispatchers.Default) { filtered.joinToString("\n") { it.toJsonLine() } }
                                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(clipLabel, lines)))
                                        Toast.makeText(context, copiedCountText, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plugin_log_action_scroll_top)) },
                                leadingIcon = { Icon(Icons.Rounded.VerticalAlignTop, null) },
                                onClick = {
                                    menuOpen = false
                                    coroutineScope.launch { listState.scrollToItem(0) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.plugin_log_action_clear), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                enabled = entries.isNotEmpty(),
                                onClick = { menuOpen = false; confirmClear = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            FilterBar(
                levelFilter = levelFilter,
                onLevelFilter = { levelFilter = it },
                sourceFilter = sourceFilter,
                onSourceFilter = { sourceFilter = it },
                query = query,
                onQueryChange = { query = it },
                pinnedTraceId = pinnedTraceId,
                onClearPinnedTrace = { pinnedTraceId = null },
                totalCount = entries.size,
                shownCount = filtered.size,
            )
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (entries.isEmpty()) {
                            stringResource(R.string.plugin_log_empty)
                        } else {
                            stringResource(R.string.plugin_log_no_match)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // Override the keyed anchor only when following the newest event at the top.
                SideEffect {
                    if (!listState.isScrollInProgress && !listState.canScrollBackward) {
                        val top = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key
                        if (top != null && top != filtered.first().sequence) listState.requestScrollToItem(0)
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.sequence }) { entry ->
                        LogEntryRow(
                            entry = entry,
                            onPinTrace = { entry.traceId?.let { pinnedTraceId = it } },
                            onCopy = {
                                coroutineScope.launch {
                                    val label = clipLabel
                                    clipboard.setClipEntry(
                                        ClipEntry(ClipData.newPlainText(label, entry.toJsonLine())),
                                    )
                                    Toast.makeText(
                                        context,
                                        copiedOneText,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterBar(
    levelFilter: PluginLogLevel?,
    onLevelFilter: (PluginLogLevel?) -> Unit,
    sourceFilter: PluginLogSource?,
    onSourceFilter: (PluginLogSource?) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    pinnedTraceId: String?,
    onClearPinnedTrace: () -> Unit,
    totalCount: Int,
    shownCount: Int,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppOutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            placeholder = { Text(stringResource(R.string.plugin_log_search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            LogFilter(
                label = stringResource(R.string.plugin_log_filter_all_levels),
                selectedLabel = stringResource(R.string.plugin_log_level, levelFilter?.short.orEmpty()),
                options = PluginLogLevel.entries,
                selected = levelFilter,
                display = { it.short },
                onSelect = onLevelFilter,
            )
            LogFilter(
                label = stringResource(R.string.plugin_log_filter_all_sources),
                selectedLabel = stringResource(R.string.plugin_log_source, sourceFilter?.token.orEmpty()),
                options = PluginLogSource.entries,
                selected = sourceFilter,
                display = { it.token },
                onSelect = onSourceFilter,
            )
        }
        if (pinnedTraceId != null) {
            AppAssistChip(
                onClick = onClearPinnedTrace,
                label = {
                    Text(
                        stringResource(
                            R.string.plugin_log_filter_trace_chip,
                            pinnedTraceId.takeLast(8),
                        ),
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            )
        }
        Text(
            text = stringResource(R.string.plugin_log_count, shownCount, totalCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun <Option : Any> LogFilter(
    label: String,
    selectedLabel: String,
    options: List<Option>,
    selected: Option?,
    display: (Option) -> String,
    onSelect: (Option?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AppFilterChip(
            selected = selected != null,
            onClick = { expanded = true },
            label = { Text(if (selected == null) label else selectedLabel) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(20.dp)) },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            (listOf(null) + options).forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option == null) label else display(option)) },
                    trailingIcon = if (option == selected) ({ Icon(Icons.Rounded.Check, null) }) else null,
                    onClick = { expanded = false; onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun LogEntryRow(
    entry: PluginLogEntry,
    onPinTrace: () -> Unit,
    onCopy: () -> Unit,
) {
    var expanded by remember(entry.sequence) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        LogEntryBody(entry, expanded, onPinTrace, onCopy)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogEntryBody(entry: PluginLogEntry, expanded: Boolean, onPinTrace: () -> Unit, onCopy: () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            LevelPill(entry.level)
            SourcePill(entry.source)
            Text(
                text = entry.formatTime(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
        }
        Text(
            text = entry.event,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (entry.traceId != null || entry.pluginId != null) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            entry.traceId?.let { trace ->
                AppAssistChip(
                    onClick = onPinTrace,
                    label = { Text(trace.takeLast(8), fontFamily = FontFamily.Monospace) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                )
            }
            entry.pluginId?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (entry.fields.isNotEmpty()) {
            Text(
                text = entry.fieldsSummary(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (expanded) {
            entry.errorStack?.let { stack ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = stack,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                AppCircleIconButton(onClick = onCopy) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.plugin_log_action_copy_json),
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelPill(level: PluginLogLevel) {
    val color = when (level) {
        PluginLogLevel.DEBUG -> MaterialTheme.colorScheme.outline
        PluginLogLevel.INFO -> MaterialTheme.colorScheme.primary
        PluginLogLevel.WARN -> MaterialTheme.colorScheme.tertiary
        PluginLogLevel.ERROR -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = level.short,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SourcePill(source: PluginLogSource) {
    Box(
        modifier = Modifier
            .background(
                MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = source.token,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )
    }
}

private fun PluginLogEntry.matches(query: String): Boolean =
    event.contains(query, ignoreCase = true) || pluginId?.contains(query, ignoreCase = true) == true ||
        traceId?.contains(query, ignoreCase = true) == true || sessionId?.contains(query, ignoreCase = true) == true ||
        fields.any { (key, value) -> key.contains(query, ignoreCase = true) || value.contains(query, ignoreCase = true) }

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

private fun PluginLogEntry.formatTime(): String = timeFormatter.format(Instant.ofEpochMilli(timestampMs))

private fun PluginLogEntry.fieldsSummary(): String =
    fields.entries.joinToString(" ") { (k, v) -> "$k=$v" }

private fun PluginLogEntry.toJsonLine(): String {
    val builder = StringBuilder()
    builder.append('{')
    builder.append("\"ts\":").append(timestampMs)
    builder.append(",\"lv\":\"").append(level.short).append('"')
    builder.append(",\"src\":\"").append(source.token).append('"')
    builder.append(",\"ev\":\"").append(event.escapeJson()).append('"')
    traceId?.let { builder.append(",\"tid\":\"").append(it.escapeJson()).append('"') }
    pluginId?.let { builder.append(",\"plg\":\"").append(it.escapeJson()).append('"') }
    sessionId?.let { builder.append(",\"sid\":\"").append(it.escapeJson()).append('"') }
    if (fields.isNotEmpty()) {
        builder.append(",\"f\":{")
        fields.entries.forEachIndexed { i, (k, v) ->
            if (i > 0) builder.append(',')
            builder.append('"').append(k.escapeJson()).append("\":\"").append(v.escapeJson()).append('"')
        }
        builder.append('}')
    }
    errorStack?.let { builder.append(",\"stack\":\"").append(it.escapeJson()).append('"') }
    builder.append('}')
    return builder.toString()
}

private fun String.escapeJson(): String =
    replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")
