package com.x500x.cursimple.app.guide

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.x500x.cursimple.R
import com.x500x.cursimple.app.launchSettingsIntents
import com.x500x.cursimple.app.navigation.routeTransition
import com.x500x.cursimple.feature.plugin.ui.AppMotion
import com.x500x.cursimple.app.permission.PermissionRequestOutcome
import com.x500x.cursimple.app.permission.findActivity
import com.x500x.cursimple.app.permission.permissionRequestOutcome
import com.x500x.cursimple.core.reminder.permission.AlarmPermission
import com.x500x.cursimple.core.reminder.permission.AlarmSettingsIntents
import com.x500x.cursimple.core.reminder.permission.readAlarmPermissionState
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton

private class FirstRunCoreStep(
    val permission: AlarmPermission,
    val icon: ImageVector,
    @StringRes val titleRes: Int,
    @StringRes val purposeRes: Int,
)

/** Order in which the first-run page asks for the permissions that reminders depend on. */
private val firstRunCoreSteps = listOf(
    FirstRunCoreStep(
        AlarmPermission.Notifications, Icons.Rounded.Notifications,
        R.string.settings_permission_notification, R.string.permissions_notification_purpose,
    ),
    FirstRunCoreStep(
        AlarmPermission.ExactAlarm, Icons.Rounded.Schedule,
        R.string.settings_permission_exact_alarm, R.string.permissions_exact_alarm_purpose,
    ),
    FirstRunCoreStep(
        AlarmPermission.FullScreenIntent, Icons.Rounded.Fullscreen,
        R.string.settings_permission_full_screen, R.string.permissions_full_screen_purpose,
    ),
    FirstRunCoreStep(
        AlarmPermission.BatteryUnrestricted, Icons.Rounded.BatterySaver,
        R.string.settings_permission_battery_title, R.string.permissions_battery_purpose,
    ),
)

internal val FirstRunCorePermissions: List<AlarmPermission> = firstRunCoreSteps.map { it.permission }

/**
 * The next core permission that is neither granted nor skipped for now, or null when the
 * flow has nothing left to ask.
 */
internal fun nextFirstRunCorePermission(
    granted: Set<AlarmPermission>,
    skipped: Set<AlarmPermission>,
): AlarmPermission? = FirstRunCorePermissions.firstOrNull { it !in granted && it !in skipped }

/**
 * Asks for one core permission at a time. Runtime notification access uses the system dialog;
 * special access opens its settings page. Returning from settings re-reads the state, so the
 * flow moves on by itself once the permission is on.
 */
@Composable
internal fun FirstRunCorePermissionsCard(onContinue: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember(context) { mutableStateOf(readAlarmPermissionState(context).granted) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = readAlarmPermissionState(context).granted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var skippedNames by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var notificationBlocked by rememberSaveable { mutableStateOf(false) }
    var notificationDenied by rememberSaveable { mutableStateOf(false) }
    val skipped = AlarmPermission.entries.filter { it.name in skippedNames }.toSet()

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        val canAskAgain = context.findActivity()?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
        } ?: true
        if (permissionRequestOutcome(isGranted, canAskAgain) == PermissionRequestOutcome.PermanentlyDenied) {
            notificationBlocked = true
        }
        notificationDenied = !isGranted
        granted = readAlarmPermissionState(context).granted
    }

    val current = nextFirstRunCorePermission(granted, skipped)
    val currentStep = firstRunCoreSteps.indexOfFirst { it.permission == current }
    val motionEnabled = AppMotion.isMotionEnabled(context)
    Box(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().testTag("first-run-permissions"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings_dest_permissions), style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(
                progress = { if (currentStep < 0) 1f else (currentStep + 1f) / firstRunCoreSteps.size },
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedContent(
                targetState = current,
                transitionSpec = { routeTransition(motionEnabled = motionEnabled) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "permission_step",
            ) { permission ->
                val step = firstRunCoreSteps.firstOrNull { it.permission == permission }
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (step != null) {
                        Text(
                            stringResource(R.string.permissions_core_step_progress, firstRunCoreSteps.indexOf(step) + 1, firstRunCoreSteps.size),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(step?.icon ?: Icons.Rounded.CheckCircle, contentDescription = null,
                            modifier = Modifier.padding(16.dp).size(32.dp))
                    }
                    Text(
                        stringResource(step?.titleRes ?: R.string.permissions_core_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(step?.purposeRes ?: if (FirstRunCorePermissions.all { it in granted }) {
                            R.string.permissions_core_done_all
                        } else R.string.permissions_core_done_skipped),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (step != null) {
                        Text(stringResource(R.string.permissions_core_body), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (permission == AlarmPermission.Notifications && notificationDenied) {
                        Text(
                            stringResource(if (notificationBlocked) R.string.permissions_request_use_settings else R.string.permissions_core_denied),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            val runtimeNotification = current == AlarmPermission.Notifications &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationBlocked
            Button(
                onClick = {
                    when {
                        current == null -> onContinue()
                        runtimeNotification -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else -> launchSettingsIntents(context, AlarmSettingsIntents.forPermission(context, current))
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(when {
                    current == null -> R.string.guide_continue_to_demo
                    runtimeNotification -> R.string.permissions_action_grant
                    else -> R.string.permissions_action_settings
                }))
            }
            if (current != null) {
                AppOutlinedButton(
                    onClick = { skippedNames = ArrayList(skippedNames + current.name) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.permissions_core_skip))
                }
                androidx.compose.material3.TextButton(onClick = onContinue, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.permissions_core_skip_remaining))
                }
            }
        }
    }
}
