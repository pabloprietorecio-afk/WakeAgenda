package com.wakeagenda.app.podcast

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastCountriesTest {

    @Test
    fun flagsAreBuiltFromRegionalLetters() {
        assertEquals("🇪🇸", PodcastCountries.flag("es"))
        assertEquals("🇮🇹", PodcastCountries.flag("IT"))
        assertEquals("🇩🇪", PodcastCountries.flag("de"))
        assertEquals("🌍", PodcastCountries.flag("xyz"))
    }

    @Test
    fun namesFollowTheAppLanguageNotTheCountry() {
        assertEquals("Italia", PodcastCountries.name("it", Locale("es")))
        assertEquals("Alemania", PodcastCountries.name("de", Locale("es")))
        assertEquals("Germany", PodcastCountries.name("de", Locale.ENGLISH))
    }

    @Test
    fun quickListStartsWithHomeAndKeepsOrderWhenPickingAQuickCountry() {
        val list = PodcastCountries.quickList("es", "it")
        assertEquals("es", list.first())
        assertTrue("it" in list)
        assertEquals(list, PodcastCountries.quickList("es", "es"))
        assertEquals(list.distinct(), list)
    }

    @Test
    fun quickListShowsACountryPickedFromTheFullListSecond() {
        val list = PodcastCountries.quickList("es", "pl")
        assertEquals(listOf("es", "pl"), list.take(2))
    }

    @Test
    fun homeCountryOutsideTheQuickListGoesFirst() {
        assertEquals("cl", PodcastCountries.quickList("cl", "cl").first())
    }

    @Test
    fun catalogueHasNoDuplicatesAndKnowsItsCountries() {
        assertEquals(PodcastCountries.all.distinct(), PodcastCountries.all)
        assertTrue(PodcastCountries.isKnown("ES"))
        assertTrue(PodcastCountries.isKnown("jp"))
        assertFalse(PodcastCountries.isKnown("zz"))
        assertFalse(PodcastCountries.isKnown(null))
    }

    @Test
    fun downloadFileNamesKeepTheAudioExtension() {
        val mp3 = PodcastFiles.fileName("https://example.com/show/ep1.mp3?utm=x")
        assertTrue(mp3.startsWith("ep_") && mp3.endsWith(".mp3"))
        assertTrue(PodcastFiles.fileName("https://example.com/ep2.M4A").endsWith(".m4a"))
        assertTrue(PodcastFiles.fileName("https://example.com/stream/12345").endsWith(".mp3"))
        // Dos episodios distintos, dos archivos distintos.
        assertTrue(PodcastFiles.fileName("https://a.com/1.mp3") != PodcastFiles.fileName("https://a.com/2.mp3"))
    }

    @Test
    fun sizesAreShortAndReadable() {
        assertEquals("48 MB", PodcastFiles.sizeText(48L * 1_048_576, decimalComma = true))
        assertEquals("1,5 MB", PodcastFiles.sizeText(1_572_864L, decimalComma = true))
        assertEquals("1.2 GB", PodcastFiles.sizeText((1.2 * 1024 * 1_048_576).toLong(), decimalComma = false))
    }
}
