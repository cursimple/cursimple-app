package com.x500x.cursimple.feature.plugin.ui

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** Shared motion language for navigation, controls and transient surfaces. */
object AppMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val StandardDecelerate = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val PRESS_MILLIS = 120
    const val SWITCH_MILLIS = 240
    const val PUSH_MILLIS = 280
    const val POP_MILLIS = 240
    const val SHEET_MILLIS = 300
    const val DIALOG_MILLIS = 240
    const val PAGER_SETTLE_MILLIS = 320

    private var transitionZOrder = 0f

    /** Strictly increasing zIndex so interrupted transitions never draw a dying route above the latest target. */
    fun nextTransitionZIndex(): Float {
        transitionZOrder = if (transitionZOrder >= 1_000_000f) 1f else transitionZOrder + 1f
        return transitionZOrder
    }

    /** Compatibility overload for callers that use the original object API. */
    fun sharedAxisX(forward: Boolean, distanceFraction: Float = 1f): ContentTransform {
        val sign = if (forward) 1 else -1
        val enter = slideInHorizontally(tween(300, easing = EmphasizedDecelerate)) {
            (sign * it * distanceFraction).toInt()
        }
        val exit = slideOutHorizontally(tween(300, easing = EmphasizedDecelerate)) {
            (-sign * it * (distanceFraction * 0.28f)).toInt()
        }
        return ContentTransform(enter, exit, targetContentZIndex = nextTransitionZIndex(), sizeTransform = null)
    }

    /** Full horizontal parallax glide keeping both pages 100% opaque to avoid flash or ghosting. */
    fun androidx.compose.animation.AnimatedContentTransitionScope<*>.sharedAxisX(
        forward: Boolean,
        motionEnabled: Boolean = true,
        rtl: Boolean = false,
    ): ContentTransform {
        if (!motionEnabled) {
            return ContentTransform(
                EnterTransition.None,
                ExitTransition.None,
                targetContentZIndex = nextTransitionZIndex(),
                sizeTransform = null,
            )
        }
        val sign = if (forward != rtl) 1 else -1
        val enter = slideInHorizontally(tween(300, easing = EmphasizedDecelerate)) { sign * it }
        val exit = slideOutHorizontally(tween(300, easing = EmphasizedDecelerate)) { (-sign * it * 0.28f).toInt() }
        return ContentTransform(
            enter,
            exit,
            targetContentZIndex = nextTransitionZIndex(),
            sizeTransform = null,
        )
    }

    /** Side-by-side full-width horizontal slide for sibling tabs. */
    fun androidx.compose.animation.AnimatedContentTransitionScope<*>.tabSlide(
        forward: Boolean,
        motionEnabled: Boolean = true,
        rtl: Boolean = false,
    ): ContentTransform {
        if (!motionEnabled) {
            return ContentTransform(
                EnterTransition.None,
                ExitTransition.None,
                targetContentZIndex = nextTransitionZIndex(),
                sizeTransform = null,
            )
        }
        val sign = if (forward != rtl) 1 else -1
        val enter = slideInHorizontally(tween(280, easing = EmphasizedDecelerate)) { sign * it }
        val exit = slideOutHorizontally(tween(280, easing = EmphasizedDecelerate)) { -sign * it }
        return ContentTransform(
            enter,
            exit,
            targetContentZIndex = nextTransitionZIndex(),
            sizeTransform = null,
        )
    }

    /** Original LTR transition retained for binary/source compatibility. */
    val pushEnter: EnterTransition =
        slideInHorizontally(tween(PUSH_MILLIS, easing = EmphasizedDecelerate)) { it }

    fun pushEnter(rtl: Boolean): EnterTransition =
        slideInHorizontally(tween(PUSH_MILLIS, easing = EmphasizedDecelerate)) { if (rtl) -it else it }

    /** Original LTR transition retained for binary/source compatibility. */
    val popExit: ExitTransition =
        slideOutHorizontally(tween(POP_MILLIS, easing = StandardDecelerate)) { it }

    fun popExit(rtl: Boolean): ExitTransition =
        slideOutHorizontally(tween(POP_MILLIS, easing = StandardDecelerate)) { if (rtl) -it else it }

    val revealEnter: EnterTransition =
        expandVertically(tween(240, easing = EmphasizedDecelerate), expandFrom = Alignment.Top) +
            fadeIn(tween(200, delayMillis = 40, easing = LinearOutSlowInEasing))

    val revealExit: ExitTransition =
        fadeOut(tween(120, easing = FastOutLinearInEasing)) +
            shrinkVertically(tween(200, easing = EmphasizedAccelerate), shrinkTowards = Alignment.Top)

    val dialogEnterSpec: FiniteAnimationSpec<Float> =
        tween(DIALOG_MILLIS, easing = EmphasizedDecelerate)

    fun dialogEnterSpec(motionEnabled: Boolean): FiniteAnimationSpec<Float> =
        if (motionEnabled) dialogEnterSpec else snap()

    fun contentSizeSpec(motionEnabled: Boolean): FiniteAnimationSpec<IntSize> =
        if (motionEnabled) spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntSize.VisibilityThreshold,
        ) else snap()

    @Composable
    fun chevronRotation(expanded: Boolean, motionEnabled: Boolean = isMotionEnabled(LocalContext.current)): Float {
        val rotation by animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = if (motionEnabled) tween(SWITCH_MILLIS, easing = EmphasizedDecelerate) else snap(),
            label = "chevron_rotation",
        )
        return rotation
    }

    fun fabEnter(motionEnabled: Boolean = true): EnterTransition = if (motionEnabled) {
        fadeIn(tween(180, easing = LinearOutSlowInEasing)) +
            scaleIn(
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                initialScale = 0.88f,
            )
    } else EnterTransition.None

    fun fabExit(motionEnabled: Boolean = true): ExitTransition = if (motionEnabled) {
        fadeOut(tween(120, easing = FastOutLinearInEasing)) +
            scaleOut(tween(160, easing = EmphasizedAccelerate), targetScale = 0.88f)
    } else ExitTransition.None

    fun isMotionEnabled(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
}

/** Apply physical press feedback while preserving the control's layout and touch target. */
fun Modifier.pressFeedback(interactionSource: InteractionSource, pressedScale: Float = 0.97f): Modifier = composed {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (motionEnabled && pressed) pressedScale else 1f,
        animationSpec = when {
            !motionEnabled -> snap()
            pressed -> tween(AppMotion.PRESS_MILLIS, easing = FastOutSlowInEasing)
            else -> spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "press_feedback",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Animate stable-key list rows unless the system has disabled animator motion. */
fun LazyItemScope.appItemMotion(): Modifier = Modifier.composed {
    if (AppMotion.isMotionEnabled(LocalContext.current)) {
        this.animateItem(
            fadeInSpec = tween(220, easing = LinearOutSlowInEasing),
            placementSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = IntOffset.VisibilityThreshold,
            ),
            fadeOutSpec = tween(140, easing = FastOutLinearInEasing),
        )
    } else {
        this
    }
}
