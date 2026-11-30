package com.wakeagenda.app.weather

import com.wakeagenda.app.domain.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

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

    private val t0 = LocalDateTime.of(2026, 11, 30, 12, 0)
    private fun hour(h: Long, code: Int) = HourSample(t0.plusHours(h), 10.0, code, 0, 0.0, 0.0, 50, 0.0, true)

    @Test fun `avisa de la zona si el mal tiempo esta en el punto del usuario`() {
        val alert = WeatherWarnings.areaAlert(
            mapOf(WeatherWarnings.AreaSpot.HOME to listOf(hour(1, 0), hour(3, 65))), t0,
        )!!
        assertEquals(SevereWeather.HEAVY_RAIN, alert.severe)
        assertTrue(alert.atHome)
        assertEquals(t0.plusHours(3), alert.time)
    }

    @Test fun `avisa de mal tiempo cercano aunque en casa no llueva`() {
        val alert = WeatherWarnings.areaAlert(
            mapOf(
                WeatherWarnings.AreaSpot.HOME to listOf(hour(2, 1)),
                WeatherWarnings.AreaSpot.EAST to listOf(hour(4, 95)),
            ), t0,
        )!!
        assertEquals(SevereWeather.STORM, alert.severe)
        assertTrue(!alert.atHome)
    }

    @Test fun `en casa manda sobre lo cercano y se ignora lo lejano en el tiempo`() {
        val both = WeatherWarnings.areaAlert(
            mapOf(
                WeatherWarnings.AreaSpot.HOME to listOf(hour(2, 65)),
                WeatherWarnings.AreaSpot.NORTH to listOf(hour(2, 95)),
            ), t0,
        )!!
        assertTrue(both.atHome)
        assertEquals(SevereWeather.HEAVY_RAIN, both.severe)
        assertNull(WeatherWarnings.areaAlert(mapOf(WeatherWarnings.AreaSpot.EAST to listOf(hour(20, 95), hour(-3, 95))), t0))
    }

    @Test fun `los puntos de la zona estan a unos 20 km`() {
        val points = WeatherWarnings.areaPoints(40.44, -3.81)
        assertEquals(5, points.size)
        val east = points.getValue(WeatherWarnings.AreaSpot.EAST)
        assertEquals(20.0, AreaTowns.distanceKm(40.44, -3.81, east.first, east.second), 0.5)
        val north = points.getValue(WeatherWarnings.AreaSpot.NORTH)
        assertEquals(20.0, AreaTowns.distanceKm(40.44, -3.81, north.first, north.second), 0.5)
    }
}
