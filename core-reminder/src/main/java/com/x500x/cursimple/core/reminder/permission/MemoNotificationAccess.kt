package com.x500x.cursimple.core.reminder.permission

import android.app.NotificationManager
import android.content.Context
import android.os.Build

const val MEMO_REMINDER_CHANNEL_ID = "memo_reminders"

fun canPostMemoReminders(context: Context): Boolean =
    hasNotificationPermission(context) && (
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(MEMO_REMINDER_CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        )
