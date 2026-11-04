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

    @Test
    fun los40FamilyHasItsOwnOfficialStreams() {
        val spain = RadioStations.forCountry("ES")!!
        val names = listOf("LOS40", "LOS40 Classic", "LOS40 Dance", "LOS40 Urban")
        names.forEach { name ->
            val station = spain.singleOrNull { it.name == name }
            assertTrue("Falta $name", station != null)
            assertTrue("$name sin emisión oficial", station!!.streams.isNotEmpty())
            assertTrue(station.streams.all { it.startsWith("https://") })
        }
        // Cada una con su propia emisión: «LOS40» no puede compartir dirección con «LOS40 Classic».
        val all = names.flatMap { n -> spain.first { it.name == n }.streams }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun vaughanRadioIsInTheSpanishList() {
        val vaughan = RadioStations.forCountry("ES")!!.singleOrNull { it.name == "Vaughan Radio" }
        assertTrue("Falta Vaughan Radio", vaughan != null)
        assertTrue(vaughan!!.streams.isNotEmpty() && vaughan.streams.all { it.startsWith("https://") })
    }

    @Test
    fun spainIncludesTheExtraStationsWithHttpsStreams() {
        val spain = RadioStations.forCountry("ES")!!
        listOf("Radio 5 (RNE)", "Onda Madrid", "Canal Sur Radio", "Loca FM Techno", "Babyradio Nanas", "Valencia CF Radio").forEach { name ->
            assertTrue("Falta $name", spain.any { it.name == name })
        }
        assertTrue(RadioStationsExtra.spain.all { st -> st.streams.isNotEmpty() && st.streams.all { it.startsWith("https://") } })
        // Los canales de una familia no se buscan en el directorio (podría sonar otro canal).
        assertTrue(spain.filter { it.name.startsWith("Loca FM ") }.none { it.directory })
    }

    @Test
    fun stationNamesMatchOnlyTheSameStation() {
        assertTrue(sameStationName("LOS40", "Los 40"))
        assertTrue(sameStationName("Radio Clásica", "radio clasica"))
        assertTrue(!sameStationName("LOS40 Classic", "LOS40"))
        assertTrue(!sameStationName("LOS40 Dance", "LOS40"))
    }
}
