package com.x500x.cursimple.feature.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleHintBannerSwipeTest {
    private val width = 1000f
    private val minDismissDistance = 240f
    private val flingVelocity = 1200f
    private val minFlingDistance = 36f

    @Test
    fun slowDragBelowThresholdSnapsBack() {
        assertNull(
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 180f,
                velocityPxPerSec = 50f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
        assertNull(
            resolveScheduleBannerSwipeDismiss(
                offsetPx = -200f,
                velocityPxPerSec = -80f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
    }

    @Test
    fun slowDragPastThresholdDismissesInDraggedDirection() {
        assertEquals(
            ScheduleBannerSwipeDirection.Right,
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 300f,
                velocityPxPerSec = 40f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
        assertEquals(
            ScheduleBannerSwipeDirection.Left,
            resolveScheduleBannerSwipeDismiss(
                offsetPx = -300f,
                velocityPxPerSec = -20f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
    }

    @Test
    fun fastFlickInSameDirectionDismissesEvenWithShortDrag() {
        assertEquals(
            ScheduleBannerSwipeDirection.Left,
            resolveScheduleBannerSwipeDismiss(
                offsetPx = -60f,
                velocityPxPerSec = -1800f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
        assertEquals(
            ScheduleBannerSwipeDirection.Right,
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 60f,
                velocityPxPerSec = 1800f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
    }

    @Test
    fun flickingBackTowardCenterCancelsDismissEvenPastDistanceThreshold() {
        assertNull(
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 340f,
                velocityPxPerSec = -1500f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
    }

    @Test
    fun tinyAccidentalJitterDoesNotDismiss() {
        assertNull(
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 10f,
                velocityPxPerSec = 2000f,
                widthPx = width,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
        assertNull(
            resolveScheduleBannerSwipeDismiss(
                offsetPx = 300f,
                velocityPxPerSec = 0f,
                widthPx = 0f,
                minDismissDistancePx = minDismissDistance,
                flingVelocityPxPerSec = flingVelocity,
                minFlingDistancePx = minFlingDistance,
            ),
        )
    }
}
