package com.x500x.cursimple.app.reminder

import org.junit.Assert.*
import org.junit.Test

class ReminderGuardRegistrationTest {
    @Test fun maintenanceDoesNotShiftTheNextInspectionOrReplayMissedTicks() {
        val interval = ReminderWatchdogAlarm.INTERVAL_MILLIS
        assertEquals(100 + interval, nextGuardDeadline(0, 100))
        assertEquals(100 + interval, nextGuardDeadline(100 + interval, 2_000))
        assertEquals(100 + interval, nextGuardDeadline(100, 103))
        assertEquals(100 + 5 * interval, nextGuardDeadline(100, 105 + 4 * interval))
        assertEquals(100 + interval, nextGuardDeadline(20 * interval, 100))
    }

    @Test fun onlySuccessfulRecentRoutineRepairsMayBeShared() {
        assertFalse(canReuseGuardRepair(null, 1, "guard_job"))
        assertTrue(canReuseGuardRepair(100, 100, "foreground_guard"))
        assertTrue(canReuseGuardRepair(100, 60_099, "watchdog"))
        assertFalse(canReuseGuardRepair(100, 60_100, "watchdog"))
        assertFalse(canReuseGuardRepair(100, 99, "app_background"))
        assertFalse(canReuseGuardRepair(100, 101, "deferred_recovery"))
        assertFalse(canReuseGuardRepair(100, 101, "restart"))
    }

    @Test fun expiredOrPreRebootDeadlinesCannotMasqueradeAsScheduledAlarms() {
        assertFalse(guardRegistrationFresh(0, 100, 900))
        assertFalse(guardRegistrationFresh(100, 100, 900))
        assertFalse(guardRegistrationFresh(99, 100, 900))
        assertFalse(guardRegistrationFresh(10001, 100, 900))
        assertTrue(guardRegistrationFresh(1000, 100, 900))
    }
}
