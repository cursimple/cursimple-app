package com.x500x.cursimple.feature.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.kernel.model.weekdayNameRes
import com.x500x.cursimple.feature.plugin.ui.AppAssistChip
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppFilterChip
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.AppSearchField
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.launch

internal fun CourseDetailSourceKind.libraryLabelRes() = when (this) {
    CourseDetailSourceKind.ManualEdited -> R.string.schedule_library_source_manual_edited
    CourseDetailSourceKind.AiRecognized -> R.string.schedule_library_source_ai
    CourseDetailSourceKind.Manual -> R.string.schedule_library_source_manual
    CourseDetailSourceKind.PluginImport -> R.string.schedule_library_source_plugin
    CourseDetailSourceKind.GenericImport -> R.string.schedule_library_source_generic
    CourseDetailSourceKind.ExternalImport -> R.string.schedule_library_source_external
}

private fun CourseSortMode.labelRes() = when (this) {
    CourseSortMode.ByWeekday -> R.string.schedule_library_sort_weekday
    CourseSortMode.ByTitle -> R.string.schedule_library_sort_title
    CourseSortMode.BySource -> R.string.schedule_library_sort_source
}

@Composable
internal fun CourseLibrarySortMenu(mode: CourseSortMode, onChange: (CourseSortMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = stringResource(mode.labelRes())
    val haptics = rememberAppHaptics()
    Box {
        AppCircleIconButton(
            onClick = { haptics.click(); expanded = true },
            modifier = Modifier.testTag("course-library-sort").semantics { stateDescription = current },
        ) {
            Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.schedule_library_sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CourseSortMode.entries.forEach { option ->
                DropdownMenuItem(
                    modifier = Modifier.testTag("course-sort-$option").semantics { selected = option == mode },
                    text = { Text(stringResource(option.labelRes())) },
                    trailingIcon = {
                        if (option == mode) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = {
                        haptics.click()
                        expanded = false
                        onChange(option)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseLibraryFilterBar(
    entries: List<CourseLibraryEntry>,
    candidates: List<CourseLibraryEntry>,
    columnDayOfWeeks: List<Int>,
    filters: CourseLibraryFilters,
    onChange: (CourseLibraryFilters) -> Unit,
    notedEntryCount: Int,
    onlyNoted: Boolean,
    onToggleOnlyNoted: () -> Unit,
    onReset: () -> Unit,
) {
    val resources = LocalResources.current
    val haptics = rememberAppHaptics()
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CourseFilterPicker(
            mode = CourseSortMode.ByWeekday,
            caption = stringResource(R.string.schedule_library_weekday),
            heading = stringResource(R.string.schedule_library_filter_weekday),
            selection = filters.weekdays,
            candidates = candidates,
            options = { libraryWeekdayOrder(columnDayOfWeeks) },
            keys = { listOf(it.course.time.dayOfWeek) },
            label = { resources.getString(weekdayNameRes(it)) },
            withSelection = { filters.copy(weekdays = it) },
            onChange = onChange,
        )
        CourseFilterPicker(
            mode = CourseSortMode.ByTitle,
            caption = stringResource(R.string.schedule_library_title),
            heading = stringResource(R.string.schedule_library_filter_title),
            selection = filters.titles,
            candidates = candidates,
            options = { entries.flatMapTo(sortedSetOf()) { it.titles } },
            keys = { it.titles },
            label = { it },
            withSelection = { filters.copy(titles = it) },
            onChange = onChange,
        )
        CourseFilterPicker(
            mode = CourseSortMode.BySource,
            caption = stringResource(R.string.schedule_library_source),
            heading = stringResource(R.string.schedule_library_filter_source),
            selection = filters.sources,
            candidates = candidates,
            options = { entries.mapTo(sortedSetOf()) { it.sourceKind } },
            keys = { listOf(it.sourceKind) },
            label = { resources.getString(it.libraryLabelRes()) },
            withSelection = { filters.copy(sources = it) },
            onChange = onChange,
        )
        if (notedEntryCount > 0) {
            AppFilterChip(
                selected = onlyNoted,
                onClick = { haptics.click(); onToggleOnlyNoted() },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.StickyNote2, null, Modifier.size(16.dp)) },
                label = { Text(stringResource(R.string.schedule_library_filter_noted, notedEntryCount)) },
                modifier = Modifier.testTag("course-library-noted-filter"),
            )
        }
        if (filters.active || onlyNoted) {
            AppAssistChip(
                onClick = { haptics.click(); onReset() },
                label = { Text(stringResource(R.string.schedule_library_filter_reset)) },
                leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) },
                modifier = Modifier.testTag("course-filter-reset"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T : Any> CourseFilterPicker(
    mode: CourseSortMode,
    caption: String,
    heading: String,
    selection: Set<T>,
    candidates: List<CourseLibraryEntry>,
    options: () -> Collection<T>,
    keys: (CourseLibraryEntry) -> Collection<T>,
    label: (T) -> String,
    withSelection: (Set<T>) -> CourseLibraryFilters,
    onChange: (CourseLibraryFilters) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberAppHaptics()
    val focus = LocalFocusManager.current
    val summary = selection.firstOrNull()?.let(label) ?: caption
    AppFilterChip(
        selected = selection.isNotEmpty(),
        onClick = {
            focus.clearFocus()
            haptics.click()
            open = true
        },
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(summary, Modifier.widthIn(max = 132.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selection.size > 1) Text(" +${selection.size - 1}")
            }
        },
        trailingIcon = { Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp)) },
        modifier = Modifier.testTag("course-filter-$mode").semantics { contentDescription = heading },
    )
    if (!open) return

    val otherFilters = withSelection(emptySet())
    val available = remember(candidates, otherFilters) { candidates.filter(otherFilters::matches) }
    val counts = remember(available) { available.flatMap(keys).groupingBy { it }.eachCount() }
    val choices = remember(options, selection) { (options() + selection).distinct() }
    var draft by rememberSaveable { mutableStateOf(ArrayList(selection)) }
    var query by rememberSaveable { mutableStateOf("") }
    val selectedKeys = remember(draft) { draft.toSet() }
    val resultCount = remember(available, selectedKeys) {
        if (selectedKeys.isEmpty()) available.size else available.count(withSelection(selectedKeys)::matches)
    }
    val visible = remember(choices, query) {
        if (query.isBlank()) choices else choices.filter { label(it).contains(query.trim(), ignoreCase = true) }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close() {
        scope.launch {
            sheet.hide()
            open = false
        }
    }
    AppModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(heading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (mode == CourseSortMode.ByTitle) {
                val sheetFocus = LocalFocusManager.current
                AppSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    hint = stringResource(R.string.schedule_library_filter_search),
                    clearLabel = stringResource(R.string.memo_search_clear),
                    fieldModifier = Modifier.testTag("course-filter-search"),
                    onSearch = { sheetFocus.clearFocus() },
                    cornerRadius = 18.dp,
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (query.isBlank()) {
                    item {
                        FilterChoice(
                            stringResource(R.string.schedule_library_filter_all),
                            available.size,
                            draft.isEmpty(),
                        ) { draft = arrayListOf() }
                    }
                }
                if (visible.isEmpty()) {
                    item { Text(stringResource(R.string.schedule_library_no_match), Modifier.padding(16.dp)) }
                }
                items(visible, key = { it }) { option ->
                    val checked = option in selectedKeys
                    FilterChoice(label(option), counts[option] ?: 0, checked) {
                        draft = ArrayList(draft).apply { if (checked) remove(option) else add(option) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppOutlinedButton(onClick = ::close, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.schedule_action_cancel))
                }
                Button(
                    onClick = {
                        haptics.click()
                        onChange(withSelection(selectedKeys))
                        close()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("course-filter-apply"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(stringResource(R.string.schedule_library_filter_apply, resultCount))
                }
            }
        }
    }
}

@Composable
private fun FilterChoice(text: String, count: Int, checked: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (checked) scheme.primaryContainer else scheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .testTag("course-filter-choice")
                .toggleable(value = checked, role = Role.Checkbox) { haptics.click(); onClick() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(count.toString(), style = MaterialTheme.typography.labelLarge, color = if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant)
        }
    }
}
