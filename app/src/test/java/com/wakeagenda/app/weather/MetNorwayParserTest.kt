package com.wakeagenda.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MetNorwayParserTest {
    private val utc = ZoneId.of("UTC")

    private val json = """
        {"properties":{"timeseries":[
          {"time":"2026-10-22T10:00:00Z","data":{
            "instant":{"details":{"air_temperature":15.0,"relative_humidity":60.0,"wind_speed":5.0,"ultraviolet_index_clear_sky":3.0}},
            "next_1_hours":{"summary":{"symbol_code":"partlycloudy_day"},"details":{"precipitation_amount":0.0,"probability_of_precipitation":10.0}},
            "next_6_hours":{"summary":{"symbol_code":"rain"},"details":{"precipitation_amount":2.0}}}},
          {"time":"2026-10-22T11:00:00Z","data":{
            "instant":{"details":{"air_temperature":17.0,"relative_humidity":55.0,"wind_speed":2.0}},
            "next_1_hours":{"summary":{"symbol_code":"lightrain"},"details":{"precipitation_amount":0.4,"probability_of_precipitation":70.0}}}},
          {"time":"2026-10-23T06:00:00Z","data":{
            "instant":{"details":{"air_temperature":9.0,"relative_humidity":80.0,"wind_speed":1.0}},
            "next_6_hours":{"summary":{"symbol_code":"cloudy"},"details":{"precipitation_amount":0.0,"probability_of_precipitation":20.0}}}},
          {"time":"2026-10-23T12:00:00Z","data":{"instant":{"details":{"air_temperature":14.0}}}}
        ]}}
    """.trimIndent()

    @Test
    fun parsesHoursAndSkipsThePointWithoutPeriods() {
        val data = MetNorwayParser.parse(json, utc, 40.4, -3.7)
        assertNotNull(data)
        assertEquals(3, data!!.hours.size)
        assertEquals(1, data.hours[0].stepHours)
        assertEquals(6, data.hours[2].stepHours)
        assertEquals(18.0, data.hours[0].windKmh, 0.01)
        assertEquals(70, data.hours[1].rainPct)
        assertEquals(LocalDateTime.of(2026, 10, 22, 10, 0), data.hours[0].time)
    }

    @Test
    fun nowComesFromTheFirstPoint() {
        val data = MetNorwayParser.parse(json, utc, 40.4, -3.7)!!
        assertEquals(2, data.now.code)
        assertEquals(15.0, data.now.tempC, 0.01)
        assertEquals(MetNorway.SOURCE, data.source)
    }

    @Test
    fun aDayIsSummarisedFromItsHours() {
        val data = MetNorwayParser.parse(json, utc, 40.4, -3.7)!!
        val day = data.day(LocalDate.of(2026, 10, 22))!!
        assertEquals(17, day.maxC)
        assertEquals(15, day.minC)
        assertEquals(70, day.rainPct)
        assertEquals(0.4, day.rainMm, 0.001)
        assertEquals(61, day.code)
    }

    @Test
    fun symbolsMapToWmoCodes() {
        assertEquals(0, MetNorwayParser.symbolToWmo("clearsky_day"))
        assertEquals(1, MetNorwayParser.symbolToWmo("fair_night"))
        assertEquals(2, MetNorwayParser.symbolToWmo("partlycloudy_night"))
        assertEquals(3, MetNorwayParser.symbolToWmo("cloudy"))
        assertEquals(45, MetNorwayParser.symbolToWmo("fog"))
        assertEquals(61, MetNorwayParser.symbolToWmo("lightrain"))
        assertEquals(65, MetNorwayParser.symbolToWmo("heavyrain"))
        assertEquals(81, MetNorwayParser.symbolToWmo("rainshowers_day"))
        assertEquals(95, MetNorwayParser.symbolToWmo("rainandthunder"))
        assertEquals(71, MetNorwayParser.symbolToWmo("lightsnow"))
        assertEquals(75, MetNorwayParser.symbolToWmo("heavysnow"))
        assertEquals(67, MetNorwayParser.symbolToWmo("sleet"))
    }

    @Test
    fun weekForecastKeepsOnlyHourlyPointsFromNow() {
        val data = MetNorwayParser.parse(json, utc, 40.4, -3.7)!!
        val week = data.toWeekForecast(LocalDateTime.of(2026, 10, 22, 10, 30), hourStep = 1)!!
        assertEquals(1, week.hours.count { it.time.hour == 11 })
        assertTrue(week.hours.none { it.time.dayOfMonth == 23 })
        assertEquals(2, week.days.size)
    }
}
