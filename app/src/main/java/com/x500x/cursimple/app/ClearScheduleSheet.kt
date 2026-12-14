package com.x500x.cursimple.app

import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.CourseItem
import kotlinx.coroutines.launch
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogDangerButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.DeleteOutline

enum class ClearScope { ManualOnly, ImportedOnly, Everything }

private data class ClearOption(
    val scope: ClearScope,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accent: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClearScheduleSheet(
    manualCourses: List<CourseItem>,
    importedCourses: List<CourseItem>,
    onDismiss: () -> Unit,
    onConfirm: (ClearScope) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var pendingScope by remember { mutableStateOf<ClearScope?>(null) }

    val options = listOf(
        ClearOption(
            scope = ClearScope.ManualOnly,
            title = stringResource(R.string.clear_option_manual_title),
            description = pluralStringResource(R.plurals.clear_option_manual_desc, manualCourses.size, manualCourses.size),
            icon = Icons.Rounded.Edit,
        ),
        ClearOption(
            scope = ClearScope.ImportedOnly,
            title = stringResource(R.string.clear_option_imported_title),
            description = pluralStringResource(R.plurals.clear_option_imported_desc, importedCourses.size, importedCourses.size),
            icon = Icons.Rounded.CloudDownload,
        ),
        ClearOption(
            scope = ClearScope.Everything,
            title = stringResource(R.string.clear_option_all_title),
            description = stringResource(R.string.clear_option_all_desc),
            icon = Icons.Rounded.CleaningServices,
            accent = true,
        ),
    )

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.clear_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.clear_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(4.dp))
            options.forEach { opt ->
                ClearOptionRow(opt = opt, onClick = { pendingScope = opt.scope })
            }
        }
    }

    pendingScope?.let { selected ->
        ClearConfirmDialog(
            scope = selected,
            manualCourses = manualCourses,
            importedCourses = importedCourses,
            onDismiss = { pendingScope = null },
            onConfirm = {
                pendingScope = null
                scope.launch {
                    sheetState.hide()
                    onConfirm(selected)
                }
            },
        )
    }
}

@Composable
private fun ClearOptionRow(opt: ClearOption, onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val container = if (opt.accent) colors.errorContainer.copy(alpha = 0.65f)
    else colors.surfaceVariant.copy(alpha = 0.55f)
    val border = if (opt.accent) colors.error.copy(alpha = 0.30f)
    else colors.outlineVariant.copy(alpha = 0.50f)
    val onContainer = if (opt.accent) colors.onErrorContainer
    else colors.onSurfaceVariant
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = press,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .pressFeedback(press),
        color = container,
        border = BorderStroke(1.dp, border),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (opt.accent) colors.error.copy(alpha = 0.16f)
                        else colors.primary.copy(alpha = 0.12f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = opt.icon,
                    contentDescription = null,
                    tint = if (opt.accent) colors.error else colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = opt.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (opt.accent) colors.onErrorContainer else colors.onSurface,
                )
                Text(
                    text = opt.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = onContainer,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = onContainer.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ClearConfirmDialog(
    scope: ClearScope,
    manualCourses: List<CourseItem>,
    importedCourses: List<CourseItem>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val affected: List<CourseItem> = when (scope) {
        ClearScope.ManualOnly -> manualCourses
        ClearScope.ImportedOnly -> importedCourses
        ClearScope.Everything -> manualCourses + importedCourses
    }
    val title = when (scope) {
        ClearScope.ManualOnly -> stringResource(R.string.clear_confirm_manual_title)
        ClearScope.ImportedOnly -> stringResource(R.string.clear_confirm_imported_title)
        ClearScope.Everything -> stringResource(R.string.clear_confirm_all_title)
    }
    val description = when (scope) {
        ClearScope.ManualOnly -> pluralStringResource(R.plurals.clear_confirm_manual_desc, affected.size, affected.size)
        ClearScope.ImportedOnly -> pluralStringResource(R.plurals.clear_confirm_imported_desc, affected.size, affected.size)
        ClearScope.Everything -> pluralStringResource(R.plurals.clear_confirm_all_desc, affected.size, affected.size)
    }

    var expanded by remember { mutableStateOf(false) }
    val previewLimit = 5
    val needsFold = affected.size > previewLimit

    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = AppDialogTone.Danger,
        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(title) },
        text = {
            Column {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.size(8.dp))
                if (affected.isEmpty()) {
                    Text(
                        text = stringResource(R.string.clear_confirm_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val visible = if (expanded || !needsFold) affected
                    else affected.take(previewLimit)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            visible.forEachIndexed { idx, course ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = course.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (idx < visible.lastIndex) Spacer(Modifier.size(4.dp))
                            }
                        }
                    }
                    if (needsFold) {
                        Spacer(Modifier.size(6.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { expanded = !expanded },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (expanded) stringResource(R.string.clear_collapse_list)
                                    else pluralStringResource(R.plurals.clear_expand_more, affected.size - previewLimit, affected.size - previewLimit),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppDialogDangerButton(onClick = onConfirm) {
                Text(stringResource(R.string.clear_confirm_button))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.clear_cancel)) }
        },
    )
}
