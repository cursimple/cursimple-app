package com.x500x.cursimple.feature.plugin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A smaller [size] only shrinks the drawn circle; the touch target stays 48dp. */
@Composable
fun AppCircleIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val colorSpec = if (motionEnabled) tween<Color>(150, easing = AppMotion.EmphasizedDecelerate) else snap()
    val animatedContent by animateColorAsState(contentColor, colorSpec, label = "circle_button_content")
    val animatedContainer by animateColorAsState(containerColor, colorSpec, label = "circle_button_container")
    val animatedBorder by animateColorAsState(borderColor, colorSpec, label = "circle_button_border")

    OutlinedIconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .pressFeedback(interactionSource, 0.92f)
            .clip(CircleShape),
        shape = CircleShape,
        border = BorderStroke(1.dp, animatedBorder),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = animatedContainer,
            contentColor = animatedContent,
        ),
        content = content,
    )
}
