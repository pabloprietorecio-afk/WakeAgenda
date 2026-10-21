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

    @Test
    fun describesPlaceFromOpenStreetMapData() {
        val t = PlaceInfoService.describeOsm("La Ingrata", "cafe", "spanish", "Avenida de Europa", "20", "Pozuelo de Alarcón", "")
        assertTrue(t == "La Ingrata es una cafetería de cocina española ubicada en Avenida de Europa 20, Pozuelo de Alarcón.")
        assertTrue(PlaceInfoService.describeOsm("X", "bar", "", "", "", "", "https://www.x.es/") == "X es un bar. Web: x.es.")
        assertTrue(PlaceInfoService.describeOsm("X", "unknown_type", "", "", "", "", "") == null)
    }

    @Test
    fun addsOpeningHoursAndFeatures() {
        assertTrue(PlaceInfoService.spanishHours("Mo-Fr 08:00-20:00; Sa off") == "L-V 08:00-20:00 · S cerrado")
        val t = PlaceInfoService.describeOsm("X", "restaurant", "", "", "", "", "", com.wakeagenda.app.weather.OsmExtras(openingHours = "Mo-Su 09:00-23:00", terrace = true, phone = "+34 910 000 000"))!!
        assertTrue(t.contains("Dispone de terraza.") && t.contains("Horario: L-D 09:00-23:00.") && t.contains("Teléfono: +34 910 000 000."))
    }
}
