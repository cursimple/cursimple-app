package com.x500x.cursimple.feature.plugin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Shared pill-shaped outlined button with primary text and border; explicit caller colors still
 * override.
 */
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(
        contentColor = MaterialTheme.colorScheme.primary,
    ),
    border: BorderStroke? = BorderStroke(
        width = 1.dp,
        color = if (enabled) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        },
    ),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val resolvedInteractionSource = remember(interactionSource) {
        interactionSource ?: MutableInteractionSource()
    }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val solidBorderColor = (border?.brush as? SolidColor)?.value
    val animatedBorderColor by animateColorAsState(
        targetValue = solidBorderColor ?: androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = if (motionEnabled) tween(150, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "outlined_button_border",
    )
    val animatedBorder = when {
        border == null -> null
        solidBorderColor != null -> BorderStroke(border.width, animatedBorderColor)
        else -> border
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.pressFeedback(resolvedInteractionSource, 0.97f),
        enabled = enabled,
        shape = shape,
        colors = colors,
        border = animatedBorder,
        contentPadding = contentPadding,
        interactionSource = resolvedInteractionSource,
        content = content,
    )
}
