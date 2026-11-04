package com.wakeagenda.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTest {
    @Test fun emptyFieldTakesCapitalisedText() = assertEquals("Comida con Agus", appendDictated("", "comida con Agus"))

    @Test fun existingTextGetsASpace() = assertEquals("Comida con Agus confirmar la reserva", appendDictated("Comida con Agus ", "confirmar la reserva"))

    @Test fun silenceChangesNothing() = assertEquals("Hola", appendDictated("Hola", "   "))

    // El micro ahora sustituye lo escrito: lo dictado es el texto nuevo, con la primera letra en mayúscula.
    @Test fun dictationReplacesWithCapitalisedText() = assertEquals("Cena en casa de Ana", dictatedText("  cena en casa de Ana "))
}
