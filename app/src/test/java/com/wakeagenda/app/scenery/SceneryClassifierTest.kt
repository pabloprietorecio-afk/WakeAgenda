package com.wakeagenda.app.scenery

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Paisaje con los datos reales de assets/scenery (los mismos casos que comprueba tools/build_scenery_data.py). */
class SceneryClassifierTest {
    private val places by lazy { PlaceIndex.parse(File("src/main/assets/scenery/places.bin").readBytes()) }
    private val terrain by lazy { TerrainGrid.parse(File("src/main/assets/scenery/terrain.bin").readBytes()) }

    private fun at(lat: Double, lon: Double): SceneSpec =
        SceneryClassifier.classify(lat, lon, places, terrain.terrainAt(lat, lon))

    @Test fun dataLoads() {
        assertTrue("pocas poblaciones: ${places.size}", places.size > 30_000)
        assertNotNull(terrain.classAt(40.4168, -3.7038))
    }

    @Test fun bigCitiesAreNotLikeMidSizedOnes() {
        assertEquals(Scenery.METROPOLIS, at(40.4168, -3.7038).scenery)    // Madrid
        assertEquals(Scenery.CITY, at(37.8882, -4.7794).scenery)          // Córdoba
    }

    @Test fun coastalCitiesKeepTheSeaBehind() {
        val barcelona = at(41.3874, 2.1686)
        assertEquals(Scenery.METROPOLIS, barcelona.scenery)
        assertEquals(Terrain.COAST, barcelona.terrain)
    }

    @Test fun metropolitanTownsAreCities() {
        assertEquals(Scenery.CITY, at(40.4351, -3.8137).scenery)          // Pozuelo de Alarcón
        assertEquals(Scenery.CITY, at(39.8628, -4.0273).scenery)          // Toledo (capital)
    }

    @Test fun townsMountainsCountrysideAndCoast() {
        assertEquals(Scenery.TOWN, at(41.3120, -4.9140).scenery)          // Medina del Campo
        assertEquals(Scenery.MOUNTAIN, at(40.7280, -4.0130).scenery)      // Navacerrada
        assertEquals(Scenery.MOUNTAIN, at(42.6047, 0.5236).scenery)       // Benasque
        assertEquals(Scenery.COUNTRYSIDE, at(39.6950, -3.5040).scenery)   // Tembleque
        assertEquals(Scenery.COAST, at(42.2888, 3.2779).scenery)          // Cadaqués
    }

    @Test fun polarAreasFallBackToFlat() {
        assertEquals(null, terrain.classAt(78.22, 15.65))                 // Longyearbyen (fuera de la rejilla)
        assertEquals(Terrain.FLAT, terrain.terrainAt(78.22, 15.65))
    }

    @Test fun manualChoiceKeepsDetectedSeaForUrbanScenes() {
        assertEquals(SceneSpec(Scenery.CITY, Terrain.COAST), SceneSpec.manual(Scenery.CITY, Terrain.COAST))
        assertEquals(SceneSpec(Scenery.MOUNTAIN, Terrain.MOUNTAIN), SceneSpec.manual(Scenery.MOUNTAIN, Terrain.COAST))
        assertEquals(SceneSpec(Scenery.TOWN, Terrain.FLAT), SceneSpec.manual(Scenery.TOWN, null))
    }
}
