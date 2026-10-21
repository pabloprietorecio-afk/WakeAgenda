package com.wakeagenda.app.morning

import com.wakeagenda.app.ui.components.SkyKind
import com.wakeagenda.app.ui.components.skyKindFor
import org.junit.Assert.assertEquals
import org.junit.Test

class SkyKindTest {
    @Test
    fun mapsWmoCodesToSkyKinds() {
        assertEquals(SkyKind.CLEAR, skyKindFor(0))
        assertEquals(SkyKind.CLEAR, skyKindFor(null))
        assertEquals(SkyKind.PARTLY, skyKindFor(2))
        assertEquals(SkyKind.CLOUDY, skyKindFor(3))
        assertEquals(SkyKind.FOG, skyKindFor(45))
        assertEquals(SkyKind.RAIN, skyKindFor(61))
        assertEquals(SkyKind.RAIN, skyKindFor(81))
        assertEquals(SkyKind.SNOW, skyKindFor(73))
        assertEquals(SkyKind.STORM, skyKindFor(95))
    }
}
