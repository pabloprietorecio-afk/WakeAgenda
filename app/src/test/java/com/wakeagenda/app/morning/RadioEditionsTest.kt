package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ediciones locales de las cadenas españolas (SER Madrid, SER Córdoba…). */
class RadioEditionsTest {
    private val spain = RadioStations.forCountry("ES")!!
    private fun station(name: String) = spain.first { it.name == name }

    @Test fun everyBrandMatchesAStationOfTheSpanishList() {
        RadioBrand.entries.forEach { brand ->
            val st = spain.firstOrNull { it.name == brand.stationName }
            assertTrue("Sin emisora para ${brand.name}", st != null)
            assertEquals(brand, RadioEditions.brandOf(st!!))
            assertTrue("${brand.name} sin ediciones", RadioEditions.editionsOf(st).isNotEmpty())
        }
        // Las emisoras sin desconexiones locales no tienen selector.
        assertNull(RadioEditions.brandOf(station("LOS40")))
    }

    @Test fun editionsOnlyUseHttpsAndHaveUniqueNames() {
        RadioBrand.entries.forEach { brand ->
            val editions = RadioEditionsData.forBrand(brand)
            assertTrue(editions.all { e -> e.streams.isNotEmpty() && e.streams.all { it.startsWith("https://") } })
            assertEquals("${brand.name}: nombres repetidos", editions.size, editions.map { it.name }.toSet().size)
        }
    }

    @Test fun madridAndCordobaHaveTheirOwnSer() {
        val ser = RadioEditions.editionsOf(station("Cadena SER"))
        val madrid = ser.first { it.name == "Madrid" }
        val cordoba = ser.first { it.name == "Córdoba" }
        assertTrue(madrid.streams.first() != cordoba.streams.first())
        assertEquals("Andalucía", cordoba.region)
    }

    @Test fun nearbyFindsTheEditionsOfYourCity() {
        val ser = RadioEditions.editionsOf(station("Cadena SER"))
        assertEquals(listOf("Córdoba"), RadioEditions.nearby(ser, "Cordoba").map { it.name })
        assertTrue(RadioEditions.nearby(ser, "Madrid").map { it.name }.containsAll(listOf("Madrid", "Madrid Norte", "Madrid Sur")))
        assertTrue(RadioEditions.nearby(ser, "Pozuelo de Alarcón").isEmpty())
        assertTrue(RadioEditions.nearby(ser, null).isEmpty())
    }

    @Test fun resolvedEditionPlaysOnlyItsOwnStreams() {
        val base = station("Cadena SER")
        val cordoba = RadioEditions.editionsOf(base).first { it.name == "Córdoba" }
        val st = RadioEditions.resolve(base, cordoba)
        assertEquals("Cadena SER · Córdoba", st.name)
        assertEquals(cordoba.streams, st.streams)
        assertFalse(st.directory)
        // Sin edición elegida, la de siempre.
        assertEquals(base, RadioEditions.resolve(base, null))
    }

    @Test fun searchMatchesCityOrRegionWithoutAccents() {
        val cope = RadioEditions.editionsOf(station("COPE"))
        assertTrue(cope.filter { RadioEditions.matches(it, "andalucia") }.any { it.name == "Sevilla" })
        assertTrue(cope.filter { RadioEditions.matches(it, "jaen") }.any { it.name == "Jaén" })
    }
}
