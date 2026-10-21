package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSoundPlayerTest {

    @Test
    fun `sin rampa suena al volumen final desde el principio`() {
        assertEquals(0.8f, AlarmSoundPlayer.rampVolume(0L, 0L, 0.8f), 0.0001f)
    }

    @Test
    fun `la rampa empieza baja y termina en el volumen elegido`() {
        val start = AlarmSoundPlayer.rampVolume(0L, 30_000L, 1f)
        val end = AlarmSoundPlayer.rampVolume(30_000L, 30_000L, 1f)
        assertEquals(0.15f, start, 0.0001f)
        assertEquals(1f, end, 0.0001f)
    }

    @Test
    fun `la rampa sube de forma continua`() {
        var previous = 0f
        for (t in 0L..30_000L step 3_000L) {
            val v = AlarmSoundPlayer.rampVolume(t, 30_000L, 0.9f)
            assertTrue("el volumen no debe bajar en t=$t", v >= previous)
            previous = v
        }
    }

    @Test
    fun `nunca supera el volumen final`() {
        assertEquals(0.5f, AlarmSoundPlayer.rampVolume(99_999L, 30_000L, 0.5f), 0.0001f)
    }
}
