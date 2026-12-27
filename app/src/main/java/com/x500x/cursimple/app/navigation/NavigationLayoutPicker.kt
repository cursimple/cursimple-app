package com.x500x.cursimple.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.core.data.navigation.AppLayoutSelection
import com.x500x.cursimple.core.data.navigation.BUILT_IN_BOTTOM_BAR
import com.x500x.cursimple.core.data.navigation.BottomBarSize
import com.x500x.cursimple.core.data.navigation.DrawerLayout
import com.x500x.cursimple.core.data.navigation.NavDestination
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

/** Both onboarding and settings show the active navigation, including a component's custom order. */
@Composable
internal fun NavigationLayoutPicker(
    drawer: DrawerLayout,
    effectiveLayout: AppLayoutSelection?,
    size: BottomBarSize,
    onChange: (AppLayoutSelection?) -> Unit,
) {
    val bar = effectiveLayout ?: BUILT_IN_BOTTOM_BAR
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NavigationOption(
            tag = "layout-drawer",
            title = stringResource(R.string.navigation_drawer),
            description = stringResource(R.string.navigation_drawer_description),
            selected = effectiveLayout == null,
            onSelect = { onChange(null) },
        ) { DrawerPreview(drawer) }
        NavigationOption(
            tag = "layout-bottom-bar",
            title = stringResource(R.string.settings_bottom_bar_group),
            description = stringResource(
                if (bar.componentOwnerId != null) R.string.settings_sidebar_component_layout
                else R.string.navigation_bottom_description,
            ),
            selected = effectiveLayout != null,
            onSelect = { onChange(BUILT_IN_BOTTOM_BAR) },
        ) {
            Column {
                TimetableStrip()
                BottomBarPreview(bar.items, size)
            }
        }
    }
}

@Composable
private fun NavigationOption(
    tag: String,
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer.copy(alpha = .32f) else colors.surface,
        label = "navigation selection",
    )
    Surface(
        selected = selected,
        onClick = {
            if (!selected) {
                haptics.click()
                onSelect()
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics { role = Role.RadioButton },
        shape = RoundedCornerShape(20.dp),
        color = fill,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = selected, onClick = null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface)
                    Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clearAndSetSemantics { }) { preview() }
        }
    }
}

@Composable
private fun DrawerPreview(layout: DrawerLayout) {
    val colors = MaterialTheme.colorScheme
    val entries = remember(layout) { layout.visible.take(3) }
    Box(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh)) {
        Column(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.46f)) {
            repeat(2) { TimetableStrip() }
        }
        Box(Modifier.matchParentSize().background(colors.scrim.copy(alpha = .20f)))
        Column(
            modifier = Modifier.fillMaxWidth(.64f)
                .background(colors.surfaceContainer, RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            entries.forEach { destination ->
                val selected = destination == NavDestination.Schedule
                val tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .then(if (selected) Modifier.background(colors.primaryContainer, CircleShape) else Modifier)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (selected) destination.icon else destination.toAppScreen().outlinedIcon, null,
                        modifier = Modifier.size(18.dp), tint = tint)
                    Text(stringResource(destination.labelRes), color = tint, style = MaterialTheme.typography.labelMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TimetableStrip() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.surfaceContainerLow).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(5) { day ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(2) { period ->
                    val color = when ((day + period * 2) % 5) {
                        0 -> colors.primaryContainer
                        2 -> colors.tertiaryContainer
                        3 -> colors.secondaryContainer
                        else -> colors.surface
                    }
                    Box(Modifier.fillMaxWidth().height(16.dp).background(color, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}
