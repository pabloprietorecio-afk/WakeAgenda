package com.wakeagenda.app.weather

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeekForecastParserTest {
    private val current = CurrentDetail(code = 2, tempC = 13, feelsC = 12, humidity = 70, windKmh = 14, isDay = true)

    private fun day(code: Int = 2, max: Int = 19, min: Int = 8, rain: Int = 10, wind: Int = 20, uv: Int = 4) =
        DayForecast(LocalDate.of(2026, 10, 22), code, max, min, rain, 0.0, wind, uv, null, null)

    @Test
    fun noAdviceForAnOrdinaryDay() {
        assertNull(WeekForecastParser.adviceFor(day(), current))
    }

    @Test
    fun adviceFollowsTheForecast() {
        assertTrue(WeekForecastParser.adviceFor(day(code = 61, rain = 80), current)!!.contains("paraguas"))
        assertTrue(WeekForecastParser.adviceFor(day(code = 95), current)!!.contains("tormenta"))
        assertTrue(WeekForecastParser.adviceFor(day(max = 34), current)!!.contains("calor"))
    }
}
