package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RingLimitTest {
    private val min = 60_000L

    @Test fun keepsSnoozingInsideTheLimit() {
        assertFalse(RingLimit.shouldGiveUp(0 + 1, 10 * min, 3, 30))
    }

    @Test fun givesUpWhenTheNextRingWouldPassTheLimit() {
        val start = 1_000L
        assertFalse(RingLimit.shouldGiveUp(start, start + 27 * min, 3, 30))
        assertTrue(RingLimit.shouldGiveUp(start, start + 28 * min, 3, 30))
    }

    @Test fun longSnoozeStillAllowsSnoozingWithAShortLimit() {
        val start = 1_000L
        // Suspensión de 30 min y tope de 15: antes se rendía al primer «Suspender»; ahora admite al menos dos.
        assertFalse(RingLimit.shouldGiveUp(start, start + 5 * min, 30, 15))
        assertFalse(RingLimit.shouldGiveUp(start, start + 30 * min, 30, 15))
        assertTrue(RingLimit.shouldGiveUp(start, start + 31 * min, 30, 15))
    }

    @Test fun noLimitNeverGivesUp() {
        assertFalse(RingLimit.shouldGiveUp(1L, 10_000 * min, 3, 0))
    }

    @Test fun unknownStartNeverGivesUp() {
        assertFalse(RingLimit.shouldGiveUp(0L, 10_000 * min, 3, 30))
    }

    @Test fun settingCyclesThroughTheOptions() {
        assertEquals(30, RingLimit.next(15))
        assertEquals(60, RingLimit.next(30))
        assertEquals(0, RingLimit.next(60))
        assertEquals(15, RingLimit.next(0))
        assertEquals(15, RingLimit.next(999))
    }
}
