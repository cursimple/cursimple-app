package com.x500x.cursimple.app.guide

import androidx.annotation.StringRes
import com.x500x.cursimple.R

internal enum class GuideStep(
    @StringRes val tabRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
) {
    Schedule(R.string.guide_demo_schedule, R.string.guide_grid_title, R.string.guide_grid_body),
    Import(R.string.guide_demo_import, R.string.guide_school_import_title, R.string.guide_school_import_body),
    Manage(R.string.guide_demo_manage, R.string.guide_courses_title, R.string.guide_courses_body),
    Reminder(R.string.guide_demo_reminder, R.string.guide_reminders_title, R.string.guide_reminders_body),
}

internal fun shouldReviewFirstRunPermissions(guideCompleted: Boolean, permissionsReviewed: Boolean): Boolean =
    !guideCompleted && !permissionsReviewed

internal fun shouldShowFirstRunGuide(
    loaded: Boolean,
    disclaimerAccepted: Boolean,
    guideCompleted: Boolean,
    blockingDialogVisible: Boolean,
): Boolean = loaded && disclaimerAccepted && !guideCompleted && !blockingDialogVisible

internal fun nextGuideIndex(current: Int, total: Int): Int? =
    (current + 1).takeIf { it in 0 until total }

internal fun previousGuideIndex(current: Int): Int = (current - 1).coerceAtLeast(0)
