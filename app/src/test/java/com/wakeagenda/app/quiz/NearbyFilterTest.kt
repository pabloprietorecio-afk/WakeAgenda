package com.wakeagenda.app.quiz

import com.wakeagenda.app.weather.NearbyPlacesService
import com.wakeagenda.app.weather.PlaceKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyFilterTest {
    @Test
    fun acceptsOnlyTheRightKindOfPlace() {
        assertTrue(NearbyPlacesService.isAcceptable(PlaceKind.RESTAURANT, "amenity", "restaurant"))
        assertFalse(NearbyPlacesService.isAcceptable(PlaceKind.RESTAURANT, "amenity", "cafe"))
        assertFalse(NearbyPlacesService.isAcceptable(PlaceKind.WELLNESS, "office", "company"))
        assertFalse(NearbyPlacesService.isAcceptable(PlaceKind.CULTURE, "shop", "wine"))
        assertTrue(NearbyPlacesService.isAcceptable(PlaceKind.CAFE, "shop", "pastry"))
    }

    @Test
    fun everyKindHasSearchTerms() {
        PlaceKind.entries.forEach { assertTrue(NearbyPlacesService.nominatimTerms(it).isNotEmpty()) }
    }

    @Test
    fun rejectsBusinessNames() {
        assertFalse(NearbyPlacesService.isPlausibleName("Falco Films"))
        assertFalse(NearbyPlacesService.isPlausibleName("Alquiler de equipos Pozuelo"))
        assertTrue(NearbyPlacesService.isPlausibleName("Cines Yelmo"))
        assertTrue(NearbyPlacesService.isPlausibleName("Sky Sushi"))
    }
}
