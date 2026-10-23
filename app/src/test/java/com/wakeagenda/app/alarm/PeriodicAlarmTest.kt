package com.wakeagenda.app.alarm

import com.wakeagenda.app.data.local.toDomain
import com.wakeagenda.app.data.local.toEntity
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PeriodicAlarmTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, zone)

    private fun alarm(unit: EventRepeat, every: Int, start: LocalDate, until: LocalDate? = null) = Alarm(
        hour = 7, minute = 30, repeatMode = RepeatMode.EVERY,
        dateEpochDay = start.toEpochDay(), repeatUnit = unit, repeatEvery = every, repeatUntilEpochDay = until?.toEpochDay(),
    )

    @Test
    fun firstRingIsOnTheStartDayIfStillAhead() {
        val a = alarm(EventRepeat.DAILY, 3, LocalDate.of(2026, 10, 20))
        assertEquals(at(10, 20, 7, 30), NextAlarmCalculator.next(a, at(10, 20, 6)))
    }

    @Test
    fun everyThreeDaysSkipsTheDaysInBetween() {
        val a = alarm(EventRepeat.DAILY, 3, LocalDate.of(2026, 10, 20))
        assertEquals(at(10, 23, 7, 30), NextAlarmCalculator.next(a, at(10, 20, 8)))
        assertEquals(at(10, 26, 7, 30), NextAlarmCalculator.next(a, at(10, 23, 7, 30)))
    }

    @Test
    fun everyTwoWeeks() {
        val a = alarm(EventRepeat.WEEKLY, 2, LocalDate.of(2026, 10, 20))
        assertEquals(at(11, 3, 7, 30), NextAlarmCalculator.next(a, at(10, 21, 0)))
    }

    @Test
    fun monthlyOnThe31stFallsOnLastDayOfShortMonths() {
        val a = alarm(EventRepeat.MONTHLY, 1, LocalDate.of(2026, 1, 31))
        assertEquals(at(2, 28, 7, 30), NextAlarmCalculator.next(a, at(2, 1, 0)))
        assertEquals(at(3, 31, 7, 30), NextAlarmCalculator.next(a, at(3, 1, 0)))
    }

    @Test
    fun startingInThePastStillFindsTheNextOccurrence() {
        val a = alarm(EventRepeat.DAILY, 5, LocalDate.of(2026, 1, 1))
        // Desde el 1 de enero cada 5 días: el 20 de octubre es el día 292 desde el inicio (no múltiplo de 5); el siguiente, el 295 → 23 de octubre.
        assertEquals(at(10, 23, 7, 30), NextAlarmCalculator.next(a, at(10, 20, 0)))
    }

    @Test
    fun endDateStopsTheAlarm() {
        val a = alarm(EventRepeat.DAILY, 1, LocalDate.of(2026, 10, 20), until = LocalDate.of(2026, 10, 22))
        assertEquals(at(10, 22, 7, 30), NextAlarmCalculator.next(a, at(10, 21, 8)))
        assertNull(NextAlarmCalculator.next(a, at(10, 22, 8)))
    }

    @Test
    fun periodicSettingsSurviveStorage() {
        val a = alarm(EventRepeat.MONTHLY, 2, LocalDate.of(2026, 10, 20), until = LocalDate.of(2027, 1, 1))
        val back = a.toEntity().toDomain()
        assertEquals(RepeatMode.EVERY, back.repeatMode)
        assertEquals(EventRepeat.MONTHLY, back.repeatUnit)
        assertEquals(2, back.repeatEvery)
        assertEquals(a.repeatUntilEpochDay, back.repeatUntilEpochDay)
        assertEquals(a.dateEpochDay, back.dateEpochDay)
    }
}
