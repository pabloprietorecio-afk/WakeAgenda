package com.wakeagenda.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaTownsTest {
    // Centro de la isla que devuelve el Geocoder para «Tenerife»: laderas del Teide, unos 2.500 m de altitud.
    private val tenerifeLat = 28.2916
    private val tenerifeLon = -16.6291

    private val santaCruz = AreaTowns.Candidate("Santa Cruz de Tenerife", 28.4636, -16.2518)
    private val orotava = AreaTowns.Candidate("La Orotava", 28.3906, -16.5236)

    @Test
    fun tenerifeUsesItsCapitalEvenIfAnotherTownIsCloser() {
        val index = AreaTowns.pick(tenerifeLat, tenerifeLon, "Santa Cruz de Tenerife", listOf(orotava, santaCruz))
        assertEquals(1, index)
    }

    @Test
    fun withoutTheSameNameTheNearestTownIsUsed() {
        val laguna = AreaTowns.Candidate("San Cristóbal de La Laguna", 28.4874, -16.3159)
        val index = AreaTowns.pick(tenerifeLat, tenerifeLon, "Canarias", listOf(santaCruz, laguna, orotava))
        assertEquals(2, index)
    }

    @Test
    fun aTownOnAnotherIslandIsNotUsed() {
        // La Gomera: la capital de su provincia está en Tenerife, a más de 100 km.
        assertNull(AreaTowns.pick(28.1033, -17.2193, "Santa Cruz de Tenerife", listOf(santaCruz)))
    }

    @Test
    fun grandCanaryUsesLasPalmas() {
        val lasPalmas = AreaTowns.Candidate("Las Palmas de Gran Canaria", 28.1235, -15.4363)
        assertEquals(0, AreaTowns.pick(27.9202, -15.5474, "Las Palmas", listOf(lasPalmas)))
    }

    @Test
    fun noCandidatesGivesNull() {
        assertNull(AreaTowns.pick(tenerifeLat, tenerifeLon, "Santa Cruz de Tenerife", emptyList()))
    }

    @Test
    fun namesAreComparedWithoutCaseOrAccents() {
        assertTrue(AreaTowns.sameName("Cádiz", "cadiz"))
        assertTrue(AreaTowns.sameName(" Santa Cruz de Tenerife", "SANTA CRUZ DE TENERIFE"))
        assertFalse(AreaTowns.sameName("Tenerife", "La Orotava"))
    }

    @Test
    fun portalNumbersAreNotNames() {
        assertTrue(AreaTowns.isName("Tenerife"))
        assertFalse(AreaTowns.isName("5"))
        assertFalse(AreaTowns.isName(" "))
        assertFalse(AreaTowns.isName(null))
    }

    @Test
    fun distanceFromTheTeideToSantaCruzIsAbout42Km() {
        val km = AreaTowns.distanceKm(tenerifeLat, tenerifeLon, santaCruz.lat, santaCruz.lon)
        assertTrue("$km km", km in 38.0..46.0)
    }
}
