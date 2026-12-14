package com.x500x.cursimple.app.guide

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import com.x500x.cursimple.R

internal data class GuideStep(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @RawRes val animationRes: Int,
    @DrawableRes val posterRes: Int,
)

internal fun firstRunGuideSteps(): List<GuideStep> = listOf(
    GuideStep(R.string.guide_grid_title, R.string.guide_grid_body, R.raw.first_run_week, R.drawable.first_run_week_poster),
    GuideStep(R.string.guide_school_import_title, R.string.guide_school_import_body, R.raw.first_run_school, R.drawable.first_run_school_poster),
    GuideStep(R.string.guide_courses_title, R.string.guide_courses_body, R.raw.first_run_library, R.drawable.first_run_library_poster),
    GuideStep(R.string.guide_reminders_title, R.string.guide_reminders_body, R.raw.first_run_reminder, R.drawable.first_run_reminder_poster),
)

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
