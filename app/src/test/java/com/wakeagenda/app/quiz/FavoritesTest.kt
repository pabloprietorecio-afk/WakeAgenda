package com.wakeagenda.app.quiz

import com.wakeagenda.app.data.prefs.Favorites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoritesTest {
    @Test
    fun toggleAddsAndThenRemoves() {
        val added = Favorites.toggle(emptySet(), "La 1")
        assertEquals(setOf("La 1"), added)
        assertEquals(setOf("La 1", "Antena 3"), Favorites.toggle(added, "Antena 3"))
        assertTrue(Favorites.toggle(added, "La 1").isEmpty())
    }

    @Test
    fun pickKeepsListOrderAndSkipsRepeats() {
        val all = listOf("La 1", "La 2", "Antena 3", "La 1", "Cuatro")
        val picked = Favorites.pick(all, setOf("Cuatro", "La 1")) { it }
        assertEquals(listOf("La 1", "Cuatro"), picked)
    }

    @Test
    fun pickWithoutFavoritesIsEmpty() {
        assertTrue(Favorites.pick(listOf("COPE", "Kiss FM"), emptySet()) { it }.isEmpty())
    }
}
