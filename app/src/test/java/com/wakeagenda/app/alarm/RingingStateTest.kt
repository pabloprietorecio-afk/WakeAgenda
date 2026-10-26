package com.wakeagenda.app.alarm

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El estado compartido de la alarma que suena: una alarma nueva debe poder tomar el control de la anterior. */
class RingingStateTest {

    @After fun reset() = RingingState.set(null)

    @Test
    fun eachNewAlarmStartsANewSession() {
        RingingState.set(null)
        val before = RingingState.session.value
        RingingState.set(1L)
        assertEquals(before + 1, RingingState.session.value)
        // Otra alarma llega con la primera aún abierta (reto a medias o resumen): también es una sesión nueva.
        RingingState.set(2L)
        assertEquals(before + 2, RingingState.session.value)
        assertEquals(2L, RingingState.alarmId.value)
    }

    @Test
    fun stoppingTheAlarmDoesNotStartASession() {
        RingingState.set(5L)
        val during = RingingState.session.value
        RingingState.set(null)
        assertEquals(during, RingingState.session.value)
        assertNull(RingingState.alarmId.value)
    }

    @Test
    fun aNewAlarmIsNotBornMuted() {
        RingingState.set(1L)
        RingingState.setMuted(true)
        assertTrue(RingingState.muted.value)
        RingingState.set(2L)
        assertFalse("la alarma nueva debe sonar aunque la anterior estuviera en silencio", RingingState.muted.value)
    }

    @Test
    fun alarmScreenStaysRegisteredAfterTheAlarmStopsRinging() {
        RingingState.setScreenAlarm(5L)
        RingingState.set(null)
        assertEquals(5L, RingingState.screenAlarmId.value)
        RingingState.setScreenAlarm(null)
        assertNull(RingingState.screenAlarmId.value)
    }
}
