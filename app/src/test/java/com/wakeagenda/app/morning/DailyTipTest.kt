package com.wakeagenda.app.morning

import com.wakeagenda.app.ui.home.DailyTip
import com.wakeagenda.app.weather.PlaceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyTipTest {
    private val monday = LocalDate.of(2026, 10, 19)

    @Test
    fun sevenConsecutiveDaysGiveSevenDifferentKinds() {
        val kinds = (0L..6L).map { DailyTip.kindFor(monday.plusDays(it)) }
        assertEquals(7, kinds.toSet().size)
    }

    @Test
    fun sameDateGivesSameSuggestionAndShiftChangesIt() {
        assertEquals(DailyTip.kindFor(monday), DailyTip.kindFor(monday))
        assertEquals(PlaceKind.CAFE, DailyTip.kindFor(monday))
        assertNotEquals(DailyTip.kindFor(monday), DailyTip.kindFor(monday, shift = 1))
    }

    @Test
    fun pickIndexStaysInRange() {
        repeat(30) { d -> assertTrue(DailyTip.pickIndex(monday.plusDays(d.toLong()), d, 5) in 0..4) }
        assertEquals(0, DailyTip.pickIndex(monday, 0, 0))
    }

    @Test
    fun distanceIsReadable() {
        assertEquals("a 450 m", DailyTip.distanceText(450))
        assertEquals("a 1,2 km", DailyTip.distanceText(1234))
    }
}
