package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Emisoras por país (España, Francia, Alemania e Italia) y su descripción en los cinco idiomas. */
class RadioStationsTest {

    @After fun reset() = LanguageManager.overrideForTests(null)

    private val countries = listOf("ES", "FR", "DE", "IT")

    @Test
    fun eachSupportedCountryHasItsOwnStations() {
        countries.forEach { code ->
            val list = RadioStations.forCountry(code)
            assertTrue("$code sin emisoras", !list.isNullOrEmpty())
            // La emisión se busca en el directorio de ese país, no en el de España.
            assertTrue(list!!.all { it.country == code })
            assertEquals("$code: nombres repetidos", list.size, list.map { it.name }.toSet().size)
        }
        assertEquals(RadioStations.forCountry("fr"), RadioStations.forCountry("FR"))
        assertNull(RadioStations.forCountry("PT"))
        assertNull(RadioStations.forCountry(null))
    }

    @Test
    fun everyLanguageDescribesEveryStation() {
        AppLanguage.entries.forEach { language ->
            LanguageManager.overrideForTests(language)
            countries.forEach { code ->
                RadioStations.forCountry(code)!!.forEach {
                    assertTrue("${it.name} sin descripción en $language", it.tagline.isNotBlank() && it.search.isNotBlank())
                }
            }
        }
    }
}
