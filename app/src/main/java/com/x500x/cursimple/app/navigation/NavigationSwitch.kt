package com.x500x.cursimple.app.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.x500x.cursimple.R
import com.x500x.cursimple.feature.plugin.ui.AppConfirmationDialog
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics

internal enum class NavigationTarget(val icon: Int, val label: Int, val title: Int, val message: Int) {
    BottomBar(R.drawable.ic_navigation_bottom, R.string.navigation_use_bottom,
        R.string.navigation_toggle_to_bottom_title, R.string.navigation_toggle_to_bottom_message),
    Sidebar(R.drawable.ic_navigation_sidebar, R.string.navigation_use_sidebar,
        R.string.navigation_toggle_to_sidebar_title, R.string.navigation_toggle_to_sidebar_message),
}

@Composable
internal fun NavigationSwitchButton(target: NavigationTarget, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberAppHaptics()
    AppOutlinedButton(
        onClick = { haptics.click(); onClick() },
        modifier = modifier.minimumInteractiveComponentSize().height(36.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = lerp(colors.surface, colors.primaryContainer, 0.5f),
            contentColor = colors.primary,
        ),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.36f)),
    ) {
        Icon(ImageVector.vectorResource(target.icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(target.label), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun NavigationSwitchDialog(target: NavigationTarget, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AppConfirmationDialog(
        title = stringResource(target.title),
        message = stringResource(target.message),
        icon = ImageVector.vectorResource(target.icon),
        confirmLabel = stringResource(R.string.navigation_toggle_confirm),
        cancelLabel = stringResource(R.string.settings_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
