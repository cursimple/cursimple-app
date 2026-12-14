package com.x500x.cursimple.app.term

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal fun shouldPromptForTermStart(
    ready: Boolean,
    imported: Boolean,
    missing: Boolean,
    requested: Boolean,
    firstRunSession: Boolean,
    alreadyPrompted: Boolean,
): Boolean = ready && (imported || missing && (requested || !firstRunSession && !alreadyPrompted))

@Composable
internal fun TermStartReminderDialog(
    termId: String,
    date: LocalDate?,
    waitForNavigation: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onKeep: () -> Unit,
) {
    var visible by remember(termId) { mutableStateOf(!waitForNavigation) }
    if (!visible) {
        LaunchedEffect(termId, waitForNavigation) {
            if (waitForNavigation) delay(AppMotion.POP_MILLIS.toLong())
            visible = true
        }
        return
    }
    val missing = date == null
    AppAlertDialog(
        onDismissRequest = onDismiss,
        tone = if (missing) AppDialogTone.Warning else AppDialogTone.Primary,
        icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = {
            Text(stringResource(if (missing) R.string.main_term_start_missing_title else R.string.main_term_start_review_title))
        },
        text = {
            if (date == null) {
                Text(stringResource(R.string.main_term_start_missing_body))
            } else {
                val format = DateTimeFormatter.ofPattern(stringResource(R.string.main_date_pattern), LocalConfiguration.current.locales[0])
                Text(stringResource(R.string.main_term_start_review_body, date.format(format)))
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = if (missing) onEdit else onKeep) {
                Text(stringResource(if (missing) R.string.main_go_to_settings else R.string.main_term_start_keep))
            }
        },
        dismissButton = {
            AppDialogSecondaryButton(onClick = if (missing) onDismiss else onEdit) {
                Text(stringResource(if (missing) R.string.main_later else R.string.main_term_start_edit))
            }
        },
    )
}
