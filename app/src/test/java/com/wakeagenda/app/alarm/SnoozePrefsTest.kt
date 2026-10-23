package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Test

class SnoozePrefsTest {
    @Test
    fun snoozeMinutesStayBetweenOneAndThirty() {
        assertEquals(1, SnoozePrefs.clamp(0))
        assertEquals(1, SnoozePrefs.clamp(-5))
        assertEquals(7, SnoozePrefs.clamp(7))
        assertEquals(30, SnoozePrefs.clamp(31))
        assertEquals(3, AlarmConstants.SNOOZE_MINUTES)
    }
}
