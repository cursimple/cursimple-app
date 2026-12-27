package com.x500x.cursimple.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class NextCourseGlanceWidgetReceiver : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (handleVendorWidgetUpdate(context, intent, Companion::updateWidgets)) return
        super.onReceive(context, intent)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                updateWidgets(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        notifyWidgetUpdated(context)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                updateWidgets(context.applicationContext, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                updateWidgets(context.applicationContext, intArrayOf(appWidgetId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetBoundaryRefreshScheduler.remove(context, appWidgetIds)
        WidgetLifecycleRefresher.onWidgetSetChanged(context.applicationContext, reason = "next_widget_deleted")
    }

    companion object {
        suspend fun updateWidgets(context: Context, appWidgetIds: IntArray? = null) {
            updateWidgetsAndGetData(context, appWidgetIds)
        }

        @Suppress("DEPRECATION")
        internal suspend fun updateWidgetsAndGetData(context: Context, appWidgetIds: IntArray? = null, batch: WidgetScheduleBatch = WidgetScheduleBatch()): NextCourseWidgetData? {
            val appContext = context.widgetLocaleContext()
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = appWidgetIds ?: catalogWidgetIds(appContext, manager, "next")
            if (ids.isEmpty()) return null
            val data = NextCourseDataSource.load(appContext, batch = batch)
            ids.forEach { appWidgetId ->
                manager.updateAppWidget(appWidgetId, buildViews(appContext, appWidgetId, data))
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.next_course_list)
                }
            }
            val next = data.clock.nextRefresh { visibleNextCourseRows(data.rows).forEach { nextCourse(it) } }
            WidgetBoundaryRefreshScheduler.record(appContext, "next", ids, next)
            return data
        }

        @Suppress("DEPRECATION")
        private fun buildViews(
            context: Context,
            appWidgetId: Int,
            data: NextCourseWidgetData,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next_course_surface)
            views.applyWidgetBackground(context, data.widgetTheme)
            views.applyOpenAppClick(context, R.id.next_course_root, appWidgetId, data.widgetTheme)
            views.setTextViewText(R.id.next_course_title, data.headerLabel)
            if (data.badgeText != null) {
                views.setViewVisibility(R.id.next_course_badge, View.VISIBLE)
                views.setWidgetTimer(R.id.next_course_badge, data.badgeText, data.countdownAtMillis,
                    format = context.getString(R.string.widget_countdown_clock))
            } else {
                views.setWidgetTimer(R.id.next_course_badge, "", null)
                views.setViewVisibility(R.id.next_course_badge, View.GONE)
            }
            val visibleRows = visibleNextCourseRows(data.rows)
            val hasRows = visibleRows.isNotEmpty()
            views.setWidgetRows(
                listId = R.id.next_course_list,
                rows = visibleRows,
                stableId = { it.stableId },
                buildRow = { buildNextCourseRow(context, it, data.themeAccent, data.widgetTheme) },
                fallbackAdapter = {
                    views.setRemoteAdapter(
                        R.id.next_course_list,
                        listIntent(
                            context = context,
                            appWidgetId = appWidgetId,
                            revision = widgetListRevision(data.headerLabel, data.badgeText, visibleRows),
                        ),
                    )
                },
            )
            views.applyOpenAppListTemplate(context, R.id.next_course_list, appWidgetId, data.widgetTheme)
            views.setEmptyView(R.id.next_course_list, R.id.next_course_empty)
            views.setViewVisibility(R.id.next_course_list, if (hasRows) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.next_course_empty, if (hasRows) View.GONE else View.VISIBLE)
            views.applyOpenAppClick(context, R.id.next_course_empty, appWidgetId, data.widgetTheme)
            views.removeAllViews(R.id.next_course_empty)
            views.addView(R.id.next_course_empty, widgetEmptySurface(context, data.widgetTheme, data.emptyTitle))
            return views
        }

        private fun listIntent(context: Context, appWidgetId: Int, revision: String): Intent =
            Intent(context, NextCourseRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_WIDGET_LIST_REVISION, revision)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
    }
}

class NextCourseGlanceWidgetReceiverMIUI : NextCourseGlanceWidgetReceiver()
