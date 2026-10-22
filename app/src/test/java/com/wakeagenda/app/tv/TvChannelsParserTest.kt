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
}
