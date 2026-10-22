package com.wakeagenda.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WeatherApiParserTest {
    private val json = """
        {"location":{"tz_id":"Europe/Madrid"},
         "current":{"temp_c":14.0,"feelslike_c":12.5,"humidity":70,"wind_kph":11.0,"is_day":1,"condition":{"code":1003}},
         "forecast":{"forecastday":[{"hour":[
           {"time":"2026-10-22 14:00","temp_c":18.0,"is_day":1,"condition":{"code":1183},"chance_of_rain":80,"chance_of_snow":0,"precip_mm":1.2,"wind_kph":20.0,"humidity":65,"uv":4.0},
           {"time":"2026-10-22 15:00","temp_c":19.0,"is_day":1,"condition":{"code":1000},"chance_of_rain":5,"chance_of_snow":0,"precip_mm":0.0,"wind_kph":15.0,"humidity":60,"uv":5.0}
         ]}]}}
    """.trimIndent()

    @Test
    fun parsesCurrentAndHours() {
        val data = WeatherApiParser.parse(json, ZoneId.of("Europe/Madrid"), 40.4, -3.7)
        assertNotNull(data)
        assertEquals(2, data!!.hours.size)
        assertEquals(2, data.now.code)
        assertEquals(12.5, data.now.feelsC, 0.01)
        assertEquals(LocalDateTime.of(2026, 10, 22, 14, 0), data.hours[0].time)
        assertEquals(61, data.hours[0].code)
        assertEquals(80, data.hours[0].rainPct)
        assertEquals(WeatherApiCom.SOURCE, data.source)
    }

    @Test
    fun conditionCodesMapToWmo() {
        assertEquals(0, WeatherApiParser.conditionToWmo(1000))
        assertEquals(3, WeatherApiParser.conditionToWmo(1009))
        assertEquals(45, WeatherApiParser.conditionToWmo(1135))
        assertEquals(63, WeatherApiParser.conditionToWmo(1189))
        assertEquals(75, WeatherApiParser.conditionToWmo(1225))
        assertEquals(95, WeatherApiParser.conditionToWmo(1276))
    }
}
