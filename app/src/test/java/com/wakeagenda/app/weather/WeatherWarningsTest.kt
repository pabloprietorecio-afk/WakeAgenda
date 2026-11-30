package com.wakeagenda.app.weather

import com.wakeagenda.app.domain.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherWarningsTest {
    private val now = 1_000_000_000_000L
    private fun event(id: Long, hours: Long, code: Int?, location: String = "Pádel Pozuelo") =
        Event(id = id, title = "Pádel", startMillis = now + hours * 3_600_000, location = location, weatherCode = code)

    @Test fun `clasifica los codigos WMO que merecen aviso`() {
        assertEquals(SevereWeather.STORM, WeatherWarnings.classify(95))
        assertEquals(SevereWeather.HEAVY_RAIN, WeatherWarnings.classify(65))
        assertEquals(SevereWeather.SNOW, WeatherWarnings.classify(75))
        assertNull(WeatherWarnings.classify(61))
        assertNull(WeatherWarnings.classify(null))
    }

    @Test fun `solo avisa de eventos proximos, con lugar y una sola vez`() {
        val storm = event(1, 5, 95)
        val list = listOf(storm, event(2, 5, 0), event(3, 48, 95), event(4, 5, 95, location = ""), event(5, -1, 95))
        val pending = WeatherWarnings.pending(list, now, emptySet())
        assertEquals(listOf(1L), pending.map { it.first.id })
        val warned = setOf(WeatherWarnings.key(storm, SevereWeather.STORM))
        assertTrue(WeatherWarnings.pending(list, now, warned).isEmpty())
    }
}
