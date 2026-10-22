package com.wakeagenda.app.alarm

import com.wakeagenda.app.ui.alarms.formatRemaining
import org.junit.Assert.assertEquals
import org.junit.Test

class RemainingTextTest {
    @Test
    fun formatsMinutesHoursAndDays() {
        assertEquals("25 min", formatRemaining(25))
        assertEquals("7 h 2 min", formatRemaining(7 * 60 + 2))
        assertEquals("23 h 59 min", formatRemaining(24 * 60 - 1))
        assertEquals("1 día", formatRemaining(24 * 60))
        assertEquals("1 día y 6 horas", formatRemaining(30 * 60 + 20))
        assertEquals("1 día y 1 hora", formatRemaining(25 * 60))
        assertEquals("2 días y 3 horas", formatRemaining(51 * 60))
    }
}
