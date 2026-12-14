package com.x500x.cursimple.app.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

@Composable
internal fun AiChatComposer(
    message: String,
    onMessageChange: (String) -> Unit,
    focusRequester: FocusRequester,
    editable: Boolean,
    sendEnabled: Boolean,
    onSend: () -> Unit,
    onStop: (() -> Unit)?,
    model: @Composable () -> Unit,
    attachmentVisible: Boolean,
    attachment: @Composable () -> Unit,
    attachmentAction: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val body = MaterialTheme.typography.bodyLarge
    val hint = stringResource(R.string.ai_chat_input)
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    var focused by remember { mutableStateOf(false) }
    val outline by animateColorAsState(
        if (focused) colors.primary else colors.outlineVariant,
        animationSpec = if (motionEnabled) tween(180, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "composerOutline",
    )
    val outlineWidth by animateDpAsState(
        if (focused) 1.5.dp else 1.dp,
        animationSpec = if (motionEnabled) tween(180, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "composerOutlineWidth",
    )
    val elevation by animateDpAsState(
        if (focused) 5.dp else 2.dp,
        animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "composerElevation",
    )
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("ai-chat-composer"),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(outlineWidth, outline),
        shadowElevation = elevation,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            model()
            AnimatedVisibility(
                visible = attachmentVisible,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) { attachment() }
            BasicTextField(
                value = message,
                onValueChange = onMessageChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = hint }
                    .testTag("ai-schedule-prompt"),
                enabled = editable,
                textStyle = body.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                maxLines = 4,
                decorationBox = { field ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (message.isEmpty()) Text(hint, color = colors.onSurfaceVariant, style = body)
                        field()
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                attachmentAction()
                val running = onStop != null
                val buttonColor by animateColorAsState(
                    if (running) colors.error else colors.primary,
                    animationSpec = if (motionEnabled) tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate) else snap(),
                    label = "composerActionColor",
                )
                val actionSource = remember { MutableInteractionSource() }
                FilledIconButton(
                    onClick = {
                        if (running) haptics.heavy() else haptics.click()
                        (onStop ?: onSend)()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().size(36.dp).pressFeedback(actionSource, 0.92f)
                        .testTag(if (running) "ai-chat-stop" else "ai-schedule-send"),
                    enabled = running || sendEnabled,
                    shape = CircleShape,
                    interactionSource = actionSource,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = buttonColor,
                        contentColor = if (running) colors.onError else colors.onPrimary,
                        disabledContainerColor = colors.surfaceContainerHigh,
                        disabledContentColor = colors.onSurfaceVariant,
                    ),
                ) {
                    AnimatedContent(
                        targetState = running,
                        transitionSpec = {
                            if (!motionEnabled) ContentTransform(EnterTransition.None, ExitTransition.None)
                            else (fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.72f)) togetherWith
                                (fadeOut(tween(100)) + scaleOut(tween(140), targetScale = 0.72f))
                        },
                        label = "composerActionIcon",
                    ) { stopping ->
                        Icon(
                            if (stopping) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                            stringResource(if (stopping) R.string.ai_chat_stop else R.string.ai_chat_send),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
