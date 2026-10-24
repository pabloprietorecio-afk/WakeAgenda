package com.wakeagenda.app.ui.alarmring

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlastTimelineTest {

    @Test
    fun flashRisesHoldsAndFades() {
        assertEquals(0f, BlastTimeline.flashAlpha(0f), 0f)
        assertEquals(0f, BlastTimeline.flashAlpha(BlastTimeline.FLASH_START), 0f)
        assertTrue(BlastTimeline.flashAlpha(0.4f) in 0.1f..0.9f)
        assertEquals(1f, BlastTimeline.flashAlpha(0.6f), 0f)
        assertTrue(BlastTimeline.flashAlpha(1.0f) in 0.01f..0.99f)
        assertEquals(0f, BlastTimeline.flashAlpha(BlastTimeline.FLASH_END), 0f)
        assertEquals(0f, BlastTimeline.flashAlpha(BlastTimeline.TOTAL), 0f)
    }

    @Test
    fun tilesCoverTheScreenAndFinishBeforeTheEnd() {
        val tiles = BlastTimeline.tiles(1080, 2400, Offset(900f, 2200f))
        assertTrue(tiles.size in 400..900)
        tiles.forEach { assertTrue("un trozo acaba tarde", it.start + it.life <= BlastTimeline.TOTAL) }
        assertTrue(tiles.maxOf { it.srcX + it.size } >= 1080)
        assertTrue(tiles.maxOf { it.srcY + it.size } >= 2400)
    }

    @Test
    fun farTilesBreakLaterThanNearOnes() {
        val origin = Offset(900f, 2200f)
        val tiles = BlastTimeline.tiles(1080, 2400, origin)
        val byDist = tiles.sortedBy { kotlin.math.hypot(it.cx - origin.x, it.cy - origin.y) }
        val near = byDist.take(50).map { it.start }.average()
        val far = byDist.takeLast(50).map { it.start }.average()
        assertTrue("near=$near far=$far", far > near + 0.3)
    }
}
