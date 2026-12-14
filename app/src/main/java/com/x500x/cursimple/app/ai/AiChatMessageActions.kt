package com.x500x.cursimple.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import kotlinx.coroutines.delay
import java.text.NumberFormat

internal enum class AiReplyStatus(val labelRes: Int) {
    Running(R.string.ai_chat_request_running),
    Completed(R.string.ai_chat_request_complete),
    Failed(R.string.ai_chat_request_failed),
    Stopped(R.string.ai_chat_request_stopped),
}

internal data class AiReplyReceipt(
    val status: AiReplyStatus,
    val elapsedMs: Long?,
    val usage: AiTokenUsage? = null,
    val local: Boolean = false,
)

@Composable
internal fun AiPendingReplyReceipt(startedAt: Long) {
    var elapsed by remember(startedAt) { mutableLongStateOf(0L) }
    LaunchedEffect(startedAt) {
        while (true) {
            elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0)
            delay(500)
        }
    }
    AiReplySummary(AiReplyReceipt(AiReplyStatus.Running, elapsed))
}

@Composable
internal fun AiReplySummary(receipt: AiReplyReceipt, modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val status = stringResource(receipt.status.labelRes)
    val time = receipt.elapsedMs?.let { formatAiElapsed(it) }
    val usage = receipt.usage
    val total = usage?.total
    val tokens = when {
        total != null -> stringResource(R.string.ai_chat_token_count, formatAiTokenNumber(total))
        usage?.input != null -> stringResource(R.string.ai_chat_input_tokens, formatAiTokenNumber(usage.input))
        usage?.output != null -> stringResource(R.string.ai_chat_output_tokens, formatAiTokenNumber(usage.output))
        receipt.status == AiReplyStatus.Completed && !receipt.local -> stringResource(R.string.ai_chat_tokens_unknown)
        else -> null
    }
    val summary = listOfNotNull(status.takeUnless { receipt.status == AiReplyStatus.Completed }, time, tokens)
        .joinToString("   ")
    val runningAlpha = if (receipt.status == AiReplyStatus.Running && motionEnabled) {
        val pulse = rememberInfiniteTransition(label = "replyReceiptPulse")
        val alpha by pulse.animateFloat(
            0.52f,
            1f,
            infiniteRepeatable(tween(800, easing = AppMotion.EmphasizedDecelerate), RepeatMode.Reverse),
            label = "replyReceiptAlpha",
        )
        alpha
    } else 1f
    Row(
        modifier.heightIn(min = 28.dp).testTag("ai-chat-request-summary"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (receipt.status) {
            AiReplyStatus.Running -> Icon(Icons.Rounded.HourglassTop, null, Modifier.size(16.dp).alpha(runningAlpha), tint = tint)
            AiReplyStatus.Completed -> Icon(Icons.Rounded.Check, status, Modifier.size(16.dp), tint = tint)
            AiReplyStatus.Failed -> Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(16.dp), tint = tint)
            AiReplyStatus.Stopped -> Icon(Icons.Rounded.Stop, null, Modifier.size(16.dp), tint = tint)
        }
        AppAtomicText(summary, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
internal fun AiMessageActions(
    text: String,
    editable: Boolean,
    tag: String,
    receipt: AiReplyReceipt? = null,
    onEdit: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val haptics = rememberAppHaptics()
    val menuLabel = stringResource(R.string.ai_chat_message_actions)
    val copyLabel = stringResource(R.string.ai_chat_copy)
    val copiedLabel = stringResource(R.string.ai_chat_copied)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by remember { mutableStateOf(false) }
    var showingDetails by remember { mutableStateOf(false) }
    var copied by remember(text) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
        if (receipt != null) AiReplySummary(receipt, Modifier.weight(1f))
        if (text.isNotBlank()) {
            val copySource = remember { MutableInteractionSource() }
            IconButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(copyLabel, text))
                    copied = true
                    haptics.confirm()
                },
                modifier = Modifier.size(48.dp).pressFeedback(copySource, 0.9f).testTag("$tag-copy"),
                interactionSource = copySource,
            ) {
                AnimatedContent(
                    targetState = copied,
                    transitionSpec = {
                        if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                        else (fadeIn(tween(160)) + scaleIn(tween(180), initialScale = 0.7f)) togetherWith
                            (fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.7f))
                    },
                    label = "messageCopied",
                ) { confirmed ->
                    Icon(
                        if (confirmed) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        if (confirmed) copiedLabel else copyLabel,
                        Modifier.size(18.dp),
                        tint = if (confirmed) MaterialTheme.colorScheme.primary else tint,
                    )
                }
            }
        }
        if (text.isNotBlank() || onEdit != null || onRegenerate != null || receipt != null) {
            Box {
                val menuSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { haptics.click(); expanded = true },
                    modifier = Modifier.size(48.dp).pressFeedback(menuSource, 0.9f).testTag(tag),
                    interactionSource = menuSource,
                ) {
                    Icon(Icons.Rounded.MoreHoriz, menuLabel, Modifier.size(20.dp), tint = tint)
                }
                DropdownMenu(expanded, { expanded = false }) {
                    if (onEdit != null) DropdownMenuItem(text = { Text(stringResource(R.string.ai_chat_edit)) }, enabled = editable,
                        onClick = { expanded = false; haptics.click(); onEdit() })
                    if (onRegenerate != null) DropdownMenuItem(text = { Text(stringResource(R.string.ai_chat_regenerate)) }, enabled = editable,
                        onClick = { expanded = false; haptics.click(); onRegenerate() })
                    if (text.isNotBlank()) DropdownMenuItem(text = { Text(stringResource(R.string.ai_chat_share)) }, onClick = {
                        expanded = false
                        haptics.click()
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }, null))
                    })
                    if (receipt != null) DropdownMenuItem(text = { Text(stringResource(R.string.ai_chat_request_details)) }, onClick = {
                        expanded = false
                        haptics.click()
                        showingDetails = true
                    })
                }
            }
        }
    }
    if (receipt != null && showingDetails) {
        val usage = receipt.usage
        AppAlertDialog(
            onDismissRequest = { showingDetails = false },
            title = { Text(stringResource(R.string.ai_chat_request_details)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(receipt.status.labelRes))
                    receipt.elapsedMs?.let { Text(stringResource(R.string.ai_chat_elapsed_detail, formatAiElapsed(it))) }
                    usage?.input?.let { Text(stringResource(R.string.ai_chat_input_tokens, formatAiTokenNumber(it))) }
                    usage?.output?.let { Text(stringResource(R.string.ai_chat_output_tokens, formatAiTokenNumber(it))) }
                    usage?.total?.let { Text(stringResource(R.string.ai_chat_total_tokens, formatAiTokenNumber(it))) }
                    if (usage == null) Text(stringResource(R.string.ai_chat_tokens_unknown))
                }
            },
            confirmButton = { AppDialogSecondaryButton(onClick = { showingDetails = false }) { Text(stringResource(R.string.settings_close)) } },
        )
    }
}

@Composable
private fun formatAiElapsed(milliseconds: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) {
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
        }
    }
    return if (milliseconds < 60_000) stringResource(R.string.ai_chat_elapsed_seconds, formatter.format(milliseconds / 1_000.0))
    else stringResource(R.string.ai_chat_elapsed_minutes_seconds, milliseconds / 60_000, milliseconds / 1_000 % 60)
}

@Composable
private fun formatAiTokenNumber(count: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    return formatter.format(count)
}
