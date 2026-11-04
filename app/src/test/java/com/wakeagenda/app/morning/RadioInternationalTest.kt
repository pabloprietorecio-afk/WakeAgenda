package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioInternationalTest {
    @Test fun internationalStationsUseOnlyTheirOwnHttpsStreams() {
        val list = RadioInternationalData.stations
        assertTrue(list.size >= 40)
        assertTrue(list.all { st -> st.country == INTERNATIONAL && !st.directory && st.streams.isNotEmpty() && st.streams.all { it.startsWith("https://") } })
        assertEquals(list.size, list.map { it.name }.toSet().size)
        assertTrue(list.any { it.name == "Radio Exterior" })
    }

    @Test fun directoryKeepsOnlyWorkingHttpsStationsOnce() {
        val json = """
            [
              {"name":"Antena 1","url_resolved":"https://a.example/antena1.mp3","homepage":"https://antena1.pt","tags":"news,talk","lastcheckok":1},
              {"name":"Antena 1 ","url_resolved":"https://b.example/otra.mp3","tags":"","lastcheckok":1},
              {"name":"Insegura","url_resolved":"http://c.example/x.mp3","tags":"pop","lastcheckok":1},
              {"name":"Caída","url_resolved":"https://d.example/x.mp3","tags":"pop","lastcheckok":0},
              {"name":"RFM","url_resolved":"https://e.example/rfm.aac","tags":"pop,hits","lastcheckok":1}
            ]
        """.trimIndent()
        val stations = RadioDirectory.parse(json, "PT")
        assertEquals(listOf("Antena 1", "RFM"), stations.map { it.name })
        assertEquals(RadioKind.News, stations[0].kind)
        assertEquals(listOf("https://a.example/antena1.mp3"), stations[0].streams)
        assertFalse(stations[0].directory)
        assertEquals("PT", stations[0].country)
    }
}
