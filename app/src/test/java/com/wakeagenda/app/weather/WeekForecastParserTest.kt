package com.wakeagenda.app.weather

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekForecastParserTest {

    private fun sample(): JSONObject {
        val times = (0 until 48).map { h -> "\\"2026-10-22T%02d:00\\"".format(h % 24).replace("2026-10-22", if (h < 24) "2026-10-22" else "2026-10-23") }
        val temps = (0 until 48).map { 10 + it % 12 }
        val codes = (0 until 48).map { if (it in 30..40) 61 else 1 }
        val rain = (0 until 48).map { if (it in 30..40) 70 else 5 }
        val isDay = (0 until 48).map { if (it % 24 in 8..19) 1 else 0 }
        return JSONObject(
            """{
              "current":{"time":"2026-10-22T09:15","temperature_2m":13.4,"apparent_temperature":11.8,"relative_humidity_2m":72,"weather_code":2,"wind_speed_10m":14.2,"is_day":1},
              "hourly":{"time":[${times.joinToString(",")}],"temperature_2m":$temps,"weather_code":$codes,"precipitation_probability":$rain,"is_day":$isDay},
              "daily":{"time":["2026-10-22","2026-10-23"],"weather_code":[2,61],"temperature_2m_max":[19.6,17.2],"temperature_2m_min":[8.1,9.9],
                "precipitation_probability_max":[10,80],"precipitation_sum":[0.0,6.4],"wind_speed_10m_max":[20.0,38.5],"uv_index_max":[4.2,2.0],
                "sunrise":["2026-10-22T08:05","2026-10-23T08:06"],"sunset":["2026-10-22T18:55","2026-10-23T18:54"]}
            }""",
        )
    }

    @Test
    fun parsesCurrentDaysAndHours() {
        val w = WeekForecastParser.parse(sample())
        assertEquals(13, w.current.tempC)
        assertEquals(12, w.current.feelsC)
        assertEquals(72, w.current.humidity)
        assertEquals(14, w.current.windKmh)
        assertEquals(2, w.days.size)
        assertEquals(20, w.days[0].maxC)
        assertEquals(8, w.days[0].minC)
        assertEquals(80, w.days[1].rainPct)
        assertEquals(6.4, w.days[1].rainMm, 0.001)
        assertEquals(8, w.days[0].sunrise?.hour)
        // Las horas empiezan en la hora en curso (09:00) y avanzan de 2 en 2.
        assertEquals(9, w.hours.first().time.hour)
        assertEquals(11, w.hours[1].time.hour)
        assertEquals(12, w.hours.size)
    }

    @Test
    fun adviceFollowsTheForecast() {
        val w = WeekForecastParser.parse(sample())
        assertNull(WeekForecastParser.adviceFor(w.days[0], w.current))
        assertTrue(WeekForecastParser.adviceFor(w.days[1], w.current)!!.contains("paraguas"))
    }
}
