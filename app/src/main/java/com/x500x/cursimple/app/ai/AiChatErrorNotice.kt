package com.x500x.cursimple.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiChatErrorNotice(
    summary: String,
    upstream: AiUpstreamException?,
    retryEnabled: Boolean = true,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var showingDetails by remember(summary, upstream) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    Surface(
        modifier.fillMaxWidth().testTag("ai-chat-error"),
        shape = MaterialTheme.shapes.large,
        color = lerp(colors.surface, colors.errorContainer, 0.24f),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.48f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(22.dp), tint = colors.error)
                Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            upstream?.detail?.let {
                Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            if (upstream?.hasDetails == true || onRetry != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (upstream?.hasDetails == true) {
                        AppOutlinedButton(onClick = { haptics.click(); showingDetails = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ai-error-details")) {
                            Text(stringResource(R.string.ai_chat_error_details))
                        }
                    }
                    if (onRetry != null) {
                        AppOutlinedButton(onClick = { haptics.click(); onRetry() }, enabled = retryEnabled,
                            modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.ai_chat_retry))
                        }
                    }

                }
            }
        }
    }
    if (upstream != null && showingDetails) {
        val context = LocalContext.current
        val title = stringResource(R.string.ai_chat_error_details)
        val fields = listOfNotNull(
            summary.takeUnless(String::isBlank),
            upstream.detail,
            upstream.gatewayCode?.let { stringResource(R.string.ai_chat_error_code, it) },
            upstream.provider?.let { stringResource(R.string.ai_chat_error_provider, it) },
            upstream.requestId?.let { stringResource(R.string.ai_chat_error_request_id, it) },
            upstream.retryAfter?.let { stringResource(R.string.ai_chat_error_retry_after, it) },
        )
        AppAlertDialog(
            onDismissRequest = { showingDetails = false },
            title = { Text(title) },
            text = {
                SelectionContainer {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        fields.forEach { Text(it) }
                    }
                }
            },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(title, fields.joinToString("\n")))
                    haptics.confirm()
                }) { Text(stringResource(R.string.ai_chat_copy)) }
            },
            dismissButton = { AppDialogSecondaryButton(onClick = { showingDetails = false }) { Text(stringResource(R.string.settings_close)) } },
        )
    }
}
