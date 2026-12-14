package com.x500x.cursimple.feature.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.core.data.ScheduleDisplayPreferences
import com.x500x.cursimple.core.kernel.calendar.SolarSeason
import com.x500x.cursimple.core.kernel.model.CourseItem
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import java.time.LocalDate

private data class BannerVisualStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val borderColor: Color,
    val iconBgColor: Color,
    val iconTint: Color,
    val titleColor: Color,
    val bodyColor: Color,
)

@Composable
internal fun ScheduleHintBanner(
    tip: ScheduleBannerTip?,
    display: ScheduleDisplayPreferences,
    onOpenCourse: (CourseItem, LocalDate) -> Unit,
    onDismiss: (ScheduleBannerTip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    AnimatedVisibility(
        visible = tip != null,
        enter = if (motionEnabled) {
            slideInVertically(tween(240, easing = AppMotion.EmphasizedDecelerate)) { -it } +
                fadeIn(tween(180, easing = AppMotion.EmphasizedDecelerate))
        } else EnterTransition.None,
        exit = if (motionEnabled) {
            slideOutVertically(tween(180, easing = AppMotion.EmphasizedAccelerate)) { -it } +
                fadeOut(tween(140, easing = AppMotion.EmphasizedAccelerate))
        } else ExitTransition.None,
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = tip,
            transitionSpec = {
                if (!motionEnabled) {
                    ContentTransform(EnterTransition.None, ExitTransition.None)
                } else {
                    ContentTransform(
                        fadeIn(tween(220, easing = AppMotion.EmphasizedDecelerate)),
                        fadeOut(tween(150, easing = AppMotion.EmphasizedAccelerate)),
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
                    onOpenCourse = onOpenCourse,
                    onDismiss = { onDismiss(currentTip) },
                )
            }
        }
    }
}

@Composable
private fun ScheduleHintBannerCard(
    tip: ScheduleBannerTip,
    display: ScheduleDisplayPreferences,
    onOpenCourse: (CourseItem, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberAppHaptics()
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
                stringResource(R.string.schedule_banner_upcoming_body_with_location, c.occurrence.course.title, startClock, loc)
            } else {
                stringResource(R.string.schedule_banner_upcoming_body_no_location, c.occurrence.course.title, startClock)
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
                    c.occurrence.course.title,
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
    val dismissInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = style.containerColor,
        border = BorderStroke(1.dp, style.borderColor),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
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
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = style.titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = style.bodyColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Sleek 36dp visual circle with preserved 48dp minimum touch target.
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(CircleShape)
                    .pressFeedback(dismissInteraction)
                    .clickable(
                        role = Role.Button,
                        interactionSource = dismissInteraction,
                        indication = ripple(bounded = true),
                        onClickLabel = stringResource(R.string.schedule_banner_dismiss),
                    ) {
                        haptics.click()
                        onDismiss()
                    }
                    .testTag("schedule-banner-dismiss"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.schedule_banner_dismiss),
                    tint = style.bodyColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
