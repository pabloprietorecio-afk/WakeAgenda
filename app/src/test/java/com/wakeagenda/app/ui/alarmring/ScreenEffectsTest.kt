package com.wakeagenda.app.ui.alarmring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenEffectsTest {

    @Test
    fun thereAreEightEndings() = assertEquals(8, ScreenEffect.entries.size)

    @Test
    fun gridCoversEveryPixelOnce() {
        val tiles = fxGrid(1080, 2400, 22, 1)
        assertEquals(1080L * 2400L, tiles.sumOf { it.w.toLong() * it.h })
        assertTrue(tiles.all { it.sx + it.w <= 1080 && it.sy + it.h <= 2400 && it.w > 0 && it.h > 0 })
    }

    @Test
    fun gridIsDeterministic() {
        val a = fxGrid(720, 1280, 14, 3).map { it.r1 }
        val b = fxGrid(720, 1280, 14, 3).map { it.r1 }
        assertEquals(a, b)
    }
}
