package com.x500x.cursimple.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import com.x500x.cursimple.feature.plugin.ui.AppAtomicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.ClassNoticeAnimation
import com.x500x.cursimple.core.data.ClassNoticePreferences
import com.x500x.cursimple.core.data.ClassNoticeSkin
import com.x500x.cursimple.core.data.ScheduleBannerPreferences
import com.x500x.cursimple.feature.schedule.ReminderExpandableSection
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.AppMotion.sharedAxisX
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

/** Separate alarm rules from class-notice settings in the reminders page. */
@Composable
internal fun RemindersScreen(
    classNotice: ClassNoticePreferences,
    scheduleEventReminder: com.x500x.cursimple.core.data.EventReminderPreferences = com.x500x.cursimple.core.data.EventReminderPreferences(),
    scheduleBanner: ScheduleBannerPreferences = ScheduleBannerPreferences(),
    onScheduleBannerEnabledChange: (Boolean) -> Unit = {},
    onScheduleBannerUpcomingClassEnabledChange: (Boolean) -> Unit = {},
    onScheduleBannerUpcomingClassMinutesChange: (Int) -> Unit = {},
    onScheduleBannerFestivalsEnabledChange: (Boolean) -> Unit = {},
    onScheduleBannerSolarTermsEnabledChange: (Boolean) -> Unit = {},
    onScheduleBannerDailyTipsEnabledChange: (Boolean) -> Unit = {},
    onClassNoticeEnabledChange: (Boolean) -> Unit,
    onScheduleEventReminderEnabledChange: (Boolean) -> Unit = {},
    onScheduleEventReminderAdvanceMinutesChange: (Int) -> Unit = {},
    onClassNoticeAdvanceMinutesChange: (Int) -> Unit,
    onClassNoticeHeadsUpChange: (Boolean) -> Unit,
    onClassNoticeVibrationChange: (Boolean) -> Unit = {},
    onClassNoticeLockScreenChange: (Boolean) -> Unit,
    onClassNoticeFocusChange: (Boolean) -> Unit,
    onClassNoticeSkinChange: (ClassNoticeSkin) -> Unit,
    onClassNoticeAnimationChange: (ClassNoticeAnimation) -> Unit,
    onClassNoticeBlurChange: (Boolean) -> Unit,
    onClassNoticeBlurStrengthChange: (Int) -> Unit,
    onClassNoticeBannerDurationChange: (Int) -> Unit,
    onClassNoticeEveningBriefingChange: (Boolean) -> Unit = {},
    onClassNoticeTransitReminderChange: (Boolean) -> Unit = {},
    onClassNoticeExamAlertChange: (Boolean) -> Unit = {},
    alarmsContent: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    openAlarms: Boolean = false,
) {
    var selected by remember(openAlarms) { mutableStateOf(if (openAlarms) RemindersTab.Alarms else RemindersTab.Notice) }
    val context = LocalContext.current
    val motionEnabled = AppMotion.isMotionEnabled(context)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = rememberAppHaptics()
    val indicatorColor = MaterialTheme.colorScheme.primary
    val indicatorPosition by animateFloatAsState(
        targetValue = selected.ordinal.toFloat(),
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.78f, stiffness = 420f) else snap(),
        label = "reminders_tab_indicator",
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Surface(
            shape = RoundedCornerShape(25.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .drawBehind {
                        val cellWidth = this.size.width / RemindersTab.entries.size
                        val visualIndex = if (layoutDirection == LayoutDirection.Rtl) {
                            RemindersTab.entries.lastIndex - indicatorPosition
                        } else indicatorPosition
                        val inset = 2.dp.toPx()
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset(visualIndex * cellWidth + inset, 0f),
                            size = Size(cellWidth - inset * 2f, this.size.height),
                            cornerRadius = CornerRadius(21.dp.toPx()),
                        )
                    }
                    .selectableGroup(),
                horizontalArrangement = Arrangement.Start,
            ) {
                RemindersTab.entries.forEach { tab ->
                    RemindersTabChip(
                        tab = tab,
                        selected = tab == selected,
                        onClick = {
                            if (selected != tab) {
                                haptics.click()
                                selected = tab
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                sharedAxisX(targetState.ordinal > initialState.ordinal, motionEnabled, rtl)
            },
            modifier = Modifier.weight(1f).clipToBounds(),
            label = "reminders_tab_content",
        ) { currentTab ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when (currentTab) {
                RemindersTab.Alarms -> alarmsContent(Modifier.fillMaxSize())
                RemindersTab.Notice -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ClassNoticeSettingsSection(
                        preferences = classNotice,
                        onEnabledChange = onClassNoticeEnabledChange,
                        onAdvanceMinutesChange = onClassNoticeAdvanceMinutesChange,
                        onHeadsUpChange = onClassNoticeHeadsUpChange,
                        onVibrationChange = onClassNoticeVibrationChange,
                        onLockScreenChange = onClassNoticeLockScreenChange,
                        onFocusChange = onClassNoticeFocusChange,
                        onSkinChange = onClassNoticeSkinChange,
                        onAnimationChange = onClassNoticeAnimationChange,
                        onBlurChange = onClassNoticeBlurChange,
                        onBlurStrengthChange = onClassNoticeBlurStrengthChange,
                        onBannerDurationChange = onClassNoticeBannerDurationChange,
                        onEveningBriefingChange = onClassNoticeEveningBriefingChange,
                        onTransitReminderChange = onClassNoticeTransitReminderChange,
                        onExamAlertChange = onClassNoticeExamAlertChange,
                        compact = true,
                    )
                    EventReminderSettingsInline(
                        preferences = scheduleEventReminder,
                        onEnabledChange = onScheduleEventReminderEnabledChange,
                        onAdvanceMinutesChange = onScheduleEventReminderAdvanceMinutesChange,
                    )
                    ScheduleBannerSettingsCard(
                        preferences = scheduleBanner,
                        onEnabledChange = onScheduleBannerEnabledChange,
                        onUpcomingClassEnabledChange = onScheduleBannerUpcomingClassEnabledChange,
                        onUpcomingClassMinutesChange = onScheduleBannerUpcomingClassMinutesChange,
                        onFestivalsEnabledChange = onScheduleBannerFestivalsEnabledChange,
                        onSolarTermsEnabledChange = onScheduleBannerSolarTermsEnabledChange,
                        onDailyTipsEnabledChange = onScheduleBannerDailyTipsEnabledChange,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            }
        }
    }
}

@Composable
private fun ScheduleBannerSettingsCard(
    preferences: ScheduleBannerPreferences,
    onEnabledChange: (Boolean) -> Unit,
    onUpcomingClassEnabledChange: (Boolean) -> Unit,
    onUpcomingClassMinutesChange: (Int) -> Unit,
    onFestivalsEnabledChange: (Boolean) -> Unit,
    onSolarTermsEnabledChange: (Boolean) -> Unit,
    onDailyTipsEnabledChange: (Boolean) -> Unit,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    var bannerDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminders-banner-card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TipsAndUpdates, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.reminders_banner_title), fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.reminders_banner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Switch(
                    checked = preferences.enabled,
                    onCheckedChange = {
                        haptics.click()
                        onEnabledChange(it)
                    },
                    modifier = Modifier.testTag("reminders-banner-master-switch"),
                )
            }
            AnimatedVisibility(
                visible = preferences.enabled,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    BannerSettingToggleRow(
                        title = stringResource(R.string.reminders_banner_upcoming_title),
                        subtitle = stringResource(R.string.reminders_banner_upcoming_subtitle),
                        checked = preferences.upcomingClassEnabled,
                        onCheckedChange = onUpcomingClassEnabledChange,
                        switchTag = "reminders-banner-upcoming-switch",
                    )
                    AnimatedVisibility(
                        visible = preferences.upcomingClassEnabled,
                        enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                        exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stringResource(R.string.reminders_banner_upcoming_lead),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ScheduleBannerPreferences.SUPPORTED_UPCOMING_MINUTES.forEach { minutes ->
                                    val selected = preferences.upcomingClassMinutes == minutes
                                    val press = remember { MutableInteractionSource() }
                                    val containerColor by animateColorAsState(
                                        targetValue = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        animationSpec = if (motionEnabled) {
                                            androidx.compose.animation.core.tween(
                                                AppMotion.SWITCH_MILLIS,
                                                easing = AppMotion.EmphasizedDecelerate,
                                            )
                                        } else snap(),
                                        label = "banner_upcoming_minutes_color",
                                    )
                                    Surface(
                                        onClick = {
                                            if (!selected) {
                                                haptics.click()
                                                onUpcomingClassMinutesChange(minutes)
                                            }
                                        },
                                        interactionSource = press,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pressFeedback(press),
                                        color = containerColor,
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                stringResource(R.string.reminders_banner_upcoming_minutes, minutes),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ReminderExpandableSection(
                        title = stringResource(R.string.reminders_banner_more_title),
                        summary = stringResource(R.string.reminders_banner_more_summary),
                        expanded = bannerDetailsExpanded,
                        onExpandedChange = { bannerDetailsExpanded = it },
                        modifier = Modifier.testTag("reminders-banner-more"),
                    ) {
                        BannerSettingToggleRow(
                            title = stringResource(R.string.reminders_banner_festivals_title),
                            subtitle = stringResource(R.string.reminders_banner_festivals_subtitle),
                            checked = preferences.festivalsEnabled,
                            onCheckedChange = onFestivalsEnabledChange,
                            switchTag = "reminders-banner-festivals-switch",
                        )
                        BannerSettingToggleRow(
                            title = stringResource(R.string.reminders_banner_solar_terms_title),
                            subtitle = stringResource(R.string.reminders_banner_solar_terms_subtitle),
                            checked = preferences.solarTermsEnabled,
                            onCheckedChange = onSolarTermsEnabledChange,
                            switchTag = "reminders-banner-solar-terms-switch",
                        )
                        BannerSettingToggleRow(
                            title = stringResource(R.string.reminders_banner_daily_tips_title),
                            subtitle = stringResource(R.string.reminders_banner_daily_tips_subtitle),
                            checked = preferences.dailyTipsEnabled,
                            onCheckedChange = onDailyTipsEnabledChange,
                            switchTag = "reminders-banner-daily-tips-switch",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
) {
    val haptics = rememberAppHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = {
                haptics.click()
                onCheckedChange(it)
            },
            modifier = Modifier.testTag(switchTag),
        )
    }
}

@Composable
private fun EventReminderSettingsInline(
    preferences: com.x500x.cursimple.core.data.EventReminderPreferences,
    onEnabledChange: (Boolean) -> Unit,
    onAdvanceMinutesChange: (Int) -> Unit,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val haptics = rememberAppHaptics()
    var eventDetailsExpanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_dest_event_reminder), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.settings_event_reminder_enabled_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(
                    checked = preferences.enabled,
                    onCheckedChange = {
                        haptics.click()
                        onEnabledChange(it)
                    },
                )
            }
            AnimatedVisibility(
                visible = preferences.enabled,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (preferences.advanceMinutes == 0) {
                            stringResource(R.string.schedule_event_reminder_on_time)
                        } else {
                            stringResource(R.string.schedule_event_reminder_summary_minutes, preferences.advanceMinutes)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ReminderExpandableSection(
                        title = stringResource(R.string.settings_event_reminder_advance_title),
                        summary = stringResource(R.string.settings_event_reminder_choose_summary),
                        expanded = eventDetailsExpanded,
                        onExpandedChange = { eventDetailsExpanded = it },
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.x500x.cursimple.core.data.EventReminderPreferences.SUPPORTED_ADVANCE_MINUTES.forEach { minutes ->
                            val selected = preferences.advanceMinutes == minutes
                            val press = remember { MutableInteractionSource() }
                            val containerColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                animationSpec = if (motionEnabled) {
                                    androidx.compose.animation.core.tween(
                                        AppMotion.SWITCH_MILLIS,
                                        easing = AppMotion.EmphasizedDecelerate,
                                    )
                                } else snap(),
                                label = "event_reminder_advance_color",
                            )
                            Surface(
                                onClick = {
                                    if (!selected) {
                                        haptics.click()
                                        onAdvanceMinutesChange(minutes)
                                    }
                                },
                                interactionSource = press,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .pressFeedback(press),
                                color = containerColor,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        if (minutes == 0) {
                                            stringResource(R.string.schedule_event_reminder_on_time)
                                        } else {
                                            stringResource(R.string.schedule_event_reminder_summary_minutes, minutes)
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}

private enum class RemindersTab(val labelRes: Int, val icon: ImageVector) {
    Notice(R.string.reminders_tab_notice, Icons.Rounded.NotificationsActive),
    Alarms(R.string.reminders_tab_alarms, Icons.Rounded.Alarm),
}

/** The pill itself is the selectable target. */
@Composable
private fun RemindersTabChip(
    tab: RemindersTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = AppMotion.isMotionEnabled(LocalContext.current)
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (motionEnabled) {
            androidx.compose.animation.core.tween(AppMotion.SWITCH_MILLIS, easing = AppMotion.EmphasizedDecelerate)
        } else snap(),
        label = "reminders_tab_content_color",
    )
    val shape = RoundedCornerShape(21.dp)
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        shape = shape,
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            AppAtomicText(
                text = stringResource(tab.labelRes),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.5.sp,
                    letterSpacing = 0.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = contentColor,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
