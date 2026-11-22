package com.wakeagenda.app.podcast

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastFeedParserTest {

    private val feed = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:content="http://purl.org/rss/1.0/modules/content/">
  <channel>
    <title>Historia de prueba</title>
    <itunes:image href="https://example.com/cover.jpg"/>
    <item>
      <title>Episodio 1: Roma</title>
      <guid isPermaLink="false">ep-1</guid>
      <pubDate>Mon, 16 Nov 2026 06:00:00 +0000</pubDate>
      <itunes:duration>1:02:03</itunes:duration>
      <description><![CDATA[<p>Hablamos de <b>Roma</b> &amp; sus emperadores.</p>]]></description>
      <enclosure url="https://example.com/ep1.mp3" length="123" type="audio/mpeg"/>
    </item>
    <item>
      <title>Episodio 2: Grecia</title>
      <pubDate>Wed, 18 Nov 2026 06:00:00 GMT</pubDate>
      <itunes:duration>2710</itunes:duration>
      <itunes:summary>Atenas y Esparta.</itunes:summary>
      <itunes:image href="https://example.com/ep2.jpg"/>
      <enclosure url="https://example.com/ep2.m4a" type="audio/x-m4a"/>
    </item>
    <item>
      <title>Solo texto, sin audio</title>
      <pubDate>Thu, 19 Nov 2026 06:00:00 GMT</pubDate>
    </item>
  </channel>
</rss>"""

    @Test fun `lee los episodios con audio, del mas nuevo al mas antiguo`() {
        val episodes = PodcastFeedParser.parse(feed)
        assertEquals(listOf("Episodio 2: Grecia", "Episodio 1: Roma"), episodes.map { it.title })
        val roma = episodes[1]
        assertEquals("https://example.com/ep1.mp3", roma.audioUrl)
        assertEquals("ep-1", roma.guid)
        assertEquals(3723, roma.durationSeconds)
        assertEquals("Hablamos de Roma & sus emperadores.", roma.description)
        // Sin imagen propia: la del programa.
        assertEquals("https://example.com/cover.jpg", roma.imageUrl)
        val grecia = episodes[0]
        assertEquals(2710, grecia.durationSeconds)
        assertEquals("Atenas y Esparta.", grecia.description)
        assertEquals("https://example.com/ep2.jpg", grecia.imageUrl)
        assertTrue(grecia.publishedMillis!! > roma.publishedMillis!!)
    }

    @Test fun `duraciones y fechas`() {
        assertEquals(2710, PodcastFeedParser.parseDuration("45:10"))
        assertEquals(3600, PodcastFeedParser.parseDuration("3600"))
        assertNull(PodcastFeedParser.parseDuration(""))
        assertTrue(PodcastFeedParser.parseDate("Tue, 17 Nov 2026 08:30:00 PST") != null)
        assertTrue(PodcastFeedParser.parseDate("2026-11-17T08:30:00+01:00") != null)
        assertNull(PodcastFeedParser.parseDate("ayer"))
    }

    @Test fun `tienda de los destacados segun idioma y pais`() {
        assertEquals("es", PodcastService.storefront(AppLanguage.ES, "ES"))
        assertEquals("mx", PodcastService.storefront(AppLanguage.ES, "MX"))
        // Vive en Francia con la app en español: los destacados en español.
        assertEquals("es", PodcastService.storefront(AppLanguage.ES, "FR"))
        assertEquals("at", PodcastService.storefront(AppLanguage.DE, "AT"))
        assertEquals("gb", PodcastService.storefront(AppLanguage.EN, null))
        assertEquals("jp", PodcastService.storefront(AppLanguage.JA, "ES"))
    }

    @Test fun `http pasa a https`() {
        assertEquals("https://a.com/x.mp3", PodcastUrls.secure("http://a.com/x.mp3"))
        assertEquals("https://a.com/x.mp3", PodcastUrls.secure("https://a.com/x.mp3"))
    }
}
