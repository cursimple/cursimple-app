package com.x500x.cursimple.core.kernel.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ChineseCalendarSignalsTest {

    @Test fun solarTermDatesMatchOfficialBeijingCalendarFor2025To2027() {
        assertEquals(SolarTerm.StartOfSpring, ChineseCalendarSignals.solarTermOn(LocalDate.of(2025, 2, 3)))
        assertEquals(SolarTerm.PureBrightness, ChineseCalendarSignals.solarTermOn(LocalDate.of(2025, 4, 4)))
        assertEquals(SolarTerm.SummerSolstice, ChineseCalendarSignals.solarTermOn(LocalDate.of(2025, 6, 21)))
        assertEquals(SolarTerm.AutumnEquinox, ChineseCalendarSignals.solarTermOn(LocalDate.of(2025, 9, 23)))
        assertEquals(SolarTerm.WinterSolstice, ChineseCalendarSignals.solarTermOn(LocalDate.of(2025, 12, 21)))

        assertEquals(SolarTerm.StartOfSpring, ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 2, 4)))
        assertEquals(SolarTerm.PureBrightness, ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 4, 5)))
        assertEquals(SolarTerm.StartOfWinter, ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 11, 7)))
        assertEquals(SolarTerm.MajorSnow, ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 12, 7)))
        assertEquals(SolarTerm.WinterSolstice, ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 12, 22)))

        assertEquals(SolarTerm.SpringEquinox, ChineseCalendarSignals.solarTermOn(LocalDate.of(2027, 3, 21)))
        assertEquals(SolarTerm.StartOfSummer, ChineseCalendarSignals.solarTermOn(LocalDate.of(2027, 5, 6)))
        assertNull(ChineseCalendarSignals.solarTermOn(LocalDate.of(2026, 12, 11)))
    }

    @Test fun lunarAndSolarFestivalsResolveAccurately() {
        // 2025 lunar festivals (leap month 6 year)
        assertEquals(CalendarFestival.SpringFestival, ChineseCalendarSignals.festivalOn(LocalDate.of(2025, 1, 29)))
        assertEquals(CalendarFestival.LanternFestival, ChineseCalendarSignals.festivalOn(LocalDate.of(2025, 2, 12)))
        assertEquals(CalendarFestival.DragonBoat, ChineseCalendarSignals.festivalOn(LocalDate.of(2025, 5, 31)))
        assertEquals(CalendarFestival.MidAutumn, ChineseCalendarSignals.festivalOn(LocalDate.of(2025, 10, 6)))
        assertEquals(CalendarFestival.SpringFestivalEve, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 2, 16)))

        // 2026 lunar & solar festivals
        assertEquals(CalendarFestival.Laba, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 1, 26)))
        assertEquals(CalendarFestival.SpringFestival, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 2, 17)))
        assertEquals(CalendarFestival.LanternFestival, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 3, 3)))
        assertEquals(CalendarFestival.Qingming, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 4, 5)))
        assertEquals(CalendarFestival.DragonBoat, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 6, 19)))
        assertEquals(CalendarFestival.Qixi, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 8, 19)))
        assertEquals(CalendarFestival.TeachersDay, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 9, 10)))
        assertEquals(CalendarFestival.MidAutumn, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 9, 25)))
        assertEquals(CalendarFestival.NationalDay, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 10, 1)))
        assertEquals(CalendarFestival.DoubleNinth, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 10, 18)))
        assertEquals(CalendarFestival.Christmas, ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 12, 25)))
        assertNull(ChineseCalendarSignals.festivalOn(LocalDate.of(2026, 12, 11)))
    }
}
