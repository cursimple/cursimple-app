package com.x500x.cursimple.app.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AiImportHistoryDialog(
    records: List<AiImportReceipt>,
    availableTerms: List<String>,
    onPreview: (AiImportReceipt) -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_chat_import_history)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp).testTag("ai-chat-import-receipts"),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val reversed = records.asReversed()
                reversed.forEachIndexed { index, receipt ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(receipt.termName, style = MaterialTheme.typography.titleMedium)
                            Text(dateFormat.format(Date(receipt.savedAt)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Text(pluralStringResource(R.plurals.ai_chat_added, receipt.courses.size, receipt.courses.size))
                        }
                    }
                    items(receipt.courses) { course -> AiCourseSummary(course) }
                    if (receipt.termId in availableTerms) item {
                        AppOutlinedButton(onClick = { onPreview(receipt) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.ai_chat_preview_view_added))
                        }
                    }
                    if (index < reversed.lastIndex) item { HorizontalDivider() }
                }

            }
        },
        confirmButton = { AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}

@Composable
internal fun AiHistoricalDraftDialog(courses: List<CourseItem>, onDismiss: () -> Unit) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_chat_history_draft)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(stringResource(R.string.ai_chat_history_draft_note)) }
                items(courses) { course -> AiCourseSummary(course) }
            }
        },
        confirmButton = { AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.settings_close)) } },
    )
}
