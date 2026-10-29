package com.wakeagenda.app.domain

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class EventSearchTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val future = System.currentTimeMillis() + 10 * 86_400_000L
    private val cena = Event(id = 1, title = "Cena Iñaki", startMillis = future, location = "Madrid", description = "Restaurante japonés")
    private val vuelo = Event(id = 2, title = "Flight to Tenerife (I2 1585)", startMillis = future + 1000, category = EventCategory.TRAVEL)

    @Test fun blankQueryMatchesEverything() {
        assertTrue(EventListing.matches(cena, ""))
        assertTrue(EventListing.matches(cena, "   "))
    }

    @Test fun ignoresCaseAndAccents() {
        assertTrue(EventListing.matches(cena, "INAKI"))
        assertTrue(EventListing.matches(cena, "japones"))
        assertTrue(EventListing.matches(cena, "iñaki"))
    }

    @Test fun allWordsMustAppearAnywhereInTheEvent() {
        assertTrue(EventListing.matches(cena, "cena madrid"))
        assertTrue(EventListing.matches(cena, "madrid cena"))
        assertFalse(EventListing.matches(cena, "cena sevilla"))
        assertTrue(EventListing.matches(vuelo, "tenerife 1585"))
    }

    @Test fun searchesTheCategoryNameToo() {
        assertTrue(EventListing.matches(vuelo, "viajes"))
    }

    @Test fun listingFiltersAsTheQueryGrows() {
        val all = listOf(cena, vuelo)
        val now = System.currentTimeMillis()
        assertEquals(listOf(1L, 2L), EventListing.build(all, now, zone, query = "").map { it.id })
        assertEquals(listOf(1L), EventListing.build(all, now, zone, query = "ce").map { it.id })
        assertEquals(listOf(2L), EventListing.build(all, now, zone, query = "tene").map { it.id })
        assertEquals(emptyList<Long>(), EventListing.build(all, now, zone, query = "zzz").map { it.id })
    }
}
