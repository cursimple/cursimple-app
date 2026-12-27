package com.x500x.cursimple.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.x500x.cursimple.core.data.widget.DataStoreWidgetPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class ScheduleGlanceWidgetReceiver : AppWidgetProvider() {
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
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val repository = DataStoreWidgetPreferencesRepository(appContext)
                appWidgetIds.forEach { repository.clearWidgetDayOffset(it) }
                WidgetLifecycleRefresher.onWidgetSetChanged(appContext, reason = "today_widget_deleted")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun updateWidgets(context: Context, appWidgetIds: IntArray? = null) =
            updateBatch(context, appWidgetIds, WidgetScheduleBatch())

        @Suppress("DEPRECATION")
        internal suspend fun updateBatch(context: Context, appWidgetIds: IntArray?, batch: WidgetScheduleBatch) {
            val appContext = context.widgetLocaleContext()
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = appWidgetIds ?: catalogWidgetIds(appContext, manager, "today")
            if (ids.isEmpty()) return
            val dayFor = ScheduleWidgetDataSource.dayLoader(appContext, batch)
            ids.forEach { appWidgetId ->
                val dayData = dayFor(appWidgetId)
                manager.updateAppWidget(
                    appWidgetId,
                    buildScheduleViews(appContext, appWidgetId, dayData, manager.getAppWidgetOptions(appWidgetId)),
                )
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    manager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_course_list)
                }
                WidgetBoundaryRefreshScheduler.record(appContext, "today", intArrayOf(appWidgetId), dayData.refreshAtMillis)
            }
        }

        @Suppress("DEPRECATION")
        private fun buildScheduleViews(
            context: Context,
            appWidgetId: Int,
            dayData: ScheduleWidgetDayData,
            options: Bundle,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule_today_surface)
            val openSchedule = Intent().apply {
                val anchor = dayData.targetDate.minusDays(dayData.offset.toLong())
                putExtra(WidgetDeepLinks.EXTRA_TODAY_WIDGET_ANCHOR, anchor.toString())
                if (dayData.manualOffset != 0) {
                    putExtra(WidgetDeepLinks.EXTRA_OPEN_SCHEDULE_DATE, dayData.targetDate.toString())
                }
            }

            views.applyWidgetBackground(context, dayData.widgetTheme)
            views.applyOpenAppClick(context, R.id.widget_root, appWidgetId, dayData.widgetTheme, openSchedule)

            views.setOnClickPendingIntent(
                R.id.widget_date_header,
                PendingIntent.getActivity(
                    context,
                    appWidgetId * 31 + "pick_date".hashCode(),
                    Intent().setClassName(context, WidgetDeepLinks.DATE_PICKER_ACTIVITY)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        .setData(Uri.Builder().scheme("cursimple-widget").authority("pick-date").appendPath(appWidgetId.toString()).build())
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        .putExtra(WidgetDeepLinks.EXTRA_SHOWN_DATE, dayData.targetDate.toString()),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    android.app.ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle(),
                ),
            )
            val date = context.widgetMonthDayText(dayData.targetDate)
            val fullTitle = context.getString(R.string.widget_title_date_tag, date, context.widgetDayTagText(widgetDayTag(dayData.offset)))
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 330)
            // The arrows and horizontal padding reserve 100dp regardless of the system font scale.
            val titleWidth = (width - 100) / context.resources.configuration.fontScale
            val title = when {
                titleWidth >= 130 -> fullTitle
                titleWidth >= 80 -> date
                else -> context.getString(R.string.widget_month_day_short, dayData.targetDate.monthValue, dayData.targetDate.dayOfMonth)
            }
            views.setTextViewText(R.id.widget_title, title)
            views.setContentDescription(R.id.widget_title, fullTitle)
            val subtitle = scheduleWidgetSubtitle(
                dayOfWeek = dayData.targetDate.dayOfWeek.value,
                termStartMissing = dayData.termStartMissing,
                beforeTermStart = dayData.beforeTermStart,
                sourceDate = dayData.sourceDate.takeIf { it != dayData.targetDate },
                holidayLabel = dayData.holidayLabel,
            )
            views.setTextViewText(R.id.widget_subtitle, context.scheduleWidgetSubtitleText(subtitle))
            views.setOnClickPendingIntent(
                R.id.widget_prev,
                actionPendingIntent(
                    context,
                    appWidgetId,
                    ScheduleWidgetActionReceiver.ACTION_PREV,
                    dayData.offset,
                    dayData.targetDate,
                ),
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                actionPendingIntent(
                    context,
                    appWidgetId,
                    ScheduleWidgetActionReceiver.ACTION_NEXT,
                    dayData.offset,
                    dayData.targetDate,
                ),
            )
            views.setViewVisibility(R.id.widget_prev, View.VISIBLE)
            views.setViewVisibility(R.id.widget_next, View.VISIBLE)
            views.setViewVisibility(R.id.widget_reset, if (dayData.manualOffset == 0) View.GONE else View.VISIBLE)
            // Chips mirror the card badge exactly: a filled circle with the count, then the wording.
            val warningFlags = listOf(
                true to dayData.rows.any { it.endWarning == com.x500x.cursimple.core.kernel.model.CourseEndWarning.FinalWeek && !it.onHoliday },
                false to dayData.rows.any { it.endWarning == com.x500x.cursimple.core.kernel.model.CourseEndWarning.NearEnd && !it.onHoliday },
            ).filter { it.second }
            views.removeAllViews(R.id.widget_end_legend_row)
            warningFlags.forEach { (final, _) ->
                val chip = RemoteViews(context.packageName, R.layout.widget_end_legend_chip)
                chip.setTextViewText(R.id.end_legend_badge, "")
                chip.setInt(
                    R.id.end_legend_badge,
                    "setBackgroundResource",
                    if (final) R.drawable.widget_bg_end_badge_final else R.drawable.widget_bg_end_badge_near,
                )
                chip.setTextViewText(
                    R.id.end_legend_label,
                    context.getString(if (final) R.string.widget_legend_end_final_short else R.string.widget_legend_end_near_short),
                )
                views.addView(R.id.widget_end_legend_row, chip)
            }
            views.setViewVisibility(R.id.widget_end_legend_row, if (warningFlags.isEmpty()) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.widget_reset, context.getString(R.string.widget_today_reset))
            views.setOnClickPendingIntent(
                R.id.widget_reset,
                actionPendingIntent(
                    context,
                    appWidgetId,
                    ScheduleWidgetActionReceiver.ACTION_RESET,
                    dayData.offset,
                ),
            )

            views.setWidgetRows(
                listId = R.id.widget_course_list,
                rows = dayData.rows,
                stableId = { it.stableId },
                buildRow = { buildScheduleCourseRow(context, it, dayData.themeAccent, dayData.widgetTheme) },
                fallbackAdapter = {
                    views.setRemoteAdapter(
                        R.id.widget_course_list,
                        courseListIntent(
                            context = context,
                            appWidgetId = appWidgetId,
                            revision = widgetListRevision(dayData.targetDate, dayData.offset, dayData.rows),
                        ),
                    )
                },
            )
            views.applyOpenAppListTemplate(context, R.id.widget_course_list, appWidgetId, dayData.widgetTheme, openSchedule)
            views.setEmptyView(R.id.widget_course_list, R.id.widget_empty)
            val hasRows = dayData.rows.isNotEmpty()
            views.setViewVisibility(R.id.widget_course_list, if (hasRows) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_empty, if (hasRows) View.GONE else View.VISIBLE)
            views.applyOpenAppClick(context, R.id.widget_empty, appWidgetId, dayData.widgetTheme, openSchedule)
            val emptyText = dayData.moodLine ?: context.scheduleWidgetEmptyText(
                scheduleWidgetEmptyLabel(
                    termStartMissing = dayData.termStartMissing,
                    beforeTermStart = dayData.beforeTermStart,
                    termStartDate = dayData.termStartDate,
                    offset = dayData.offset,
                    holidayLabel = dayData.holidayLabel,
                    showEvents = dayData.widgetTheme.showEvents,
                ),
            )
            val empty = widgetEmptySurface(context, dayData.widgetTheme, emptyText, secondary = true)
            empty.setTextViewTextSize(R.id.widget_empty_text, android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            empty.setViewPadding(R.id.widget_empty_text, 0, 0, 0, 0)
            views.removeAllViews(R.id.widget_empty)
            views.addView(R.id.widget_empty, empty)
            return views
        }

        private fun actionPendingIntent(
            context: Context,
            appWidgetId: Int,
            action: String,
            currentOffset: Int,
            renderedDate: java.time.LocalDate? = null,
        ): PendingIntent {
            val intent = Intent(context, ScheduleWidgetActionReceiver::class.java).apply {
                setPackage(context.packageName)
                putExtra(ScheduleWidgetActionReceiver.EXTRA_ACTION, action)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(ScheduleWidgetActionReceiver.EXTRA_CURRENT_OFFSET, currentOffset)
                // Recompute relative offset from the rendered absolute date after midnight.
                renderedDate?.let { putExtra(ScheduleWidgetActionReceiver.EXTRA_RENDERED_DATE, it.toString()) }
            }
            return PendingIntent.getBroadcast(
                context,
                appWidgetId * 31 + action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun courseListIntent(context: Context, appWidgetId: Int, revision: String): Intent =
            Intent(context, ScheduleWidgetRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                putExtra(EXTRA_WIDGET_LIST_REVISION, revision)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }

    }
}

/** Separately registered vendor provider copy for launcher actions and metadata. */
class ScheduleGlanceWidgetReceiverMIUI : ScheduleGlanceWidgetReceiver()
