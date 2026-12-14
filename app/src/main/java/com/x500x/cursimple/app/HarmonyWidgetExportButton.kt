@file:Suppress("LocalContextGetResourceValueCall")

package com.x500x.cursimple.app

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.HarmonyWidgetExport
import com.x500x.cursimple.app.util.WidgetExportError
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun HarmonyWidgetExportButton(prepare: () -> HarmonyWidgetExport) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by retain { mutableStateOf<HarmonyWidgetExport?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun notifyUser(message: Int) {
        ContextCompat.getMainExecutor(context).execute {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    fun runExport(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                notifyUser((error as? WidgetExportError)?.messageRes ?: R.string.main_export_failed)
            } finally {
                busy = false
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val file = pending
        busy = false
        if (uri != null && file != null) {
            runExport {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(file.bytes) }
                }
                pending = null
                notifyUser(R.string.widget_harmony_saved)
            }
        } else if (uri != null) {
            notifyUser(R.string.main_export_failed)
        }
    }
    AppOutlinedButton(
        onClick = { runExport { pending = withContext(Dispatchers.Default) { prepare() } } },
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy,
    ) {
        Text(stringResource(if (busy) R.string.widget_course_detail_loading else R.string.widget_harmony_export))
    }
    val file = pending ?: return
    AppAlertDialog(
        onDismissRequest = { if (!busy) pending = null },
        title = { Text(stringResource(R.string.widget_harmony_export)) },
        text = {
            val count = pluralStringResource(R.plurals.widget_harmony_count, file.count, file.count)
            val skipped = if (file.skippedCourses > 0) {
                "\n" + pluralStringResource(R.plurals.widget_harmony_skipped, file.skippedCourses, file.skippedCourses)
            } else ""
            Text(
                "$count$skipped\n\n${stringResource(R.string.widget_harmony_preview)}",
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            AppDialogPrimaryButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    try {
                        save.launch("CurSimple.widget.json")
                    } catch (error: Exception) {
                        busy = false
                        notifyUser(R.string.main_export_failed)
                    }
                },
            ) { Text(stringResource(R.string.widget_harmony_save)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(enabled = !busy, onClick = { pending = null }) {
                Text(stringResource(R.string.main_cancel))
            }
        },
    )
}
