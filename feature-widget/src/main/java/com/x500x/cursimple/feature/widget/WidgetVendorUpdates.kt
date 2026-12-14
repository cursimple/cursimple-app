package com.x500x.cursimple.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.x500x.cursimple.core.reminder.logging.ReminderLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal const val HUAWEI_WIDGET_UPDATE = "com.huawei.android.launcher.action.APPWIDGET_UPDATE"
internal const val HONOR_WIDGET_UPDATE = "com.hihonor.android.launcher.action.APPWIDGET_UPDATE"

internal val VENDOR_WIDGET_UPDATE_ACTIONS: Set<String> = setOf(
    "miui.appwidget.action.APPWIDGET_UPDATE",
    "com.vivo.widget.action.APPWIDGET_UPDATE",
    HUAWEI_WIDGET_UPDATE,
    HONOR_WIDGET_UPDATE,
    "com.oppo.launcher.action.APPWIDGET_UPDATE",
)

internal fun widgetUpdateTargets(installed: IntArray, requested: IntArray?, single: Int): IntArray = when {
    installed.isEmpty() -> installed
    requested != null -> installed.filter { it in requested }.toIntArray()
    single != AppWidgetManager.INVALID_APPWIDGET_ID -> installed.filter { it == single }.toIntArray()
    else -> installed
}

internal fun AppWidgetProvider.handleVendorWidgetUpdate(
    context: Context,
    intent: Intent,
    refresh: suspend (Context, IntArray?) -> Unit,
): Boolean {
    val action = intent.action
    if (action !in VENDOR_WIDGET_UPDATE_ACTIONS) return false
    val appContext = context.applicationContext
    val provider = ComponentName(appContext, javaClass)
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
        try {
            val targets = if (action == HUAWEI_WIDGET_UPDATE || action == HONOR_WIDGET_UPDATE) {
                val installed = AppWidgetManager.getInstance(appContext).getAppWidgetIds(provider)
                widgetUpdateTargets(
                    installed,
                    intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS),
                    intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID),
                )
            } else null
            if (targets == null || targets.isNotEmpty()) refresh(appContext, targets)
        } catch (error: Throwable) {
            ReminderLogger.warn(
                "widget.vendor_update.failure",
                mapOf("action" to intent.action.orEmpty()),
                error,
            )
        } finally {
            pendingResult.finish()
        }
    }
    return true
}
