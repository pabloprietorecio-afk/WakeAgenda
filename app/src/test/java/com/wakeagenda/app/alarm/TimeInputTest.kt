package com.wakeagenda.app.alarm

import com.wakeagenda.app.ui.alarms.parseTimeInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeInputTest {

    @Test
    fun `hora y minutos validos`() {
        assertEquals(6 to 45, parseTimeInput("06", "45"))
        assertEquals(0 to 0, parseTimeInput("0", "0"))
        assertEquals(23 to 59, parseTimeInput("23", "59"))
    }

    @Test
    fun `minutos vacios cuentan como cero`() {
        assertEquals(7 to 0, parseTimeInput("7", ""))
    }

    @Test
    fun `fuera de rango o vacio no es valido`() {
        assertNull(parseTimeInput("24", "00"))
        assertNull(parseTimeInput("12", "60"))
        assertNull(parseTimeInput("", "30"))
        assertNull(parseTimeInput("ab", "30"))
    }
}
