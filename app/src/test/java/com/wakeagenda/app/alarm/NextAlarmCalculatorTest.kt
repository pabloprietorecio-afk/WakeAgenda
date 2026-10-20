package com.wakeagenda.app.alarm

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class NextAlarmCalculatorTest {

    private val zone = ZoneId.of("Europe/Madrid")

    // 20/10/2026 es martes.
    private fun at(day: Int, hour: Int, minute: Int) = ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone)

    @Test
    fun onceAlarmLaterTodayFiresToday() {
        val next = NextAlarmCalculator.next(Alarm(hour = 7, minute = 0), at(20, 6, 0))
        assertEquals(at(20, 7, 0), next)
    }

    @Test
    fun onceAlarmAtExactCurrentMinuteFiresTomorrow() {
        val next = NextAlarmCalculator.next(Alarm(hour = 7, minute = 0), at(20, 7, 0))
        assertEquals(at(21, 7, 0), next)
    }

    @Test
    fun weekdaysAlarmSkipsWeekend() {
        val alarm = Alarm(hour = 7, minute = 0, repeatMode = RepeatMode.WEEKDAYS)
        val fridayAfterAlarm = at(23, 8, 0)
        val next = NextAlarmCalculator.next(alarm, fridayAfterAlarm)!!
        assertEquals(DayOfWeek.MONDAY, next.dayOfWeek)
        assertEquals(at(26, 7, 0), next)
    }

    @Test
    fun weekendsAlarmFromTuesdayFiresSaturday() {
        val alarm = Alarm(hour = 9, minute = 30, repeatMode = RepeatMode.WEEKENDS)
        assertEquals(at(24, 9, 30), NextAlarmCalculator.next(alarm, at(20, 12, 0)))
    }

    @Test
    fun customDaysAreRespected() {
        val mask = DaysMask.bitFor(DayOfWeek.WEDNESDAY) or DaysMask.bitFor(DayOfWeek.SUNDAY)
        val alarm = Alarm(hour = 6, minute = 15, repeatMode = RepeatMode.CUSTOM, customDaysMask = mask)
        assertEquals(at(21, 6, 15), NextAlarmCalculator.next(alarm, at(20, 12, 0)))
    }

    @Test
    fun customWithoutDaysHasNoNextTrigger() {
        val alarm = Alarm(hour = 6, minute = 0, repeatMode = RepeatMode.CUSTOM, customDaysMask = 0)
        assertNull(NextAlarmCalculator.next(alarm, at(20, 12, 0)))
    }

    @Test
    fun fixedDateInFutureFiresThatDay() {
        val alarm = Alarm(hour = 7, minute = 0, dateEpochDay = java.time.LocalDate.of(2026, 10, 25).toEpochDay())
        assertEquals(at(25, 7, 0), NextAlarmCalculator.next(alarm, at(20, 12, 0)))
    }

    @Test
    fun fixedDateTodayLaterFiresToday() {
        val alarm = Alarm(hour = 21, minute = 30, dateEpochDay = java.time.LocalDate.of(2026, 10, 20).toEpochDay())
        assertEquals(at(20, 21, 30), NextAlarmCalculator.next(alarm, at(20, 21, 0)))
    }

    @Test
    fun fixedDateInPastHasNoNextTrigger() {
        val alarm = Alarm(hour = 20, minute = 25, dateEpochDay = java.time.LocalDate.of(2026, 10, 20).toEpochDay())
        assertNull(NextAlarmCalculator.next(alarm, at(20, 21, 23)))
    }
}
