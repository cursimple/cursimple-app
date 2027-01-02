package com.x500x.cursimple.app.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private val USER_DATE: LocalDate = LocalDate.of(2026, 9, 1)
private val PLUGIN_DATE: LocalDate = LocalDate.of(2026, 2, 23)

class ResolveCanonicalTermStartTest {
    @Test
    fun `new school evidence replaces an old automatic date`() {
        assertEquals(USER_DATE, resolveCanonicalTermStart(false, PLUGIN_DATE, USER_DATE))
    }

    @Test
    fun `stale automatic date without fresh evidence returns to unset`() {
        assertNull(resolveCanonicalTermStart(false, PLUGIN_DATE, null, LocalDate.of(2026, 12, 1)))
        assertNull(resolveCanonicalTermStart(false, null, PLUGIN_DATE, LocalDate.of(2026, 12, 1)))
        assertEquals(PLUGIN_DATE, resolveCanonicalTermStart(true, PLUGIN_DATE, null, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun `a first-time user inherits the date the plugin brought`() {
        val resolved = resolveCanonicalTermStart(
            userDecided = false,
            termStart = null,
            pluginTermStart = PLUGIN_DATE,
        )

        assertEquals(PLUGIN_DATE, resolved)
    }

    @Test
    fun `the user's own date wins over the plugin's`() {
        val resolved = resolveCanonicalTermStart(
            userDecided = true,
            termStart = USER_DATE,
            pluginTermStart = PLUGIN_DATE,
        )

        assertEquals(USER_DATE, resolved)
    }

    @Test
    fun `clearing the date on purpose keeps it cleared across syncs`() {
        val resolved = resolveCanonicalTermStart(
            userDecided = true,
            termStart = null,
            pluginTermStart = PLUGIN_DATE,
        )

        assertNull(resolved)
    }

    @Test
    fun `an existing date is kept when the plugin brings none`() {
        val resolved = resolveCanonicalTermStart(
            userDecided = false,
            termStart = USER_DATE,
            pluginTermStart = null,
        )

        assertEquals(USER_DATE, resolved)
    }

    @Test
    fun `nothing anywhere stays empty`() {
        assertNull(resolveCanonicalTermStart(userDecided = false, termStart = null, pluginTermStart = null))
    }
}

class SuggestedTermStartDateTest {
    @Test
    fun `china chooses february after new year and september during summer break`() {
        val zone = ZoneId.of("Asia/Shanghai")
        assertEquals(
            LocalDate.of(2027, 2, 15),
            suggestedTermStartDate(LocalDate.of(2026, 12, 29), zone, Locale.SIMPLIFIED_CHINESE),
        )
        assertEquals(
            LocalDate.of(2026, 9, 1),
            suggestedTermStartDate(LocalDate.of(2026, 7, 20), zone, Locale.SIMPLIFIED_CHINESE),
        )
    }

    @Test
    fun `europe defaults to september after winter and january after autumn`() {
        val zone = ZoneId.of("Europe/Berlin")
        assertEquals(
            LocalDate.of(2026, 9, 1),
            suggestedTermStartDate(LocalDate.of(2026, 3, 1), zone, Locale.GERMANY),
        )
        assertEquals(
            LocalDate.of(2027, 1, 15),
            suggestedTermStartDate(LocalDate.of(2026, 11, 1), zone, Locale.GERMANY),
        )
    }

    @Test
    fun `southern hemisphere uses the local academic year rhythm`() {
        assertEquals(
            LocalDate.of(2027, 2, 1),
            suggestedTermStartDate(LocalDate.of(2026, 11, 1), ZoneId.of("Australia/Sydney"), Locale.ENGLISH),
        )
    }
}

class IsTermStartFromPluginTest {
    @Test
    fun `a date the user never set is labelled as coming from the plugin`() {
        assertTrue(isTermStartFromPlugin(userDecided = false, termStart = PLUGIN_DATE))
    }

    @Test
    fun `a date the user set is not labelled`() {
        assertFalse(isTermStartFromPlugin(userDecided = true, termStart = USER_DATE))
    }

    @Test
    fun `no date means nothing to label`() {
        assertFalse(isTermStartFromPlugin(userDecided = false, termStart = null))
    }
}
