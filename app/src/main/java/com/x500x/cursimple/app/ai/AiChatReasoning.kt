package com.x500x.cursimple.app.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

@Composable
internal fun AiChatReasoning(text: String, thinking: Boolean = false) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    val label = stringResource(if (thinking) R.string.ai_chat_reasoning_running else R.string.ai_chat_reasoning_summary)
    val showDetails = thinking || expanded
    val state = stringResource(if (showDetails) R.string.ai_chat_reasoning_expanded else R.string.ai_chat_reasoning_collapsed)
    val rotation by animateFloatAsState(
        if (showDetails) 180f else 0f,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "reasoningChevron",
    )
    val bulbAlpha = if (thinking && motionEnabled) {
        val pulse = rememberInfiniteTransition(label = "reasoningPulse")
        val alpha by pulse.animateFloat(
            initialValue = 0.58f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900, easing = AppMotion.EmphasizedDecelerate), RepeatMode.Reverse),
            label = "reasoningBulbAlpha",
        )
        alpha
    } else 1f
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(1.dp, if (thinking) colors.primary.copy(alpha = 0.42f) else colors.outlineVariant),
    ) {
        Column {
            Surface(
                onClick = {
                    haptics.click()
                    expanded = !showDetails
                },
                modifier = Modifier.fillMaxWidth().testTag("ai-chat-reasoning")
                    .semantics { stateDescription = state },
                enabled = !thinking,
                color = colors.surfaceContainer,
                contentColor = colors.onSurfaceVariant,
            ) {
                Row(
                    Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Lightbulb, null, Modifier.size(20.dp).alpha(bulbAlpha),
                        tint = if (thinking) colors.primary else colors.onSurfaceVariant)
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    if (!thinking) Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(rotation))
                }
            }
            AnimatedVisibility(
                visible = showDetails,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) {
                SelectionContainer(
                    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                        .testTag("ai-chat-reasoning-text"),
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        AiChatMarkdown(text, assistantReply = true, streaming = thinking)
                    }
                }
            }
        }
    }
}
