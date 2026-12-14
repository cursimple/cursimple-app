package com.x500x.cursimple.feature.widget

import android.os.SystemClock
import android.widget.RemoteViews

internal fun RemoteViews.setWidgetTimer(
    viewId: Int,
    text: String,
    targetMillis: Long?,
    countDown: Boolean = true,
    format: String? = null,
) {
    val now = System.currentTimeMillis()
    if (targetMillis == null || countDown && targetMillis <= now) {
        setChronometer(viewId, SystemClock.elapsedRealtime(), null, false)
        setTextViewText(viewId, text)
        return
    }
    setChronometerCountDown(viewId, countDown)
    setChronometer(viewId, SystemClock.elapsedRealtime() + (targetMillis - now), format, true)
}
