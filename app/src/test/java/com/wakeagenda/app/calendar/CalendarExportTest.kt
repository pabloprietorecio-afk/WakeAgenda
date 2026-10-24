package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.EventRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CalendarExportTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun linksSurviveAFormatParseRoundTrip() {
        val links = listOf(CalendarLink(3, 101, "0000abcd"), CalendarLink(7, 202, "ffff0001"))
        assertEquals(links, CalendarExport.parseLinks(CalendarExport.formatLinks(links)))
    }

    @Test
    fun emptyOrBrokenLinkTextGivesNoLinks() {
        assertTrue(CalendarExport.parseLinks("").isEmpty())
        assertEquals(listOf(CalendarLink(1, 2, "ab")), CalendarExport.parseLinks("basura,1:2:ab,x:y:z,1:2"))
    }

    @Test
    fun fingerprintIgnoresSurroundingSpacesAndNulls() {
        val a = CalendarExport.fingerprint("  Dentista ", 1000L, null, "  ")
        val b = CalendarExport.fingerprint("Dentista", 1000L, "", "")
        assertEquals(a, b)
        assertEquals(8, a.length)
    }

    @Test
    fun fingerprintChangesWithAnySharedField() {
        val base = CalendarExport.fingerprint("A", 1000L, "Casa", "nota")
        assertNotEquals(base, CalendarExport.fingerprint("B", 1000L, "Casa", "nota"))
        assertNotEquals(base, CalendarExport.fingerprint("A", 2000L, "Casa", "nota"))
        assertNotEquals(base, CalendarExport.fingerprint("A", 1000L, "Oficina", "nota"))
        assertNotEquals(base, CalendarExport.fingerprint("A", 1000L, "Casa", "otra"))
    }

    @Test
    fun nothingToDoWhenBothSidesMatch() {
        assertEquals(SyncAction.NONE, CalendarExport.decide(stored = "old", device = "same", app = "same"))
    }

    @Test
    fun onlyTheAppChangedPushesToTheDevice() {
        assertEquals(SyncAction.PUSH, CalendarExport.decide(stored = "s", device = "s", app = "new"))
    }

    @Test
    fun onlyTheDeviceChangedPullsIntoTheApp() {
        assertEquals(SyncAction.PULL, CalendarExport.decide(stored = "s", device = "new", app = "s"))
    }

    @Test
    fun whenBothChangedTheDeviceWins() {
        assertEquals(SyncAction.PULL, CalendarExport.decide(stored = "s", device = "d", app = "a"))
    }

    @Test
    fun nonRepeatingEventsHaveNoRule() {
        assertNull(CalendarExport.rrule(EventRepeat.NONE, 1, null, madrid))
    }

    @Test
    fun repeatRulesCarryFrequencyAndInterval() {
        assertEquals("FREQ=DAILY;INTERVAL=1", CalendarExport.rrule(EventRepeat.DAILY, 1, null, madrid))
        assertEquals("FREQ=WEEKLY;INTERVAL=2", CalendarExport.rrule(EventRepeat.WEEKLY, 2, null, madrid))
        assertEquals("FREQ=MONTHLY;INTERVAL=3", CalendarExport.rrule(EventRepeat.MONTHLY, 3, null, madrid))
        assertEquals("FREQ=YEARLY;INTERVAL=1", CalendarExport.rrule(EventRepeat.YEARLY, 0, null, madrid))
    }

    @Test
    fun untilIsTheLastSecondOfTheLastDayInUtc() {
        // 15 de junio de 2026 en Madrid (UTC+2): el día acaba a las 21:59:59 UTC.
        val day = LocalDate.of(2026, 6, 15).toEpochDay()
        assertEquals("FREQ=DAILY;INTERVAL=1;UNTIL=20260615T215959Z", CalendarExport.rrule(EventRepeat.DAILY, 1, day, madrid))
    }
}
