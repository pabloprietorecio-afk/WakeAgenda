package com.wakeagenda.app.weather

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SunTimesTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun madridInSummerHasALongDay() {
        val (rise, set) = SunTimes.calculate(LocalDate.of(2026, 6, 21), 40.4168, -3.7038, madrid)
        assertNotNull(rise)
        assertNotNull(set)
        assertTrue("salida $rise", rise!!.isAfter(LocalTime.of(6, 30)) && rise.isBefore(LocalTime.of(7, 30)))
        assertTrue("puesta $set", set!!.isAfter(LocalTime.of(21, 0)) && set.isBefore(LocalTime.of(22, 0)))
    }

    @Test
    fun madridInWinterHasAShortDay() {
        val (rise, set) = SunTimes.calculate(LocalDate.of(2026, 12, 21), 40.4168, -3.7038, madrid)
        assertTrue("salida $rise", rise!!.isAfter(LocalTime.of(8, 15)) && rise.isBefore(LocalTime.of(9, 15)))
        assertTrue("puesta $set", set!!.isAfter(LocalTime.of(17, 30)) && set.isBefore(LocalTime.of(18, 30)))
    }

    @Test
    fun polarNightHasNoSunrise() {
        val (rise, set) = SunTimes.calculate(LocalDate.of(2026, 12, 21), 78.2, 15.6, ZoneId.of("Arctic/Longyearbyen"))
        assertNull(rise)
        assertNull(set)
    }
}
