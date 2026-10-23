package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class MorningTextTest {

    @Test
    fun summaryMatchesTheExpectedWording() {
        val text = MorningText.summary("Madrid", 61, 14, "Reunión", LocalTime.of(9, 0))
        assertEquals("Hoy te espera un día lluvioso en Madrid (14°C). Tu primer evento es a las 09:00: Reunión.", text)
    }

    @Test
    fun summaryWithoutWeatherOrEventsStillReads() {
        assertNull(MorningText.weatherLine("Madrid", null, null))
        assertEquals("Hoy no tienes más eventos en tu agenda.", MorningText.summary(null, null, null, null, null))
    }

    @Test
    fun phraseChangesEveryDayAndDoesNotRepeatInsideACycle() {
        val start = LocalDate.of(2026, 10, 21)
        assertNotEquals(MorningText.phraseFor(start), MorningText.phraseFor(start.plusDays(1)))
        val week = (0L..6L).map { MorningText.phraseFor(start.plusDays(it)) }
        assertEquals(7, week.toSet().size)
        assertTrue(MorningText.phraseCount >= 30)
    }

    @Test
    fun greetingUsesNameWhenPresent() {
        assertEquals("¡Buenos días, Pablo!", MorningText.greeting(" Pablo ", 7))
        assertEquals("¡Buenos días!", MorningText.greeting("", 7))
    }

    @Test
    fun greetingFollowsTheTimeOfDay() {
        assertEquals("¡Buenos días!", MorningText.greeting("", 5))
        assertEquals("¡Buenos días!", MorningText.greeting("", 12))
        assertEquals("¡Buenas tardes!", MorningText.greeting("", 13))
        assertEquals("¡Buenas tardes, Ana!", MorningText.greeting("Ana", 20))
        assertEquals("¡Buenas noches!", MorningText.greeting("", 21))
        assertEquals("¡Buenas noches!", MorningText.greeting("", 3))
    }

    @Test
    fun parsesRssItemsIgnoringChannelTitle() {
        val xml = """<?xml version="1.0"?><rss><channel><title>Canal</title>
            <item><title>Uno</title></item><item><title> Dos </title></item><item><title>Tres</title></item>
            </channel></rss>""".toByteArray()
        assertEquals(listOf("Uno", "Dos"), NewsService.parseHeadlines(xml, 2))
    }

    @Test
    fun onlySpainHasFeeds() {
        assertTrue(NewsService.feedsFor("ES")!!.isNotEmpty())
        assertNull(NewsService.feedsFor("FR"))
    }

    @Test
    fun morningWindowIsFiveToEleven() {
        org.junit.Assert.assertFalse(MorningText.isMorningWindow(4, 59))
        org.junit.Assert.assertTrue(MorningText.isMorningWindow(5, 0))
        org.junit.Assert.assertTrue(MorningText.isMorningWindow(8, 30))
        org.junit.Assert.assertTrue(MorningText.isMorningWindow(11, 0))
        org.junit.Assert.assertFalse(MorningText.isMorningWindow(11, 1))
        org.junit.Assert.assertFalse(MorningText.isMorningWindow(23, 0))
    }

    @Test
    fun parsesLinksAndIgnoresNonHttp() {
        val xml = """<rss><channel><title>Canal</title>
            <item><title>Uno</title><link>https://ejemplo.es/uno</link></item>
            <item><title>Dos</title><link>javascript:alert(1)</link></item>
            <item><title>Tres</title></item></channel></rss>""".toByteArray()
        val items = NewsService.parseItems(xml, 5)
        assertEquals("https://ejemplo.es/uno", items[0].url)
        assertEquals(null, items[1].url)
        assertEquals(null, items[2].url)
        assertEquals(listOf("Uno", "Dos", "Tres"), items.map { it.text })
    }
}
