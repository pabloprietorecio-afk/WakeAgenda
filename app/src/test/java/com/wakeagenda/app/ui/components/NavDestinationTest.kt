package com.wakeagenda.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavDestinationTest {
    @Test fun `reconoce paginas web`() {
        assertEquals("https://www.catawiki.com/es/l/123", NavDestination("https://www.catawiki.com/es/l/123", null, null).webUrl)
        assertEquals("https://www.catawiki.com", NavDestination("www.catawiki.com", null, null).webUrl)
        assertEquals("https://catawiki.com/es", NavDestination(" catawiki.com/es ", null, null).webUrl)
        assertEquals("http://ejemplo.es", NavDestination("http://ejemplo.es", null, null).webUrl)
    }

    @Test fun `una direccion normal no es web`() {
        assertNull(NavDestination("Calle El Nogal 8, 14006 Córdoba", null, null).webUrl)
        assertNull(NavDestination("Calle Mayor 5", 40.0, -3.0).webUrl)
        assertNull(NavDestination("Madrid", null, null).webUrl)
        assertNull(NavDestination("", null, null).webUrl)
        assertNull(NavDestination("Plaza.Mayor 3", null, null).webUrl)
    }
}
