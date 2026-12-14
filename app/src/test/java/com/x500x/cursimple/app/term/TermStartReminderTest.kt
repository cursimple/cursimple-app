package com.x500x.cursimple.app.term

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TermStartReminderTest {
    @Test fun importWaitsUntilTheTimetableIsVisible() {
        for (missing in listOf(false, true)) {
            assertFalse(shouldPromptForTermStart(false, true, missing, false, false, false))
            assertTrue(shouldPromptForTermStart(true, true, missing, false, true, false))
            assertTrue(shouldPromptForTermStart(true, true, missing, false, false, true))
        }
    }

    @Test fun laterSuppressesAutomaticReopeningButTheToolbarStillWorks() {
        assertTrue(shouldPromptForTermStart(true, false, true, false, false, false))
        assertFalse(shouldPromptForTermStart(true, false, true, false, false, true))
        assertTrue(shouldPromptForTermStart(true, false, true, true, false, true))
        assertFalse(shouldPromptForTermStart(true, false, false, true, false, true))
    }

    @Test fun completingTheGuideAloneDoesNotCountAsAnImport() {
        assertFalse(shouldPromptForTermStart(true, false, true, false, true, false))
        assertFalse(shouldPromptForTermStart(true, false, false, false, false, false))
    }
}
