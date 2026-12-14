@file:Suppress("LocalContextGetResourceValueCall")

package com.x500x.cursimple.app

import com.x500x.cursimple.feature.plugin.ui.AppCircleIconButton
import com.x500x.cursimple.feature.plugin.ui.AppOutlinedButton
import com.x500x.cursimple.feature.plugin.ui.pressFeedback
import com.x500x.cursimple.feature.plugin.ui.rememberAppHaptics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.x500x.cursimple.feature.plugin.ui.AppModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.widget.Toast
import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.HarmonyWidgetExport
import com.x500x.cursimple.feature.widget.WidgetCatalog
import com.x500x.cursimple.feature.widget.WidgetCatalogEntry
import com.x500x.cursimple.feature.widget.WidgetDiagnostics
import com.x500x.cursimple.core.data.VendorPermissionKey
import com.x500x.cursimple.core.reminder.permission.MiuiPermissions
import com.x500x.cursimple.feature.plugin.ui.AppDialogTone
import com.x500x.cursimple.feature.plugin.ui.AppAlertDialog
import com.x500x.cursimple.feature.plugin.ui.AppDialogPrimaryButton
import com.x500x.cursimple.feature.plugin.ui.AppDialogSecondaryButton
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetPickerSheet(
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    vendorPermissionAcks: Set<String> = emptySet(),
    onVendorPermissionAckChange: (String, Boolean) -> Unit = { _, _ -> },
    pinUnsupportedOnDevice: Boolean = false,
    onPinUnsupportedOnDeviceChange: (Boolean) -> Unit = {},
    harmonyExport: (() -> HarmonyWidgetExport)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Refresh component-widget availability when reopening the picker.
    val entries = WidgetCatalog.pickerEntries(context)
    val pinSupported = WidgetCatalog.isPinSupported(context)
    val launcherVendor = remember(context) { WidgetCatalog.detectLauncherVendor(context) }

    var refreshTick by remember { mutableIntStateOf(0) }
    var lastResumeAtMillis by remember { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                // Pause pinning timeout while the system confirmation overlays the app.
                lastResumeAtMillis = android.os.SystemClock.elapsedRealtime()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: android.content.Intent?) {
                refreshTick++
            }
        }
        val filter = android.content.IntentFilter(WidgetCatalog.ACTION_WIDGET_INSTALLED_CHANGED)
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    // Recheck on composition entry because a launcher overlay may remove widgets without backgrounding the app.
    LaunchedEffect(Unit) { refreshTick++ }

    val installedCounts = remember(refreshTick) {
        entries.associate { it.id to WidgetCatalog.installedCount(context, it) }
    }

    var pendingConfirm by remember { mutableStateOf<WidgetCatalogEntry?>(null) }
    var pinWatch by remember { mutableStateOf<PinWatch?>(null) }
    var pinUnconfirmed by remember { mutableStateOf<WidgetCatalogEntry?>(null) }
    var manualGuideEntry by remember { mutableStateOf<WidgetCatalogEntry?>(null) }
    var showWidgetHelp by rememberSaveable { mutableStateOf(false) }
    var permissionNoticeEntry by remember { mutableStateOf<WidgetCatalogEntry?>(null) }
    // A manual retry bypasses remembered failure for one request only.
    var forcePinOnce by remember { mutableStateOf(false) }
    // Known unresponsive launchers or previously failed pinning attempts.
    val preferManualAdd = remember(pinUnsupportedOnDevice, forcePinOnce) {
        !forcePinOnce && (pinUnsupportedOnDevice || WidgetCatalog.pinLikelyIgnored(context))
    }
    val shortcutPermission = remember(context, refreshTick) { MiuiPermissions.installShortcut(context) }
    val needsVendorPermissionNotice = when (shortcutPermission) {
        true -> false
        false -> true
        null -> launcherVendor != WidgetCatalog.LauncherVendor.Other &&
            VendorPermissionKey.SHORTCUT_PIN !in vendorPermissionAcks
    }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.widget_sheet_title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                AppCircleIconButton(onClick = { showWidgetHelp = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = stringResource(R.string.widget_help_desc),
                    )
                }
            }
            Text(
                text = when {
                    preferManualAdd -> stringResource(R.string.widget_sheet_intro_pin_dead)
                    pinSupported -> stringResource(R.string.widget_sheet_intro_supported)
                    else -> stringResource(R.string.widget_sheet_intro_unsupported)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            entries.forEachIndexed { index, entry ->
                if (entry.fromComponents && entries.getOrNull(index - 1)?.fromComponents != true) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.widget_section_components),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.widget_section_components_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val installed = (installedCounts[entry.id] ?: 0) > 0
                val count = installedCounts[entry.id] ?: 0
                WidgetPickerRow(
                    entry = entry,
                    installed = installed,
                    installedCount = count,
                    enabled = true,
                    onClick = {
                        if (!pinSupported) {
                            manualGuideEntry = entry
                            return@WidgetPickerRow
                        }
                        pendingConfirm = entry
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    LaunchedEffect(pinWatch) {
        val watch = pinWatch ?: return@LaunchedEffect
        val entry = watch.entry
        val baseline = watch.baseline
        val requestedAt = android.os.SystemClock.elapsedRealtime()
        var pinned = false
        while (true) {
            if (WidgetCatalog.installedCount(context, entry) > baseline) {
                pinned = true
                break
            }
            val now = android.os.SystemClock.elapsedRealtime()
            // Count failure only after the user returns and the grace period elapses.
            val backInApp = lastResumeAtMillis > requestedAt &&
                now - lastResumeAtMillis > PIN_SETTLE_MILLIS
            if (backInApp || now - requestedAt > PIN_GIVE_UP_MILLIS) break
            val elapsed = now - requestedAt
            kotlinx.coroutines.delay(if (elapsed < PIN_FAST_POLL_WINDOW_MILLIS) PIN_POLL_MILLIS else PIN_SLOW_POLL_MILLIS)
        }
        pinWatch = null
        refreshTick++
        when {
            pinned -> onShowMessage(context.getString(R.string.widget_toast_added, entry.title))
            // Try the next provider if a vendor launcher silently drops the pinning request.
            watch.hasMore -> {
                when (val retry = WidgetCatalog.requestPin(context, entry, attempt = watch.attempt + 1)) {
                    is WidgetCatalog.PinRequestResult.Started -> {
                        onShowMessage(context.getString(R.string.widget_toast_retrying))
                        pinWatch = PinWatch(
                            entry = entry,
                            baseline = WidgetCatalog.installedCount(context, entry),
                            attempt = watch.attempt + 1,
                            hasMore = retry.hasMore,
                        )
                    }
                    else -> {
                        pinUnconfirmed = entry
                        onPinUnsupportedOnDeviceChange(true)
                    }
                }
            }
            else -> {
                pinUnconfirmed = entry
                forcePinOnce = false
                onPinUnsupportedOnDeviceChange(true)
            }
        }
    }

    permissionNoticeEntry?.let { entry ->
        AppAlertDialog(
            onDismissRequest = { permissionNoticeEntry = null },
            tone = AppDialogTone.Warning,
            icon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.widget_pin_permission_notice_title)) },
            text = { Text(stringResource(R.string.widget_pin_permission_notice_body)) },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    permissionNoticeEntry = null
                    WidgetCatalog.openShortcutPermission(context)
                }) { Text(stringResource(R.string.widget_pin_permission_notice_open)) }
            },
            dismissButton = {
                Row {
                    AppDialogSecondaryButton(onClick = {
                        permissionNoticeEntry = null
                        pendingConfirm = entry
                    }) { Text(stringResource(R.string.widget_pin_permission_notice_skip)) }
                    if (shortcutPermission == null) {
                        AppDialogSecondaryButton(onClick = {
                            permissionNoticeEntry = null
                            onVendorPermissionAckChange(VendorPermissionKey.SHORTCUT_PIN, true)
                            pendingConfirm = entry
                        }) { Text(stringResource(R.string.widget_pin_permission_notice_done)) }
                    }
                }
            },
        )
    }

    val unconfirmed = pinUnconfirmed
    if (unconfirmed != null) {
        AppAlertDialog(
            onDismissRequest = { pinUnconfirmed = null },
            tone = AppDialogTone.Warning,
            icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.widget_pin_unconfirmed_title)) },
            text = { Text(stringResource(R.string.widget_pin_unconfirmed_body, unconfirmed.title)) },
            confirmButton = {
                // Offer vendor permissions before issuing another pinning request.
                AppDialogPrimaryButton(onClick = {
                    pinUnconfirmed = null
                    WidgetCatalog.openShortcutPermission(context)
                }) { Text(stringResource(R.string.widget_pin_unconfirmed_permission)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = {
                    pinUnconfirmed = null
                    manualGuideEntry = unconfirmed
                }) {
                    Text(stringResource(R.string.widget_pin_unconfirmed_manual))
                }
            },
        )
    }

    if (showWidgetHelp) {
        WidgetHelpDialog(
            onDismiss = { showWidgetHelp = false },
            harmonyExport = harmonyExport,
        )
    }

    val guideEntry = manualGuideEntry
    if (guideEntry != null) {
        ManualAddGuideDialog(
            entry = guideEntry,
            vendor = launcherVendor,
            onOpenAppDetails = { WidgetCatalog.openAppDetails(context) },
            onDismiss = { manualGuideEntry = null },
            onRetryPin = if (preferManualAdd) {
                {
                    forcePinOnce = true
                    onPinUnsupportedOnDeviceChange(false)
                    pendingConfirm = guideEntry
                }
            } else {
                null
            },
        )
    }

    val pending = pendingConfirm
    if (pending != null) {
        val installed = (installedCounts[pending.id] ?: 0) > 0
        AppAlertDialog(
            onDismissRequest = { pendingConfirm = null },
            icon = { Icon(Icons.Rounded.Widgets, contentDescription = null, modifier = Modifier.size(22.dp)) },
            title = { Text(stringResource(R.string.widget_sheet_title)) },
            text = {
                Text(
                    if (installed) {
                        stringResource(R.string.widget_confirm_installed, pending.title)
                    } else {
                        stringResource(R.string.widget_confirm_new, pending.title)
                    }
                )
            },
            confirmButton = {
                AppDialogPrimaryButton(onClick = {
                    val entry = pending
                    pendingConfirm = null
                    if (preferManualAdd) {
                        manualGuideEntry = entry
                        return@AppDialogPrimaryButton
                    }
                    // Ask about vendor requirements before pinning; skipping proceeds without recording permission approval.
                    if (needsVendorPermissionNotice) {
                        permissionNoticeEntry = entry
                        return@AppDialogPrimaryButton
                    }
                    when (val result = WidgetCatalog.requestPin(context, entry)) {
                        is WidgetCatalog.PinRequestResult.Started -> {
                            onShowMessage(context.getString(R.string.widget_toast_requested))
                            pinWatch = PinWatch(
                                entry = entry,
                                baseline = installedCounts[entry.id] ?: 0,
                                attempt = 0,
                                hasMore = result.hasMore,
                            )
                        }
                        WidgetCatalog.PinRequestResult.Unsupported,
                        is WidgetCatalog.PinRequestResult.Failed -> {
                            manualGuideEntry = entry
                        }
                    }
                }) { Text(stringResource(R.string.widget_confirm_add)) }
            },
            dismissButton = {
                AppDialogSecondaryButton(onClick = { pendingConfirm = null }) { Text(stringResource(R.string.widget_confirm_cancel)) }
            },
        )
    }
}

private data class PinWatch(
    val entry: WidgetCatalogEntry,
    val baseline: Int,
    val attempt: Int,
    val hasMore: Boolean,
)

@Composable
private fun WidgetHelpDialog(
    onDismiss: () -> Unit,
    harmonyExport: (() -> HarmonyWidgetExport)?,
) {
    val context = LocalContext.current
    val report = remember { WidgetDiagnostics.collect(context) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.widget_help_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.widget_help_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                WidgetGuideSection(
                    title = stringResource(R.string.widget_help_generic_title),
                    steps = listOf(
                        stringResource(R.string.widget_help_generic_step1),
                        stringResource(R.string.widget_help_generic_step2),
                        stringResource(R.string.widget_help_generic_step3),
                        stringResource(R.string.widget_help_generic_step4),
                    ),
                )
                WidgetGuideSection(
                    title = stringResource(R.string.widget_help_resize_title),
                    steps = listOf(
                        stringResource(R.string.widget_help_resize_step1),
                        stringResource(R.string.widget_help_resize_step2),
                        stringResource(R.string.widget_help_resize_step3),
                    ),
                )
                widgetVendorGuides().forEach { guide ->
                    WidgetGuideSection(
                        title = stringResource(guide.titleRes),
                        steps = guide.stepRes.map { stringResource(it) },
                    )
                    if (guide.key == WidgetGuideKey.Huawei && harmonyExport != null) {
                        HarmonyWidgetExportButton(harmonyExport)
                    }
                }
                WidgetGuideSection(
                    title = stringResource(R.string.widget_diagnostics_title),
                    steps = report.lines.map { (label, value) -> "$label: $value" },
                )
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) { Text(stringResource(R.string.widget_help_got_it)) }
        },
        dismissButton = {
            AppDialogSecondaryButton(
                onClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText("cursimple-widget-diagnostics", report.asText()),
                    )
                    Toast.makeText(
                        context,
                        context.getString(R.string.widget_diagnostics_copied),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            ) { Text(stringResource(R.string.widget_diagnostics_copy)) }
        },
    )
}

/** Stable vendor-guide ID, independent of translated labels. */
private enum class WidgetGuideKey { OnePlus, Huawei, Xiaomi, Oppo, Vivo }

private data class WidgetGuide(
    val key: WidgetGuideKey,
    val titleRes: Int,
    val stepRes: List<Int>,
)

private fun widgetVendorGuides(): List<WidgetGuide> = listOf(
    WidgetGuide(
        key = WidgetGuideKey.OnePlus,
        titleRes = R.string.widget_guide_oneplus_title,
        stepRes = listOf(
            R.string.widget_guide_oneplus_step1,
            R.string.widget_guide_oneplus_step2,
            R.string.widget_guide_oneplus_step3,
            R.string.widget_guide_oneplus_step4,
        ),
    ),
    WidgetGuide(
        key = WidgetGuideKey.Huawei,
        titleRes = R.string.widget_guide_huawei_title,
        stepRes = listOf(
            R.string.widget_guide_huawei_step1,
            R.string.widget_guide_huawei_step2,
            R.string.widget_guide_huawei_step3,
            R.string.widget_guide_huawei_step4,
            R.string.widget_guide_huawei_step5,
        ),
    ),
    WidgetGuide(
        key = WidgetGuideKey.Xiaomi,
        titleRes = R.string.widget_guide_xiaomi_title,
        stepRes = listOf(
            R.string.widget_guide_xiaomi_step1,
            R.string.widget_guide_xiaomi_step2,
            R.string.widget_guide_xiaomi_step3,
        ),
    ),
    WidgetGuide(
        key = WidgetGuideKey.Oppo,
        titleRes = R.string.widget_guide_oppo_title,
        stepRes = listOf(
            R.string.widget_guide_oppo_step1,
            R.string.widget_guide_oppo_step2,
            R.string.widget_guide_oppo_step3,
        ),
    ),
    WidgetGuide(
        key = WidgetGuideKey.Vivo,
        titleRes = R.string.widget_guide_vivo_title,
        stepRes = listOf(
            R.string.widget_guide_vivo_step1,
            R.string.widget_guide_vivo_step2,
            R.string.widget_guide_vivo_step3,
            R.string.widget_guide_vivo_step4,
        ),
    ),
)

private fun widgetVendorGuide(vendor: WidgetCatalog.LauncherVendor): WidgetGuide? = when (vendor) {
    WidgetCatalog.LauncherVendor.Miui -> guideOf(WidgetGuideKey.Xiaomi)
    WidgetCatalog.LauncherVendor.Huawei -> guideOf(WidgetGuideKey.Huawei)
    WidgetCatalog.LauncherVendor.Oppo -> guideOf(WidgetGuideKey.OnePlus)
    WidgetCatalog.LauncherVendor.Vivo -> guideOf(WidgetGuideKey.Vivo)
    WidgetCatalog.LauncherVendor.Samsung,
    WidgetCatalog.LauncherVendor.Other -> null
}

private fun guideOf(key: WidgetGuideKey): WidgetGuide =
    widgetVendorGuides().first { it.key == key }

@Composable
private fun WidgetGuideSection(
    title: String,
    steps: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        steps.forEach { step ->
            Text(
                text = "• $step",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WidgetPickerRow(
    entry: WidgetCatalogEntry,
    installed: Boolean,
    installedCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val icon: ImageVector = when (entry.id) {
        "next" -> Icons.Rounded.AccessTime
        "today" -> Icons.Rounded.Today
        "reminder" -> Icons.Rounded.NotificationsActive
        "calendar" -> Icons.Rounded.CalendarMonth
        "tasks" -> Icons.Rounded.TaskAlt
        else -> Icons.Rounded.Widgets
    }
    var preview by remember(entry.componentWidgetKey) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var previewFailed by remember(entry.componentWidgetKey) { mutableStateOf(false) }
    var previewAttempt by remember(entry.componentWidgetKey) { mutableStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val definition = entry.componentWidgetKey?.let { key ->
        com.x500x.cursimple.core.data.widget.ComponentWidgetRegistry.read(context).firstOrNull { it.key == key }
    }
    LaunchedEffect(definition, colors, previewAttempt) {
        if (definition == null) return@LaunchedEffect
        previewFailed = false
        preview = null
        try {
            val render = com.x500x.cursimple.feature.widget.ComponentWidgetHooks.render ?: error("Renderer unavailable")
            preview = render(definition, 330f, 148f).bitmap
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) { previewFailed = true }
    }

    val haptics = rememberAppHaptics()
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptics.click()
            onClick()
        },
        enabled = enabled,
        interactionSource = press,
        modifier = Modifier
            .fillMaxWidth()
            .pressFeedback(press),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column {
            if (entry.componentWidgetKey != null) {
                Box(Modifier.fillMaxWidth().padding(12.dp).aspectRatio(330f / 148f).clip(RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    val bitmap = preview
                    if (bitmap != null) {
                        androidx.compose.foundation.Image(bitmap.asImageBitmap(), contentDescription = entry.title,
                            modifier = Modifier.fillMaxSize().testTag("widget-preview-${entry.componentWidgetKey}"), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    } else if (previewFailed) {
                        AppOutlinedButton(onClick = { previewAttempt++ }) { Text(stringResource(R.string.widget_preview_retry)) }
                    } else {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TrailingStatus(installed = installed, installedCount = installedCount)
            }
        }
    }
}

@Composable
private fun ManualAddGuideDialog(
    entry: WidgetCatalogEntry,
    vendor: WidgetCatalog.LauncherVendor,
    onOpenAppDetails: () -> Boolean,
    onDismiss: () -> Unit,
    onRetryPin: (() -> Unit)? = null,
) {
    val genericSteps = listOf(
        stringResource(R.string.widget_manual_step1),
        stringResource(R.string.widget_manual_step2),
        stringResource(R.string.widget_manual_step3),
        if (entry.fromComponents) stringResource(R.string.widget_manual_component_step4,
            stringResource(com.x500x.cursimple.feature.widget.R.string.component_widget_slot_label), entry.title)
        else stringResource(R.string.widget_manual_step4, entry.title),
    )
    val vendorGuide = widgetVendorGuide(vendor)
    // Do not offer irrelevant app settings for launchers that ignore widget pinning.
    val permissionTipRes = when {
        onRetryPin != null -> null
        else -> when (vendor) {
            WidgetCatalog.LauncherVendor.Miui -> R.string.widget_manual_hint_miui
            WidgetCatalog.LauncherVendor.Huawei -> R.string.widget_manual_hint_huawei
            WidgetCatalog.LauncherVendor.Oppo -> R.string.widget_manual_hint_oppo
            WidgetCatalog.LauncherVendor.Vivo -> R.string.widget_manual_hint_other
            WidgetCatalog.LauncherVendor.Samsung,
            WidgetCatalog.LauncherVendor.Other -> null
        }
    }
    val permissionTip = permissionTipRes?.let { stringResource(it) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(22.dp)) },
        title = { Text(stringResource(R.string.widget_manual_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.widget_manual_intro),
                    style = MaterialTheme.typography.bodyMedium,
                )
                genericSteps.forEach { step ->
                    Text(step, style = MaterialTheme.typography.bodySmall)
                }
                if (vendorGuide != null) {
                    Spacer(Modifier.height(4.dp))
                    vendorGuide.stepRes.forEach { step ->
                        Text(
                            stringResource(step),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (permissionTip != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        permissionTip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            AppDialogPrimaryButton(onClick = onDismiss) { Text(stringResource(R.string.widget_help_got_it)) }
        },
        dismissButton = {
            Row {
                onRetryPin?.let { retry ->
                    AppDialogSecondaryButton(onClick = {
                        onDismiss()
                        retry()
                    }) { Text(stringResource(R.string.widget_manual_retry_pin)) }
                }
                if (permissionTip != null) {
                    AppDialogSecondaryButton(onClick = {
                        onOpenAppDetails()
                        onDismiss()
                    }) { Text(stringResource(R.string.widget_manual_open_settings)) }
                }
            }
        },
    )
}

@Composable
private fun TrailingStatus(installed: Boolean, installedCount: Int) {
    if (installed) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(999.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (installedCount > 1) stringResource(R.string.widget_installed_count, installedCount) else stringResource(R.string.widget_installed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.widget_add_desc),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private const val PIN_SETTLE_MILLIS = 2_500L

/** Upper bound while waiting for the user to return. */
private const val PIN_GIVE_UP_MILLIS = 180_000L
private const val PIN_POLL_MILLIS = 400L
private const val PIN_SLOW_POLL_MILLIS = 2_000L
private const val PIN_FAST_POLL_WINDOW_MILLIS = 30_000L
