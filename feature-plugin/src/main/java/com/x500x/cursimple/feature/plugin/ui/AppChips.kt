package com.x500x.cursimple.feature.plugin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ChipColors
import androidx.compose.material3.ChipElevation
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SelectableChipElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

private val ChipShape: Shape = RoundedCornerShape(50)

/** Shared pill filters use primary-container selection and a primary outline. */
@Composable
fun AppFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = ChipShape,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ),
    elevation: SelectableChipElevation? = FilterChipDefaults.filterChipElevation(),
    border: BorderStroke? = FilterChipDefaults.filterChipBorder(
        enabled = enabled,
        selected = selected,
        borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.72f),
        selectedBorderColor = MaterialTheme.colorScheme.primary,
        selectedBorderWidth = 1.5.dp,
        borderWidth = 1.5.dp,
    ),
    interactionSource: MutableInteractionSource? = null,
    height: Dp = 36.dp,
) {
    val resolvedInteractionSource = remember(interactionSource) {
        interactionSource ?: MutableInteractionSource()
    }
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val targetBorderColor = (border?.brush as? SolidColor)?.value
        ?: if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)
    val animatedBorderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = if (motionEnabled) tween(180, easing = AppMotion.EmphasizedDecelerate) else snap(),
        label = "filter_chip_border",
    )
    val animatedBorder = when {
        border == null -> null
        border.brush is SolidColor -> BorderStroke(border.width, animatedBorderColor)
        else -> border
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            CompositionLocalProvider(
                // Reference pills: 12.5sp, bold while selected.
                LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
            ) { label() }
        },
        modifier = modifier.height(height).pressFeedback(resolvedInteractionSource, 0.96f),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = animatedBorder,
        interactionSource = resolvedInteractionSource,
    )
}

/** Primary-colored action pills consistent with [AppOutlinedButton]. */
@Composable
fun AppAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    shape: Shape = ChipShape,
    colors: ChipColors = AssistChipDefaults.assistChipColors(
        labelColor = MaterialTheme.colorScheme.primary,
        leadingIconContentColor = MaterialTheme.colorScheme.primary,
        trailingIconContentColor = MaterialTheme.colorScheme.primary,
    ),
    elevation: ChipElevation? = AssistChipDefaults.assistChipElevation(),
    border: BorderStroke? = AssistChipDefaults.assistChipBorder(
        enabled = enabled,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    ),
    interactionSource: MutableInteractionSource? = null,
) {
    val resolvedInteractionSource = remember(interactionSource) {
        interactionSource ?: MutableInteractionSource()
    }
    AssistChip(
        onClick = onClick,
        label = label,
        modifier = modifier.pressFeedback(resolvedInteractionSource, 0.96f),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors,
        elevation = elevation,
        border = border,
        interactionSource = resolvedInteractionSource,
    )
}
