package com.x500x.cursimple.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import com.x500x.cursimple.app.navigation.AnimatedPage
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.BuildConfig
import com.x500x.cursimple.R
import com.x500x.cursimple.app.guide.TipIllustration
import com.x500x.cursimple.app.update.AppUpdateInfo
import com.x500x.cursimple.app.update.UpdateNoticeState
import com.x500x.cursimple.app.update.shouldShowUpdateBadge

private const val GITHUB_URL = "https://github.com/cursimple/cursimple-app"
internal const val CURSIMPLE_WEBSITE_URL = "https://cursimple.github.io/"
private const val ISSUES_URL = "$GITHUB_URL/issues"
private const val RELEASES_URL = "$GITHUB_URL/releases"
private const val PLUGIN_REGISTRY_URL = "https://github.com/cursimple/cursimple-plugins"
private const val DEV_MODE_TAP_TARGET = com.x500x.cursimple.core.kernel.HiddenToolsActivation.TAP_TARGET
private const val DEV_MODE_TAP_RESET_MS = com.x500x.cursimple.core.kernel.HiddenToolsActivation.TAP_RESET_MS

/** Subpage title and back action handed to the host app bar so only one back button shows. */
data class AboutTopBar(
    val title: String,
    val onBack: () -> Unit,
)

@Composable
fun AboutScreen(
    advancedToolsEnabled: Boolean,
    onSetAdvancedTools: (Boolean) -> Unit,
    autoUpdateEnabled: Boolean,
    updatePopupEnabled: Boolean,
    betaUpdatesEnabled: Boolean,
    announcementAutoPlayEnabled: Boolean,
    updateNotice: UpdateNoticeState,
    discoveredUpdate: AppUpdateInfo?,
    onAutoUpdateEnabledChange: (Boolean) -> Unit,
    onUpdatePopupEnabledChange: (Boolean) -> Unit,
    onBetaUpdatesEnabledChange: (Boolean) -> Unit,
    onAnnouncementAutoPlayEnabledChange: (Boolean) -> Unit,
    onIgnoreUpdateVersion: (Int?) -> Unit,
    onDeferUpdateVersion: (Int) -> Unit,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier,
    onTopBarChange: ((AboutTopBar?) -> Unit)? = null,
    onOpenDiagnostics: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val versionName = remember(context) { resolveVersionName(context) }
    var referencePage by rememberSaveable { mutableStateOf<AboutReference?>(null) }
    var openedUpdateCode by rememberSaveable { mutableStateOf<Int?>(null) }
    val updateBadgeVisible = shouldShowUpdateBadge(updateNotice, BuildConfig.VERSION_CODE)
    val availableUpdate = discoveredUpdate?.takeIf {
        updateBadgeVisible && it.versionCode == updateNotice.versionCode
    }
    BackHandler(enabled = referencePage != null) { referencePage = null }
    val hostManagedTopBar = onTopBarChange != null
    val referenceTitle = referencePage?.let { stringResource(it.title) }
    LaunchedEffect(hostManagedTopBar, referencePage, referenceTitle) {
        if (!hostManagedTopBar) return@LaunchedEffect
        onTopBarChange.invoke(referenceTitle?.let { AboutTopBar(it) { referencePage = null } })
    }
    DisposableEffect(hostManagedTopBar) {
        onDispose { if (hostManagedTopBar) onTopBarChange.invoke(null) }
    }

    var tapCount by rememberSaveable { mutableIntStateOf(0) }
    var lastTapMs by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(advancedToolsEnabled) {
        tapCount = 0
    }

    fun countVersionTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTapMs > DEV_MODE_TAP_RESET_MS) tapCount = 0
        lastTapMs = now
        tapCount += 1
        if (tapCount >= DEV_MODE_TAP_TARGET) {
            tapCount = 0
            onSetAdvancedTools(true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
                Column {
                    HeroCard(
                        versionName = versionName,
                        onVersionTap = if (advancedToolsEnabled) null else ::countVersionTap,
                    )
                    WebsiteRow { openUrl(context, CURSIMPLE_WEBSITE_URL) }
                }
            }

            val motionEnabled = AppMotion.isMotionEnabled(context)
            AnimatedVisibility(
                visible = advancedToolsEnabled && onOpenDiagnostics != null,
                enter = if (motionEnabled) AppMotion.revealEnter else EnterTransition.None,
                exit = if (motionEnabled) AppMotion.revealExit else ExitTransition.None,
            ) {
                SettingsActionRow(
                    icon = Icons.Rounded.VerifiedUser,
                    title = stringResource(R.string.settings_advanced_title),
                    subtitle = stringResource(R.string.about_diagnostics_enabled),
                    onClick = { onOpenDiagnostics?.invoke() },
                )
            }

            AboutMenu(stringResource(R.string.update_section_title), action = {
                val haptics = rememberAppHaptics()
                Button(
                    onClick = {
                        haptics.click()
                        if (availableUpdate != null) openedUpdateCode = availableUpdate.versionCode
                        else onCheckForUpdates()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (updateBadgeVisible) {
                        UpdateBadgeDot()
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_status_available_tap, updateNotice.versionName))
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_check_title))
                    }
                }
            }) {
                LinkRow(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.update_history_title),
                    subtitle = stringResource(R.string.update_history_subtitle),
                    onClick = { referencePage = AboutReference.History },
                )
                LinkRow(
                    icon = Icons.Rounded.Settings,
                    title = stringResource(R.string.about_update_preferences_title),
                    subtitle = stringResource(R.string.about_update_preferences_body),
                    onClick = { referencePage = AboutReference.UpdatePreferences },
                )
            }

            AboutMenu(stringResource(R.string.about_links_title)) {
                LinkRow(
                    icon = Icons.Rounded.Layers,
                    title = stringResource(R.string.about_tips_title),
                    subtitle = stringResource(R.string.about_tips_subtitle),
                    onClick = { referencePage = AboutReference.Tips },
                )
                LinkRow(
                    icon = Icons.Rounded.BugReport,
                    title = stringResource(R.string.about_link_issues),
                    subtitle = stringResource(R.string.about_link_issues_desc),
                    external = true,
                    onClick = { openUrl(context, ISSUES_URL) },
                )
                LinkRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.about_details_title),
                    subtitle = stringResource(R.string.about_details_body),
                    onClick = { referencePage = AboutReference.Details },
                )
            }

            Text(
                text = stringResource(R.string.about_license_line),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
        }
        AnimatedPage(referencePage) { page ->
            AboutReferencePage(page.title, onBack = { referencePage = null }, showTopBar = !hostManagedTopBar) {
                when (page) {
                    AboutReference.Tips -> UsageTips()
                    AboutReference.History -> UpdateHistorySection(betaUpdatesEnabled = betaUpdatesEnabled)
                    AboutReference.UpdatePreferences -> SettingsCard {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Autorenew,
                            title = stringResource(R.string.update_auto_check_title),
                            subtitle = stringResource(if (autoUpdateEnabled) R.string.update_auto_check_on else R.string.update_auto_check_off),
                            checked = autoUpdateEnabled,
                            onCheckedChange = onAutoUpdateEnabledChange,
                        )
                        SettingsSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = stringResource(R.string.update_popup_title),
                            subtitle = stringResource(
                                when {
                                    !autoUpdateEnabled -> R.string.update_popup_needs_auto_check
                                    updatePopupEnabled -> R.string.update_popup_on
                                    else -> R.string.update_popup_off
                                },
                            ),
                            checked = updatePopupEnabled,
                            onCheckedChange = onUpdatePopupEnabledChange,
                        )
                        BetaUpdatesRow(enabled = betaUpdatesEnabled, onEnabledChange = onBetaUpdatesEnabledChange)
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Slideshow,
                            title = stringResource(R.string.settings_announcement_autoplay_title),
                            subtitle = stringResource(R.string.settings_announcement_autoplay_subtitle),
                            checked = announcementAutoPlayEnabled,
                            onCheckedChange = onAnnouncementAutoPlayEnabledChange,
                        )
                    }
                    AboutReference.Details -> {
                        LinkCard(
                            onOpenRepo = { openUrl(context, GITHUB_URL) },
                            onOpenReleases = { openUrl(context, RELEASES_URL) },
                            onOpenPlugins = { openUrl(context, PLUGIN_REGISTRY_URL) },
                        )
                        RuntimeCard(versionName = versionName)
                        FeatureCard()
                        TechStackCard()
                    }
                }
            }
        }
    }
    availableUpdate?.takeIf { it.versionCode == openedUpdateCode }?.let { info ->
        UpdateOfferDialog(
            info = info,
            onIgnore = {
                openedUpdateCode = null
                onIgnoreUpdateVersion(info.versionCode)
            },
            onDismiss = {
                openedUpdateCode = null
                if (updatePopupEnabled) onDeferUpdateVersion(info.versionCode)
            },
        )
    }
}

private enum class AboutReference(@param:androidx.annotation.StringRes val title: Int) {
    Tips(R.string.about_tips_title),
    History(R.string.update_history_title),
    UpdatePreferences(R.string.about_update_preferences_title),
    Details(R.string.about_details_title),
}

@Composable
private fun AboutReferencePage(
    @androidx.annotation.StringRes title: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showTopBar: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (showTopBar) {
            Row(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppCircleIconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun UsageTips() {
    val tips = listOf(
        R.string.about_tip_week to R.string.about_tip_week_body,
        R.string.about_tip_export to R.string.about_tip_export_body,
        R.string.about_tip_components to R.string.about_tip_components_body,
        R.string.about_tip_ai to R.string.about_tip_ai_body,
        R.string.about_tip_courses to R.string.about_tip_courses_body,
        R.string.about_tip_widget to R.string.about_tip_widget_body,
        R.string.about_tip_backup to R.string.about_tip_backup_body,
    )
    tips.forEach { (title, body) ->
        AboutCard {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            TipIllustration(title)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutMenu(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, Modifier.padding(end = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun CardTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebsiteRow(onClick: () -> Unit) {
    val haptics = rememberAppHaptics()
    val colors = MaterialTheme.colorScheme
    Surface(onClick = { haptics.click(); onClick() }, color = colors.surface) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Language, null, Modifier.size(20.dp), tint = colors.primary)
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.about_link_website), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleSmall)
                Text(
                    CURSIMPLE_WEBSITE_URL.removePrefix("https://").trimEnd('/'),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(
    versionName: String,
    onVersionTap: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = lerp(colors.surface, colors.primaryContainer, 0.68f),
        contentColor = colors.onPrimaryContainer,
    ) {
        BoxWithConstraints {
            // Keep the skyline below the badges when they need the full width.
            val compact = maxWidth < 340.dp || LocalDensity.current.fontScale > 1.15f
            CampusSkyline(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (compact) 64.dp else 88.dp))
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = if (compact) 60.dp else 36.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // The adaptive asset includes the launcher safe zone on all four sides.
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(56.dp).scale(2f),
                    )
                    Column {
                        Text(stringResource(R.string.main_app_name), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.about_app_alt_name), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(
                    stringResource(R.string.about_tagline),
                    modifier = Modifier.padding(vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(
                    modifier = Modifier.padding(end = if (compact) 0.dp else 100.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroChip(text = "v$versionName", modifier = Modifier.testTag("about-version"), version = true, onClick = onVersionTap)
                    HeroChip(text = stringResource(releaseChannelLabel()))
                }
            }
        }
    }
}

@Composable
private fun HeroChip(text: String, modifier: Modifier = Modifier, version: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(50)
    val colors = MaterialTheme.colorScheme
    val pillModifier = modifier.minimumInteractiveComponentSize()
    val content: @Composable () -> Unit = {
        Box(Modifier.heightIn(min = 34.dp).padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = if (version) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    if (onClick != null) {
        val haptics = rememberAppHaptics()
        val interaction = remember { MutableInteractionSource() }
        Surface(
            onClick = { haptics.click(); onClick() },
            modifier = pillModifier.pressFeedback(interaction),
            interactionSource = interaction,
            shape = shape,
            color = colors.surface,
            content = content,
        )
    } else {
        Surface(
            modifier = pillModifier, shape = shape,
            color = if (version) colors.surface else lerp(colors.primaryContainer, colors.primary, 0.12f),
            contentColor = if (version) colors.onSurface else colors.onPrimaryContainer,
            content = content,
        )
    }
}

@Composable
private fun FeatureCard() {
    val features = listOf(
        Triple(
            Icons.Rounded.Extension,
            stringResource(R.string.about_feature_plugin_title),
            stringResource(R.string.about_feature_plugin_desc),
        ),
        Triple(
            Icons.Rounded.NotificationsActive,
            stringResource(R.string.about_feature_reminder_title),
            stringResource(R.string.about_feature_reminder_desc),
        ),
        Triple(
            Icons.Rounded.Widgets,
            stringResource(R.string.about_feature_widget_title),
            stringResource(R.string.about_feature_widget_desc),
        ),
        Triple(
            Icons.AutoMirrored.Rounded.VolumeOff,
            stringResource(R.string.about_feature_silence_title),
            stringResource(R.string.about_feature_silence_desc),
        ),
        Triple(
            Icons.Rounded.CloudSync,
            stringResource(R.string.about_feature_sync_title),
            stringResource(R.string.about_feature_sync_desc),
        ),
        Triple(
            Icons.Rounded.EventBusy,
            stringResource(R.string.about_feature_calendar_title),
            stringResource(R.string.about_feature_calendar_desc),
        ),
    )
    AboutCard {
        CardTitle(Icons.Rounded.Layers, stringResource(R.string.about_features_title))
        features.forEach { (icon, title, desc) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkCard(
    onOpenRepo: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenPlugins: () -> Unit,
) {
    AboutCard {
        CardTitle(Icons.Rounded.Code, stringResource(R.string.about_links_title))
        Text(
            text = stringResource(R.string.about_project_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinkRow(
            icon = Icons.Rounded.Code,
            title = stringResource(R.string.about_link_repo),
            subtitle = GITHUB_URL.removePrefix("https://"),
            external = true,
            onClick = onOpenRepo,
        )
        LinkRow(
            icon = Icons.Rounded.History,
            title = stringResource(R.string.about_link_releases),
            subtitle = stringResource(R.string.about_link_releases_desc),
            external = true,
            onClick = onOpenReleases,
        )
        LinkRow(
            icon = Icons.Rounded.Storefront,
            title = stringResource(R.string.about_link_plugins),
            subtitle = stringResource(R.string.about_link_plugins_desc),
            external = true,
            onClick = onOpenPlugins,
        )
    }
}

@Composable
private fun RuntimeCard(versionName: String) {
    val items = listOf(
        stringResource(R.string.about_version_label) to "v$versionName",
        stringResource(R.string.about_runtime_version_code) to BuildConfig.VERSION_CODE.toString(),
        stringResource(R.string.about_runtime_channel) to stringResource(releaseChannelLabel()),
        stringResource(R.string.about_runtime_android) to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        stringResource(R.string.about_runtime_abi) to (Build.SUPPORTED_ABIS?.firstOrNull().orEmpty().ifBlank { "-" }),
        stringResource(R.string.about_runtime_sdk) to "minSdk 24 / targetSdk 36",
    )
    AboutCard {
        CardTitle(Icons.Rounded.VerifiedUser, stringResource(R.string.about_runtime_title))
        items.forEach { (label, value) ->
            KeyValueRow(label = label, value = value)
        }
    }
}

@Composable
private fun TechStackCard() {
    val items = listOf(
        "Kotlin" to "2.3.21",
        "Jetpack Compose" to "BOM 2026.04.01",
        "Material 3" to "Compose M3",
        "RemoteViews" to stringResource(R.string.about_tech_widgets),
        "WorkManager" to stringResource(R.string.about_tech_workmanager),
        "DataStore" to stringResource(R.string.about_tech_datastore),
        "Kotlinx Coroutines" to "1.11.0",
        "Kotlinx Serialization" to "1.11.0",
        "Android WebView" to stringResource(R.string.about_tech_webview),
        "OkHttp" to stringResource(R.string.about_tech_okhttp),
    )
    AboutCard {
        CardTitle(Icons.Rounded.Layers, stringResource(R.string.about_tech_title))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        items.forEach { (name, version) ->
            KeyValueRow(label = name, value = version)
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "ABI v7a / v8a / x86 / x86_64 / universal",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyValueRow(label: String, value: String) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    external: Boolean = false,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        interactionSource = press,
        modifier = Modifier
            .fillMaxWidth()
            .pressFeedback(press),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (external) 17.dp else 20.dp),
            )
        }
    }
}

internal fun releaseChannelLabel(
    versionName: String = BuildConfig.VERSION_NAME,
    releaseChannel: String? = BuildConfig.RELEASE_CHANNEL,
): Int = if (
    com.x500x.cursimple.app.update.isPrereleaseBuild(versionName, releaseChannel)
) {
    R.string.about_channel_beta
} else {
    R.string.about_channel_stable
}

private fun resolveVersionName(context: Context): String {
    return runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName.orEmpty().ifBlank { "0.0.0" }
    }.getOrDefault("0.0.0")
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            if (it is ActivityNotFoundException) {
                Toast.makeText(context, context.getString(R.string.about_no_link_handler), Toast.LENGTH_SHORT).show()
            }
        }
}
