package com.wakeagenda.app.morning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioQueueTest {
    private val favs = listOf("SER", "COPE", "Vaughan Radio")

    @Test fun nextAndPreviousWrapAround() {
        assertEquals("COPE", RadioQueue.step(favs, "SER", 1))
        assertEquals("SER", RadioQueue.step(favs, "Vaughan Radio", 1))
        assertEquals("Vaughan Radio", RadioQueue.step(favs, "SER", -1))
    }

    @Test fun fromAStationThatIsNotAFavouriteGoesToTheFirstOrLast() {
        assertEquals("SER", RadioQueue.step(favs, "Onda Cero", 1))
        assertEquals("Vaughan Radio", RadioQueue.step(favs, "Onda Cero", -1))
        assertNull(RadioQueue.step(emptyList(), "SER", 1))
    }

    @Test fun arrowsOnlyWhenThereIsAnotherStation() {
        assertTrue(RadioQueue.canStep(favs, "SER"))
        assertFalse(RadioQueue.canStep(listOf("SER"), "SER"))
        assertTrue(RadioQueue.canStep(listOf("SER"), "Onda Cero"))
        assertFalse(RadioQueue.canStep(emptyList(), "SER"))
    }
}
