package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioLibraryTest {
    private val ser = RadioStation("Cadena SER", "Información", "https://cadenaser.com/")
    private val intl = RadioStation("RFI", "Internacional", "https://rfi.fr/", country = INTERNATIONAL)

    @Test
    fun stationIdsRoundTrip() {
        assertEquals("Cadena SER", RadioLibrary.stationName(RadioLibrary.stationId(ser)))
    }

    @Test
    fun foldersAndEmptyIdsAreNotStations() {
        assertNull(RadioLibrary.stationName(RadioLibrary.ROOT_ID))
        assertNull(RadioLibrary.stationName(RadioLibrary.FAVORITES_ID))
        assertNull(RadioLibrary.stationName("radio:"))
    }

    @Test
    fun pagesSliceTheList() {
        val items = (1..10).toList()
        assertEquals(listOf(1, 2, 3, 4), RadioLibrary.page(items, 0, 4))
        assertEquals(listOf(5, 6, 7, 8), RadioLibrary.page(items, 1, 4))
        assertEquals(listOf(9, 10), RadioLibrary.page(items, 2, 4))
        assertTrue(RadioLibrary.page(items, 3, 4).isEmpty())
    }

    @Test
    fun withoutValidPagingTheWholeListIsReturned() {
        val items = listOf(1, 2, 3)
        assertEquals(items, RadioLibrary.page(items, 0, Int.MAX_VALUE))
        assertEquals(items, RadioLibrary.page(items, -1, 5))
        assertEquals(items, RadioLibrary.page(items, 0, 0))
    }

    @Test
    fun internationalStationsNeedPremium() {
        assertTrue(RadioLibrary.isAllowed(ser, premium = false))
        assertFalse(RadioLibrary.isAllowed(intl, premium = false))
        assertTrue(RadioLibrary.isAllowed(intl, premium = true))
    }
}
