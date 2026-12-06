package com.x500x.cursimple.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CURRENT = 9

class ShouldShowUpdateBadgeTest {
    @Test
    fun `no check result yet means no badge`() {
        assertFalse(shouldShowUpdateBadge(UpdateNoticeState(), CURRENT))
    }

    @Test
    fun `a newer version shows the badge`() {
        assertTrue(shouldShowUpdateBadge(UpdateNoticeState(versionCode = 10), CURRENT))
    }

    @Test
    fun `the installed version or an older one shows nothing`() {
        assertFalse(shouldShowUpdateBadge(UpdateNoticeState(versionCode = CURRENT), CURRENT))
        assertFalse(shouldShowUpdateBadge(UpdateNoticeState(versionCode = 8), CURRENT))
    }

    @Test
    fun `ignoring the version clears the badge`() {
        val state = UpdateNoticeState(versionCode = 10, ignoredVersionCode = 10)

        assertFalse(shouldShowUpdateBadge(state, CURRENT))
    }

    @Test
    fun `a version newer than the ignored one brings the badge back`() {
        val state = UpdateNoticeState(versionCode = 11, ignoredVersionCode = 10)

        assertTrue(shouldShowUpdateBadge(state, CURRENT))
    }

    @Test
    fun `a new version only shows a badge until the user enables popups`() {
        val offered = UpdateNoticeState(versionCode = 10)
        assertTrue(shouldShowUpdateBadge(offered, CURRENT))
        assertFalse(shouldShowAutomaticUpdateDialog(offered, CURRENT, mutedVersionCode = null, popupEnabled = false))
        assertTrue(shouldShowAutomaticUpdateDialog(offered, CURRENT, mutedVersionCode = null, popupEnabled = true))
    }

    @Test
    fun `later mutes the popup while retaining the update badge and allowing a newer popup`() {
        val offered = UpdateNoticeState(versionCode = 10)
        assertFalse(shouldShowAutomaticUpdateDialog(offered, CURRENT, mutedVersionCode = 10, popupEnabled = true))
        assertTrue(shouldShowUpdateBadge(offered, CURRENT))
        assertTrue(shouldShowAutomaticUpdateDialog(offered.copy(versionCode = 11), CURRENT, mutedVersionCode = 10, popupEnabled = true))
    }

    @Test
    fun `ignored and older releases never trigger automatic dialogs`() {
        assertFalse(shouldShowAutomaticUpdateDialog(UpdateNoticeState(versionCode = 8), CURRENT, null, popupEnabled = true))
        assertFalse(shouldShowAutomaticUpdateDialog(UpdateNoticeState(versionCode = 10, ignoredVersionCode = 10), CURRENT, null, popupEnabled = true))
    }
}
