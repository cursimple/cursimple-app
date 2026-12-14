package com.x500x.cursimple.app.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX

/** The incoming page slides over the previous page and reverses direction when going back. */
fun AnimatedContentTransitionScope<*>.routeTransition(forward: Boolean = true, motionEnabled: Boolean = true): ContentTransform =
    sharedAxisX(forward, motionEnabled)

@Composable
internal fun <T : Any> AnimatedRoutes(
    target: T,
    routeKey: (T) -> String,
    movesForward: (T, T) -> Boolean,
    content: @Composable (T) -> Unit,
) {
    val savedRoutes = rememberSaveableStateHolder()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    AnimatedContent(
        targetState = target,
        contentKey = routeKey,
        transitionSpec = { sharedAxisX(movesForward(initialState, targetState), motionEnabled, rtl) },
        label = "main_route_transition",
        modifier = Modifier.fillMaxSize().clipToBounds(),
    ) { route ->
        val active = routeKey(route) == routeKey(target)
        savedRoutes.SaveableStateProvider(routeKey(route)) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .then(if (active) Modifier else Modifier.inactiveRoute()),
                propagateMinConstraints = true,
            ) { content(route) }
        }
    }
}

private fun Modifier.inactiveRoute(): Modifier =
    semantics { hideFromAccessibility() }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }

/**
 * A full-screen page over the current route. It slides in over the still screen and slides back out
 * on close, so the screen underneath never shows through a half-faded page.
 */
@Composable
fun <T : Any> AnimatedPage(target: T?, content: @Composable (T) -> Unit) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AnimatedVisibility(
            visible = target != null,
            enter = if (motionEnabled) fadeIn(tween(AppMotion.PUSH_MILLIS, easing = AppMotion.EmphasizedDecelerate)) else EnterTransition.None,
            exit = if (motionEnabled) fadeOut(tween(AppMotion.POP_MILLIS, easing = AppMotion.StandardDecelerate)) else ExitTransition.None,
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.14f)))
        }
        AnimatedContent(
            targetState = target,
            transitionSpec = {
                when {
                    !motionEnabled -> ContentTransform(
                        EnterTransition.None,
                        ExitTransition.None,
                        targetContentZIndex = if (targetState != null) AppMotion.nextTransitionZIndex() else -1f,
                        sizeTransform = null,
                    )
                    initialState == null -> ContentTransform(
                        AppMotion.pushEnter(rtl),
                        ExitTransition.None,
                        targetContentZIndex = AppMotion.nextTransitionZIndex(),
                        sizeTransform = null,
                    )
                    targetState == null -> ContentTransform(
                        EnterTransition.None,
                        AppMotion.popExit(rtl),
                        targetContentZIndex = -1f,
                        sizeTransform = null,
                    )
                    else -> sharedAxisX(forward = true, motionEnabled = true, rtl = rtl)
                }
            },
            label = "page_transition",
            modifier = Modifier.fillMaxSize().clipToBounds(),
        ) { page ->
            val active = page != null && page == target
            if (page != null) Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (active) Modifier else Modifier.inactiveRoute()),
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 12.dp,
            ) {
                Box(Modifier.fillMaxSize(), propagateMinConstraints = true) { content(page) }
            }
        }
    }
}
