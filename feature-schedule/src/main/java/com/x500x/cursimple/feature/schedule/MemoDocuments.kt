package com.x500x.cursimple.feature.schedule

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.x500x.cursimple.core.data.memo.MemoDocumentStore
import com.x500x.cursimple.core.kernel.model.MemoDocumentRef
import com.x500x.cursimple.feature.plugin.extension.PdfFilePreview
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class MemoAttachmentFile(val file: File, val bytes: Long)

@Composable
internal fun MemoDocumentCard(ref: MemoDocumentRef, modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { MemoDocumentStore(context) }
    var fileToPreview by remember(ref) { mutableStateOf<MemoAttachmentFile?>(null) }
    var opening by remember(ref) { mutableStateOf(false) }
    var missing by remember(ref) { mutableStateOf(false) }
    val fileSize by produceState<Long?>(null, store, ref.id) {
        value = withContext(Dispatchers.IO) { store.file(ref.id)?.length() }
    }
    val mime = ref.mimeType.orEmpty()
    val format = ref.name.substringAfterLast('.').uppercase(Locale.ROOT)
    val type = when (format) {
        "XLS", "XLSX" -> R.string.memo_attachment_excel
        "PPT", "PPTX" -> R.string.memo_attachment_powerpoint
        else -> null
    }
    val formatLabel = if (type == null) format else
        stringResource(R.string.memo_attachment_summary, stringResource(type), format)
    val sizeLabel = fileSize?.let { Formatter.formatShortFileSize(context, it) }
    val summary = if (sizeLabel == null) formatLabel else stringResource(R.string.memo_attachment_summary, formatLabel, sizeLabel)
    val pdf = mime == "application/pdf"
    val word = mime == "application/msword" || mime.endsWith("wordprocessingml.document")
    val text = mime.startsWith("text/")
    val audio = mime.startsWith("audio/")
    val video = mime.startsWith("video/")
    val action = when {
        pdf -> R.string.memo_document_preview_pdf
        word -> R.string.memo_attachment_preview_word
        text -> R.string.memo_attachment_preview_text
        audio -> R.string.memo_attachment_play_audio
        video -> R.string.memo_attachment_play_video
        else -> null
    }

    fun openExternal(file: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file, ref.name)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }.isSuccess

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = {
                    if (opening || fileToPreview != null) return@Surface
                    opening = true
                    missing = false
                    scope.launch {
                        try {
                            fileToPreview = withContext(Dispatchers.IO) {
                                store.file(ref.id)?.let { MemoAttachmentFile(it, it.length()) }
                            }
                            missing = fileToPreview == null
                        } finally {
                            opening = false
                        }
                    }
                },
                enabled = !opening && fileToPreview == null,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("memo-document"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        when {
                            audio -> Icons.Rounded.MusicNote
                            video -> Icons.Rounded.PlayCircleOutline
                            type == R.string.memo_attachment_excel || format == "ODS" || format == "CSV" -> Icons.Rounded.TableChart
                            type == R.string.memo_attachment_powerpoint || format == "ODP" -> Icons.Rounded.Slideshow
                            else -> Icons.Rounded.Description
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(ref.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val description = if (action == null) summary else
                            stringResource(R.string.memo_attachment_summary, summary, stringResource(action))
                        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (onRemove != null) {
                AppCircleIconButton(onClick = onRemove, contentColor = MaterialTheme.colorScheme.error) {
                    Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.memo_document_remove))
                }
            }
        }
        if (missing) {
            Text(stringResource(R.string.memo_document_missing), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        }
    }
    fileToPreview?.let { (file, size) ->
        val dismiss = { fileToPreview = null }
        when {
            pdf -> PdfFilePreview(file, title = ref.name, onDismiss = dismiss)
            audio || video -> MemoMediaPreview(file, ref.name, video, dismiss) { openExternal(file) }
            word || text -> MemoDocumentPreview(file, ref.name, dismiss) { openExternal(file) }
            else -> MemoAttachmentDetails(ref.name, formatLabel, Formatter.formatShortFileSize(context, size), dismiss) {
                openExternal(file)
            }
        }
    }
}

@Composable
private fun MemoAttachmentDetails(
    name: String,
    format: String,
    size: String,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Boolean,
) {
    var failed by remember { mutableStateOf(false) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("memo-attachment-details"),
        title = { Text(stringResource(R.string.memo_attachment_details)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectionContainer {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                }
                Text(stringResource(R.string.memo_attachment_format, format), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.memo_attachment_size, size), style = MaterialTheme.typography.bodyMedium)
                if (failed) {
                    Text(stringResource(R.string.memo_document_open_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        stackActions = LocalConfiguration.current.screenWidthDp < 380 || LocalConfiguration.current.fontScale > 1.15f,
        confirmButton = {
            AppDialogPrimaryButton(onClick = { failed = !onOpenExternal() }) {
                Text(stringResource(R.string.memo_attachment_open_external))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.schedule_action_close)) }
        },
    )
}
