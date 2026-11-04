package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Test fun labels() {
        assertEquals("15 min", SleepTimer.label(15))
        assertEquals("1 h", SleepTimer.label(60))
        assertEquals("1 h 30 min", SleepTimer.label(90))
        assertEquals("8 h", SleepTimer.label(480))
    }

    @Test fun minutesLeftRoundsUpAndIsZeroWithoutTimer() {
        val now = 1_000_000L
        assertEquals(0, SleepTimer.minutesLeft(0L, now))
        assertEquals(0, SleepTimer.minutesLeft(now - 1, now))
        assertEquals(1, SleepTimer.minutesLeft(now + 10_000, now))
        assertEquals(30, SleepTimer.minutesLeft(now + 30 * 60_000L, now))
        assertEquals(31, SleepTimer.minutesLeft(now + 30 * 60_000L + 1, now))
    }

    @Test fun presetsFitTheCustomRange() {
        assertTrue(SleepTimer.PRESETS.all { it in SleepTimer.RANGE })
        // La bajada de volumen cabe en la duración más corta.
        assertTrue(SleepTimer.FADE_MILLIS < SleepTimer.RANGE.first * 60_000L)
    }
}
