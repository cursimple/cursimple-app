package com.x500x.cursimple.feature.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.kernel.calendar.SolarSeason
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.launch

private data class BannerVisualStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val borderColor: Color,
    val iconBgColor: Color,
    val iconTint: Color,
    val titleColor: Color,
    val bodyColor: Color,
)

internal enum class ScheduleBannerSwipeDirection { Left, Right }

internal fun resolveScheduleBannerSwipeDismiss(
    offsetPx: Float,
    velocityPxPerSec: Float,
    widthPx: Float,
    minDismissDistancePx: Float,
    flingVelocityPxPerSec: Float,
    minFlingDistancePx: Float,
): ScheduleBannerSwipeDirection? {
    if (widthPx <= 0f) return null
    val dismissDistance = maxOf(widthPx * 0.28f, minDismissDistancePx)
    val absOffset = abs(offsetPx)
    val absVelocity = abs(velocityPxPerSec)
    val sameDirection = offsetPx == 0f || velocityPxPerSec == 0f || (offsetPx > 0f) == (velocityPxPerSec > 0f)

    if (absVelocity >= flingVelocityPxPerSec && sameDirection && absOffset >= minFlingDistancePx) {
        return if (velocityPxPerSec > 0f) ScheduleBannerSwipeDirection.Right else ScheduleBannerSwipeDirection.Left
    }

    val flickingBack = absVelocity >= flingVelocityPxPerSec && !sameDirection
    if (absOffset >= dismissDistance && !flickingBack) {
        return if (offsetPx > 0f) ScheduleBannerSwipeDirection.Right else ScheduleBannerSwipeDirection.Left
    }

    return null
}

@Composable
internal fun ScheduleHintBanner(
    tip: ScheduleBannerTip?,
    display: ScheduleDisplayPreferences,
    onOpenCourse: (CourseItem, LocalDate) -> Unit,
    onDismiss: (ScheduleBannerTip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    var lastTipId by remember { mutableStateOf<String?>(null) }
    var swipedExitTipId by remember { mutableStateOf<String?>(null) }
    val committedDismissIds = remember { linkedSetOf<String>() }
    if (tip != null) {
        if (lastTipId != tip.id) {
            lastTipId = tip.id
            if (swipedExitTipId != tip.id) swipedExitTipId = null
        }
        committedDismissIds.remove(tip.id)
    }
    val commitDismiss: (ScheduleBannerTip, Boolean) -> Unit = { target, fromSwipe ->
        if (committedDismissIds.add(target.id)) {
            swipedExitTipId = if (fromSwipe) target.id else null
            onDismiss(target)
        }
    }

    AnimatedVisibility(
        visible = tip != null,
        enter = if (motionEnabled) {
            slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { -it } +
                fadeIn(tween(200, easing = AppMotion.EmphasizedDecelerate)) +
                scaleIn(spring(dampingRatio = 0.78f, stiffness = 420f), initialScale = 0.94f)
        } else EnterTransition.None,
        exit = if (motionEnabled && swipedExitTipId != lastTipId) {
            slideOutVertically(tween(200, easing = AppMotion.EmphasizedAccelerate)) { -it / 2 } +
                fadeOut(tween(150, easing = AppMotion.EmphasizedAccelerate)) +
                scaleOut(tween(180, easing = AppMotion.EmphasizedAccelerate), targetScale = 0.94f)
        } else ExitTransition.None,
        modifier = modifier,
    ) {
        AnimatedContent(
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
            targetState = tip,
            transitionSpec = {
                if (!motionEnabled) {
                    ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
                } else {
                    ContentTransform(
                        targetContentEnter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = 440f)) { -it / 3 } +
                            fadeIn(tween(220, easing = AppMotion.EmphasizedDecelerate)),
                        initialContentExit = slideOutVertically(tween(160, easing = AppMotion.EmphasizedAccelerate)) { it / 4 } +
                            fadeOut(tween(140, easing = AppMotion.EmphasizedAccelerate)),
                        sizeTransform = SizeTransform(clip = false),
                    )
                }
            },
            contentKey = { it?.id.orEmpty() },
            label = "schedule_hint_banner_content",
        ) { currentTip ->
            if (currentTip != null) {
                ScheduleHintBannerCard(
                    tip = currentTip,
                    display = display,
                    motionEnabled = motionEnabled,
                    onOpenCourse = onOpenCourse,
                    onDismiss = { commitDismiss(currentTip, false) },
                    onSwipeDismiss = { commitDismiss(currentTip, true) },
                )
            }
        }
    }
}

@Composable
private fun ScheduleHintBannerCard(
    tip: ScheduleBannerTip,
    display: ScheduleDisplayPreferences,
    motionEnabled: Boolean,
    onOpenCourse: (CourseItem, LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onSwipeDismiss: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember(tip.id) { Animatable(0f) }
    var bannerWidthPx by remember(tip.id) { mutableFloatStateOf(0f) }
    var dragTarget by remember(tip.id) { mutableFloatStateOf(0f) }
    var crossedDismissThreshold by remember(tip.id) { mutableStateOf(false) }
    var swipeDismissed by remember(tip.id) { mutableStateOf(false) }
    var dragging by remember(tip.id) { mutableStateOf(false) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(tip.id, dragging, swipeDismissed) {
        if (!dragging && !swipeDismissed) {
            val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                originalTimeoutMillis = 6_000L, containsIcons = true, containsText = true, containsControls = true,
            ) ?: 6_000L
            kotlinx.coroutines.delay(timeout)
            onDismiss()
        }
    }
    DisposableEffect(tip.id) {
        onDispose {
            if (swipeDismissed) onSwipeDismiss()
        }
    }

    val minDismissDistancePx = remember(density) { with(density) { 84.dp.toPx() } }
    val flingVelocityPxPerSec = remember(density) { with(density) { 420.dp.toPx() } }
    val minFlingDistancePx = remember(density) { with(density) { 12.dp.toPx() } }
    val minExitLaunchVelocityPx = remember(density) { with(density) { 640.dp.toPx() } }

    val draggableState = rememberDraggableState { delta ->
        if (swipeDismissed) return@rememberDraggableState
        dragTarget += delta
        val target = dragTarget
        val threshold = maxOf(bannerWidthPx * 0.28f, minDismissDistancePx)
        val crossed = bannerWidthPx > 0f && abs(target) >= threshold
        if (crossed && !crossedDismissThreshold) {
            haptics.tick()
        }
        crossedDismissThreshold = crossed
        scope.launch { offsetX.snapTo(target) }
    }
    val colors = MaterialTheme.colorScheme
    // Composite tinted container over opaque surface so floating banner stays crisp over timetable cards.
    fun opaqueTint(tint: Color, alpha: Float): Color = tint.copy(alpha = alpha).compositeOver(colors.surface)
    val style = when (val c = tip.content) {
        is ScheduleBannerContent.UpcomingClass -> BannerVisualStyle(
            icon = Icons.Rounded.NotificationsActive,
            containerColor = opaqueTint(colors.primaryContainer, 0.88f),
            borderColor = colors.primary.copy(alpha = 0.34f),
            iconBgColor = colors.primary.copy(alpha = 0.16f),
            iconTint = colors.primary,
            titleColor = colors.onPrimaryContainer,
            bodyColor = colors.onPrimaryContainer.copy(alpha = 0.86f),
        )
        is ScheduleBannerContent.MakeupWorkday -> BannerVisualStyle(
            icon = Icons.Rounded.EventRepeat,
            containerColor = opaqueTint(colors.tertiaryContainer, 0.88f),
            borderColor = colors.tertiary.copy(alpha = 0.34f),
            iconBgColor = colors.tertiary.copy(alpha = 0.16f),
            iconTint = colors.tertiary,
            titleColor = colors.onTertiaryContainer,
            bodyColor = colors.onTertiaryContainer.copy(alpha = 0.86f),
        )
        is ScheduleBannerContent.Festival,
        is ScheduleBannerContent.ConfiguredHoliday,
        -> BannerVisualStyle(
            icon = Icons.Rounded.Celebration,
            containerColor = opaqueTint(colors.secondaryContainer, 0.90f),
            borderColor = colors.secondary.copy(alpha = 0.30f),
            iconBgColor = colors.secondary.copy(alpha = 0.16f),
            iconTint = colors.secondary,
            titleColor = colors.onSecondaryContainer,
            bodyColor = colors.onSecondaryContainer.copy(alpha = 0.86f),
        )
        is ScheduleBannerContent.SolarTermBanner -> {
            val icon = when (c.term.season) {
                SolarSeason.Spring -> Icons.Rounded.Eco
                SolarSeason.Summer -> Icons.Rounded.WbSunny
                SolarSeason.Autumn -> Icons.Rounded.Eco
                SolarSeason.Winter -> Icons.Rounded.AcUnit
            }
            BannerVisualStyle(
                icon = icon,
                containerColor = opaqueTint(colors.tertiaryContainer, 0.84f),
                borderColor = colors.tertiary.copy(alpha = 0.30f),
                iconBgColor = colors.tertiary.copy(alpha = 0.15f),
                iconTint = colors.tertiary,
                titleColor = colors.onTertiaryContainer,
                bodyColor = colors.onTertiaryContainer.copy(alpha = 0.86f),
            )
        }
        is ScheduleBannerContent.EarlyClassTomorrow,
        ScheduleBannerContent.LateNight,
        -> BannerVisualStyle(
            icon = Icons.Rounded.Bedtime,
            containerColor = opaqueTint(colors.surfaceVariant, 0.92f),
            borderColor = colors.outlineVariant.copy(alpha = 0.80f),
            iconBgColor = colors.primary.copy(alpha = 0.12f),
            iconTint = colors.primary,
            titleColor = colors.onSurface,
            bodyColor = colors.onSurfaceVariant,
        )
        is ScheduleBannerContent.ClassesDoneToday -> BannerVisualStyle(
            icon = Icons.Rounded.AutoAwesome,
            containerColor = opaqueTint(colors.surfaceVariant, 0.92f),
            borderColor = colors.outlineVariant.copy(alpha = 0.80f),
            iconBgColor = colors.primary.copy(alpha = 0.12f),
            iconTint = colors.primary,
            titleColor = colors.onSurface,
            bodyColor = colors.onSurfaceVariant,
        )
    }

    val (title, body) = when (val c = tip.content) {
        is ScheduleBannerContent.UpcomingClass -> {
            val heading = if (c.minutesUntil <= 1L) {
                stringResource(R.string.schedule_banner_upcoming_soon)
            } else {
                stringResource(R.string.schedule_banner_upcoming_minutes, c.minutesUntil.toInt())
            }
            val startClock = clockText(c.occurrence.start)
            val loc = c.occurrence.location.takeIf { display.locationVisible && it.isNotBlank() }
            val detail = if (loc != null) {
                stringResource(R.string.schedule_banner_upcoming_body_with_location, c.occurrence.title, startClock, loc)
            } else {
                stringResource(R.string.schedule_banner_upcoming_body_no_location, c.occurrence.title, startClock)
            }
            heading to detail
        }
        is ScheduleBannerContent.MakeupWorkday -> {
            stringResource(R.string.schedule_banner_makeup_title) to
                stringResource(R.string.schedule_banner_makeup_body, stringResource(c.weekdayRes))
        }
        is ScheduleBannerContent.Festival -> {
            stringResource(R.string.schedule_banner_festival_title, stringResource(c.festival.nameRes)) to
                stringResource(c.festival.tipRes)
        }
        is ScheduleBannerContent.ConfiguredHoliday -> {
            val heading = if (c.holidayNameRes != null) {
                stringResource(R.string.schedule_banner_holiday_named_title, stringResource(c.holidayNameRes))
            } else {
                stringResource(R.string.schedule_banner_holiday_title)
            }
            heading to stringResource(R.string.schedule_banner_holiday_body)
        }
        is ScheduleBannerContent.SolarTermBanner -> {
            stringResource(R.string.schedule_banner_solar_term_title, stringResource(c.term.nameRes)) to
                stringResource(c.term.tipRes)
        }
        is ScheduleBannerContent.EarlyClassTomorrow -> {
            stringResource(R.string.schedule_banner_early_tomorrow_title) to
                stringResource(
                    R.string.schedule_banner_early_tomorrow_body,
                    clockText(c.occurrence.start),
                    c.occurrence.title,
                )
        }
        is ScheduleBannerContent.ClassesDoneToday -> {
            stringResource(R.string.schedule_banner_done_today_title) to
                stringResource(R.string.schedule_banner_done_today_body, c.completedCount)
        }
        ScheduleBannerContent.LateNight -> {
            stringResource(R.string.schedule_banner_late_night_title) to
                stringResource(R.string.schedule_banner_late_night_body)
        }
    }

    val targetCourse = tip.clickableCourse
    val cardInteraction = remember { MutableInteractionSource() }
    val dismissLabel = stringResource(R.string.schedule_banner_dismiss)

    // Keep draggable on a stationary wrapper so graphicsLayer translation never feeds back into pointer deltas.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .onSizeChanged { size -> bannerWidthPx = size.width.toFloat() }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                enabled = !swipeDismissed,
                onDragStarted = {
                    dragging = true
                    dragTarget = offsetX.value
                    val threshold = maxOf(bannerWidthPx * 0.28f, minDismissDistancePx)
                    crossedDismissThreshold = bannerWidthPx > 0f && abs(dragTarget) >= threshold
                },
                onDragStopped = { velocity ->
                    dragging = false
                    if (swipeDismissed) return@draggable
                    val currentOffset = dragTarget
                    val dismissDirection = resolveScheduleBannerSwipeDismiss(
                        offsetPx = currentOffset,
                        velocityPxPerSec = velocity,
                        widthPx = bannerWidthPx,
                        minDismissDistancePx = minDismissDistancePx,
                        flingVelocityPxPerSec = flingVelocityPxPerSec,
                        minFlingDistancePx = minFlingDistancePx,
                    )
                    if (dismissDirection != null) {
                        swipeDismissed = true
                        if (!crossedDismissThreshold) haptics.click()
                        if (!motionEnabled) {
                            onSwipeDismiss()
                        } else {
                            val sign = if (dismissDirection == ScheduleBannerSwipeDirection.Right) 1f else -1f
                            val exitTarget = sign * (bannerWidthPx.takeIf { it > 0f } ?: 1000f) * 1.12f
                            val launchVelocity = if (sign > 0f) {
                                maxOf(velocity, minExitLaunchVelocityPx)
                            } else {
                                minOf(velocity, -minExitLaunchVelocityPx)
                            }
                            scope.launch {
                                offsetX.snapTo(currentOffset)
                                offsetX.animateTo(
                                    targetValue = exitTarget,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 520f,
                                        visibilityThreshold = 4f,
                                    ),
                                    initialVelocity = launchVelocity,
                                )
                                onSwipeDismiss()
                            }
                        }
                    } else {
                        crossedDismissThreshold = false
                        dragTarget = 0f
                        scope.launch {
                            offsetX.snapTo(currentOffset)
                            if (motionEnabled) {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.72f,
                                        stiffness = 460f,
                                    ),
                                    initialVelocity = velocity,
                                )
                            } else {
                                offsetX.snapTo(0f)
                            }
                        }
                    }
                },
            ),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = style.containerColor,
            border = BorderStroke(1.dp, style.borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val width = bannerWidthPx.takeIf { it > 0f } ?: 1000f
                    val offset = offsetX.value
                    translationX = offset
                    if (motionEnabled) {
                        val progress = (abs(offset) / width).coerceIn(0f, 1f)
                        rotationZ = (offset / width).coerceIn(-1f, 1f) * 2.5f
                        val scale = 1f - 0.045f * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - progress * 1.15f).coerceIn(0f, 1f)
                    } else {
                        rotationZ = 0f
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 1f
                    }
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .semantics {
                    dismiss(label = dismissLabel) {
                        if (swipeDismissed) false else {
                            haptics.click()
                            onDismiss()
                            true
                        }
                    }
                }
                .testTag("schedule-hint-banner"),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (targetCourse != null) {
                        Modifier
                            .pressFeedback(cardInteraction)
                            .clickable(
                                enabled = !swipeDismissed,
                                role = Role.Button,
                                interactionSource = cardInteraction,
                                indication = ripple(),
                            ) {
                                haptics.click()
                                onOpenCourse(targetCourse.first, targetCourse.second)
                            }
                    } else {
                        Modifier
                    },
                )
                .padding(start = 12.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(style.iconBgColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = null,
                    tint = style.iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = style.titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading),
                    color = style.bodyColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppCircleIconButton(
                onClick = {
                    haptics.click()
                    onDismiss()
                },
                modifier = Modifier.testTag("schedule-banner-dismiss"),
                enabled = !swipeDismissed,
                size = 28.dp,
                contentColor = style.bodyColor,
                containerColor = style.iconBgColor.copy(alpha = 0.09f),
                borderColor = Color.Transparent,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = dismissLabel,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        }
    }
}
