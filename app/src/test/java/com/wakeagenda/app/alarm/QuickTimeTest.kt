package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class QuickTimeTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun at(h: Int, m: Int, s: Int) = ZonedDateTime.of(2026, 11, 1, h, m, s, 0, zone)

    @Test fun `redondea al minuto mas cercano`() {
        assertEquals(at(10, 5, 0), QuickTime.alarmTime(at(10, 0, 10), 5))
        assertEquals(at(10, 6, 0), QuickTime.alarmTime(at(10, 0, 40), 5))
    }

    @Test fun `nunca queda en el pasado`() {
        val now = at(10, 0, 5)
        assertTrue(QuickTime.alarmTime(now, 1).isAfter(now))
    }

    @Test fun `cruza la medianoche`() {
        val t = QuickTime.alarmTime(at(23, 50, 0), 30)
        assertEquals(0, t.hour); assertEquals(20, t.minute); assertEquals(2, t.dayOfMonth)
    }

    @Test fun `total de minutos limitado`() {
        assertEquals(1, QuickTime.totalMinutes(0, 0))
        assertEquals(90, QuickTime.totalMinutes(1, 30))
        assertEquals(QuickTime.MAX_MINUTES, QuickTime.totalMinutes(99, 0))
    }

    @Test fun `describe y reloj`() {
        assertEquals("45 min", QuickTime.describe(45))
        assertEquals("2 h", QuickTime.describe(120))
        assertEquals("1 h 30 min", QuickTime.describe(90))
        assertEquals("01:05", QuickTime.clock(65_000))
        assertEquals("1:00:00", QuickTime.clock(3_600_000))
        assertEquals("00:00", QuickTime.clock(-5))
    }
}

class TimerAlarmIdTest {
    @Test fun `el temporizador no se confunde con un evento ni con una alarma`() {
        assertTrue(AlarmConstants.isTimerAlarm(AlarmConstants.TIMER_ALARM_ID))
        assertTrue(!AlarmConstants.isEventAlarm(AlarmConstants.TIMER_ALARM_ID))
        assertTrue(AlarmConstants.isEventAlarm(AlarmConstants.eventAlarmId(5)))
        assertTrue(!AlarmConstants.isTimerAlarm(AlarmConstants.eventAlarmId(5)))
        assertTrue(!AlarmConstants.isTimerAlarm(7))
        // El código de petición del aviso cabe en un Int.
        assertTrue(AlarmConstants.TIMER_ALARM_ID <= Int.MAX_VALUE)
    }
}
