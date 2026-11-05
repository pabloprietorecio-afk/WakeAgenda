package com.wakeagenda.app.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FlightsTest {
    @Test fun googleFlightFromGmail() {
        val f = Flights.parse("Flight to Tenerife (I2 1585)", "Madrid MAD")!!
        assertEquals("I2 1585", f.flightNumber)
        assertEquals("Iberia Express", f.airline)
        assertEquals("Madrid", f.originCity)
        assertEquals("MAD", f.originCode)
        assertEquals("Tenerife", f.destination)
    }

    @Test fun otherLanguagesAndUnknownAirlines() {
        val es = Flights.parse("Vuelo a Ciudad de México (AM 2)", "Madrid (MAD)")!!
        assertEquals("Ciudad de México", es.destination)
        assertEquals("Aeroméxico", es.airline)
        assertEquals("MAD", es.originCode)
        val unknown = Flights.parse("Flug nach Palma (ZZ 123)", "")!!
        assertEquals("Palma", unknown.destination)
        assertNull(unknown.airline)
        assertNull(unknown.originCode)
    }

    @Test fun notAFlight() {
        assertNull(Flights.parse("Reunión con Ana", "Madrid MAD"))
        assertNull(Flights.parse("Cumpleaños (30)", ""))
        assertNull(Flights.parse("Pedido (12 3456)", ""))
    }
}
