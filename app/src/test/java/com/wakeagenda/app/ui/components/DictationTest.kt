package com.wakeagenda.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {
    @Test fun emptyFieldTakesCapitalisedText() = assertEquals("Comida con Agus", appendDictated("", "comida con Agus"))

    @Test fun existingTextGetsASpace() = assertEquals("Comida con Agus confirmar la reserva", appendDictated("Comida con Agus ", "confirmar la reserva"))

    @Test fun silenceChangesNothing() = assertEquals("Hola", appendDictated("Hola", "   "))
}
