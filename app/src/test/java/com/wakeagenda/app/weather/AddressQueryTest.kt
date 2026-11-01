package com.wakeagenda.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Separación de lo escrito en calle, número y localidad, y variantes de búsqueda. */
class AddressQueryTest {

    @Test
    fun streetNumberAndCity() {
        val p = AddressQueries.parse("Nogal 8, Córdoba")
        assertEquals("Nogal", p.street)
        assertEquals("8", p.number)
        assertEquals("Córdoba", p.locality)
        assertFalse(p.hasStreetType)
        assertEquals("nogal", p.keyWord)
    }

    @Test
    fun postcodeBetweenIsNotTheNumberNorTheCity() {
        val p = AddressQueries.parse("Calle el Nogal 8, 14006, Córdoba")
        assertEquals("Calle el Nogal", p.street)
        assertEquals("8", p.number)
        assertEquals("Córdoba", p.locality)
        assertTrue(p.hasStreetType)
    }

    @Test
    fun numberInItsOwnPartAndLetters() {
        assertEquals("5", AddressQueries.parse("Calle Mayor, 5, Madrid").number)
        assertEquals("5B", AddressQueries.parse("Calle Mayor 5B, Madrid").number)
        assertEquals("Calle Mayor", AddressQueries.parse("Calle Mayor 5B, Madrid").street)
    }

    @Test
    fun noCityNoNumber() {
        val p = AddressQueries.parse("Gran Vía")
        assertEquals("Gran Vía", p.street)
        assertEquals("", p.number)
        assertEquals("", p.locality)
    }

    @Test
    fun variantsAddStreetTypeOnlyWhenMissing() {
        assertEquals(listOf("Nogal 8, Córdoba", "Calle Nogal 8 Córdoba"), AddressQueries.variants("Nogal 8, Córdoba"))
        assertEquals(listOf("Avenida de América 3, Madrid"), AddressQueries.variants("Avenida de América 3, Madrid"))
    }
}
