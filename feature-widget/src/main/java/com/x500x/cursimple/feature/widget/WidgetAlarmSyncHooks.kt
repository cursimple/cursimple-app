package com.x500x.cursimple.feature.widget

import android.content.Context
internal fun notifyWidgetUpdated(context: Context) {
    WidgetLifecycleRefresher.onWidgetUpdated(context, reason = "widget_update")
}

object WidgetGuardHooks {
    @Volatile
    var onGuardTick: ((Context) -> Unit)? = null
}
