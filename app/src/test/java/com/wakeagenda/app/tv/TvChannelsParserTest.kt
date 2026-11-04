package com.wakeagenda.app.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvChannelsParserTest {
    private val json = """
        {"license":{"source":"x","url":"y"},
         "countries":[{"name":"España","ambits":[
           {"name":"Generalistas","channels":[
             {"name":"La 1","web":"https://rtve.es/la1","options":[
                {"format":"m3u8","url":"https://a.example/la1.m3u8"},
                {"format":"youtube","url":"https://youtube.com/x"},
                {"format":"m3u8","url":"http://inseguro.example/la1.m3u8"},
                {"format":"m3u8","url":"https://b.example/la1.m3u8"}]},
             {"name":"Cuatro","options":[]}]},
           {"name":"Vacío","channels":[{"name":"Nada","options":[]}]}
         ]}]}
    """.trimIndent()

    @Test
    fun keepsOnlyHttpsM3u8AndSkipsChannelsWithoutStreams() {
        val ambits = TvChannelsParser.parse(json)
        assertEquals(1, ambits.size)
        assertEquals("Generalistas", ambits[0].name)
        assertEquals(1, ambits[0].channels.size)
        val la1 = ambits[0].channels[0]
        assertEquals("La 1", la1.name)
        assertEquals(listOf("https://a.example/la1.m3u8", "https://b.example/la1.m3u8"), la1.urls)
        assertEquals("https://rtve.es/la1", la1.web)
    }

    @Test
    fun emptyOrUnknownStructureGivesNoChannels() {
        assertTrue(TvChannelsParser.parse("{}").isEmpty())
    }

    @Test
    fun keepsExtaChannelsWithHttpsWebAsWebOnly() {
        val text = """
            {"countries":[{"name":"Spain","ambits":[{"name":"Generalistas","channels":[
              {"name":"FDF","web":"https://www.mitele.es/directo/fdf","options":[],"extra_info":["EXTA","GEO"]},
              {"name":"DMAX","web":"https://dmax.marca.com/en-directo","options":[],"extra_info":["NOEM"]},
              {"name":"Insegura","web":"http://x.example","options":[],"extra_info":["EXTA"]},
              {"name":"SinWeb","options":[],"extra_info":["EXTA"]}
            ]}]}]}
        """.trimIndent()
        val channels = TvChannelsParser.parse(text).single().channels
        assertEquals(listOf("FDF"), channels.map { it.name })
        assertTrue(channels[0].webOnly)
        assertEquals("https://www.mitele.es/directo/fdf", channels[0].web)
        assertTrue(channels[0].urls.isEmpty())
    }

    @Test
    fun internationalBlockComesAfterSpainAndIsMarked() {
        val json = """
            {"countries":[
              {"name":"Spain","ambits":[{"name":"Generalistas","channels":[{"name":"La 1","options":[{"format":"m3u8","url":"https://a.example/la1.m3u8"}]}]}]},
              {"name":"International","ambits":[{"name":"Int. Europa","channels":[
                {"name":"Euronews","options":[{"format":"m3u8","url":"https://b.example/euronews.m3u8"}]},
                {"name":"SoloYoutube","options":[{"format":"youtube","url":"https://youtube.com/x"}]}]}]}
            ]}
        """.trimIndent()
        val ambits = TvChannelsParser.parse(json)
        assertEquals(listOf("Generalistas", "Int. Europa"), ambits.map { it.name })
        assertEquals(listOf(false, true), ambits.map { it.international })
        // Solo los que tienen emisión m3u8 https.
        assertEquals(listOf("Euronews"), ambits[1].channels.map { it.name })
    }
}
