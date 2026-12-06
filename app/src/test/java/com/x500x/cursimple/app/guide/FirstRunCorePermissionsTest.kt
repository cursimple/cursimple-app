package com.x500x.cursimple.app.guide

import com.x500x.cursimple.core.reminder.permission.AlarmPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextFirstRunCorePermissionTest {
    @Test
    fun `asks for notifications first when nothing is granted or skipped`() {
        assertEquals(
            AlarmPermission.Notifications,
            nextFirstRunCorePermission(granted = emptySet(), skipped = emptySet()),
        )
    }

    @Test
    fun `follows the fixed order of core permissions`() {
        assertEquals(
            listOf(
                AlarmPermission.Notifications,
                AlarmPermission.ExactAlarm,
                AlarmPermission.FullScreenIntent,
                AlarmPermission.BatteryUnrestricted,
            ),
            FirstRunCorePermissions,
        )
    }

    @Test
    fun `moves past granted permissions`() {
        assertEquals(
            AlarmPermission.ExactAlarm,
            nextFirstRunCorePermission(
                granted = setOf(AlarmPermission.Notifications),
                skipped = emptySet(),
            ),
        )
    }

    @Test
    fun `moves past skipped permissions`() {
        assertEquals(
            AlarmPermission.ExactAlarm,
            nextFirstRunCorePermission(
                granted = emptySet(),
                skipped = setOf(AlarmPermission.Notifications),
            ),
        )
    }

    @Test
    fun `skipping an earlier permission does not hide a later ungranted one`() {
        assertEquals(
            AlarmPermission.FullScreenIntent,
            nextFirstRunCorePermission(
                granted = setOf(AlarmPermission.ExactAlarm),
                skipped = setOf(AlarmPermission.Notifications),
            ),
        )
    }

    @Test
    fun `returns null when every core permission is granted or skipped`() {
        assertNull(
            nextFirstRunCorePermission(
                granted = setOf(AlarmPermission.Notifications, AlarmPermission.ExactAlarm),
                skipped = setOf(AlarmPermission.FullScreenIntent, AlarmPermission.BatteryUnrestricted),
            ),
        )
    }

    @Test
    fun `ignores non-core permissions in the granted set`() {
        assertEquals(
            AlarmPermission.Notifications,
            nextFirstRunCorePermission(
                granted = setOf(AlarmPermission.VendorAutoStart),
                skipped = emptySet(),
            ),
        )
    }
}
