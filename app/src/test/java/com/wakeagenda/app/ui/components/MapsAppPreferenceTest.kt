package com.wakeagenda.app.ui.components

import com.wakeagenda.app.ui.components.MapsAppPreference.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class MapsAppPreferenceTest {
    private val maps = NavigationApps.GOOGLE_MAPS
    private val waze = NavigationApps.WAZE
    private val here = "com.here.app.maps"

    @Test fun savedAppStillInstalledOpensDirectly() {
        assertEquals(Action.Open(waze), MapsAppPreference.decide(waze, listOf(maps, waze, here)))
    }

    @Test fun severalAppsAndNothingChosenAsks() {
        assertEquals(Action.Ask, MapsAppPreference.decide(null, listOf(maps, waze)))
    }

    @Test fun savedAppUninstalledAsksAgainWhenThereIsAChoice() {
        assertEquals(Action.Ask, MapsAppPreference.decide(here, listOf(maps, waze)))
    }

    @Test fun singleAppOpensWithoutAsking() {
        assertEquals(Action.Open(maps), MapsAppPreference.decide(null, listOf(maps)))
        assertEquals(Action.Open(maps), MapsAppPreference.decide(here, listOf(maps)))
    }

    @Test fun noMapsAppFallsBackToTheWeb() {
        assertEquals(Action.Open(null), MapsAppPreference.decide(null, emptyList()))
        assertEquals(Action.Open(null), MapsAppPreference.decide(maps, emptyList()))
    }
}
