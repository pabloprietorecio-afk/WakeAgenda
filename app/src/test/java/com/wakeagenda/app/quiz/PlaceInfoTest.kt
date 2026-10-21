package com.wakeagenda.app.quiz

import com.wakeagenda.app.weather.PlaceInfoService
import com.wakeagenda.app.weather.PlaceKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceInfoTest {
    @Test
    fun matchesArticleTitleToPlaceName() {
        assertTrue(PlaceInfoService.namesMatch("Bosque Metropolitano - Avenida Talgo", "Bosque Metropolitano de Madrid"))
        assertTrue(PlaceInfoService.namesMatch("Museo del Prado", "Museo Nacional del Prado"))
        assertFalse(PlaceInfoService.namesMatch("Parque Norte", "Parque del Oeste"))
        assertFalse(PlaceInfoService.namesMatch("Parque", "Parque del Oeste"))
        assertFalse(PlaceInfoService.namesMatch("Sky Sushi", "Pozuelo de Alarcón"))
    }

    @Test
    fun everyKindHasGenericText() {
        PlaceKind.entries.forEach { assertTrue(PlaceInfoService.generic(it).isNotBlank()) }
    }
}
