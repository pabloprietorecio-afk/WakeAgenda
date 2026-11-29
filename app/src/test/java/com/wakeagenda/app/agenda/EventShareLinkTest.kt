package com.wakeagenda.app.agenda

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventShareLinkTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min).atZone(madrid).toInstant().toEpochMilli()

    @Test
    fun roundTripKeepsEverythingIncludingAccentsAndEmoji() {
        val shared = EventShareLink.Shared(
            title = "Cena en casa de Ánxela 🎉",
            startMillis = at(2026, 12, 18, 21),
            endMillis = at(2026, 12, 18, 23, 30),
            description = "Trae postre.\nLínea 2: «comillas» & ampersand",
            location = "Calle Mayor 1, Madrid",
            rrule = "FREQ=YEARLY;INTERVAL=1",
            category = EventCategory.FAMILY,
            timeZone = "Atlantic/Canary",
            uid = "a1b2c3d4e5f6a7b8c9d0",
        )
        val back = EventShareLink.decode(EventShareLink.encode(shared))
        assertEquals(shared, back)
    }

    @Test
    fun urlIsSafeToPasteAnywhere() {
        val url = EventShareLink.url(EventShareLink.Shared("Médico", at(2026, 12, 1, 9), at(2026, 12, 1, 10)))
        assertTrue(url.startsWith("https://pabloprietorecio-afk.github.io/e/#"))
        val payload = url.substringAfter('#')
        assertTrue(payload.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun invalidOrTamperedLinksAreRejected() {
        assertNull(EventShareLink.decode(null))
        assertNull(EventShareLink.decode(""))
        assertNull(EventShareLink.decode("%%%"))
        assertNull(EventShareLink.decode("eyJ2Ijo5OSwidCI6IngiLCJzIjoxfQ")) // {"v":99,...}: versión futura
        // Sin título no hay evento.
        val noTitle = EventShareLink.encode(EventShareLink.Shared(" ", at(2026, 12, 1, 9), at(2026, 12, 1, 10)))
        assertNull(EventShareLink.decode(noTitle))
    }

    @Test
    fun badEndAndUnknownCategoryAreFixed() {
        val raw = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"v":1,"t":"X","s":2000,"e":1000,"c":"NOPE","z":"Mars/Base","r":"rm -rf"}""".toByteArray())
        val s = EventShareLink.decode(raw)
        assertNotNull(s)
        assertEquals(2000L, s!!.endMillis)
        assertEquals(EventCategory.PERSONAL, s.category)
        assertNull(s.timeZone)
        assertNull(s.rrule)
    }

    @Test
    fun onlyOurHostAndPathAreAccepted() {
        assertEquals("abc", EventShareLink.payloadOf("https", "pabloprietorecio-afk.github.io", "/e/", "abc", null))
        assertEquals("q", EventShareLink.payloadOf("https", "pabloprietorecio-afk.github.io", "/e/", null, "q"))
        assertNull(EventShareLink.payloadOf("https", "evil.example.com", "/e/", "abc", null))
        assertNull(EventShareLink.payloadOf("http", "pabloprietorecio-afk.github.io", "/e/", "abc", null))
        assertNull(EventShareLink.payloadOf("https", "pabloprietorecio-afk.github.io", "/elsewhere", "abc", null))
    }

    @Test
    fun aSeriesIsSharedFromItsFirstDateWithItsRule() {
        val first = at(2026, 1, 5, 18)
        val occurrence = at(2026, 12, 7, 18)
        val event = Event(
            title = "Clase de inglés",
            startMillis = occurrence,
            endMillis = occurrence + 3_600_000L,
            repeat = EventRepeat.WEEKLY,
            repeatEvery = 1,
            seriesStartMillis = first,
            category = EventCategory.STUDIES,
        )
        val shared = EventShareLink.fromEvent(event, madrid)
        assertEquals(first, shared.startMillis)
        assertEquals(first + 3_600_000L, shared.endMillis)
        assertEquals("FREQ=WEEKLY;INTERVAL=1", shared.rrule)
    }

    @Test
    fun theSameEventKeepsItsIdSoUpdatesFindTheCopy() {
        val first = EventShareLink.decode(EventShareLink.encode(EventShareLink.Shared("Cena", at(2026, 12, 18, 21), at(2026, 12, 18, 23), uid = "abcdEFGH1234")))
        val moved = EventShareLink.decode(EventShareLink.encode(EventShareLink.Shared("Cena (nueva hora)", at(2026, 12, 18, 22), at(2026, 12, 19, 0), uid = "abcdEFGH1234")))
        assertEquals(first!!.uid, moved!!.uid)
    }

    @Test
    fun aTamperedIdIsIgnored() {
        val raw = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"v":1,"t":"X","s":2000,"e":3000,"u":"../../etc"}""".toByteArray())
        assertNull(EventShareLink.decode(raw)!!.uid)
    }
}
