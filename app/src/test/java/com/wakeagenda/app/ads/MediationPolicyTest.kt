package com.wakeagenda.app.ads

import org.junit.Assert.*
import org.junit.Test

class MediationPolicyTest {
    @Test fun respectsWidthAndStartsAdaptive() {
        assertNull(MediationPolicy.fallbackWidth(400, 0))
        assertNull(MediationPolicy.fallbackWidth(319, 1))
        assertEquals(320, MediationPolicy.fallbackWidth(320, 1))
        assertEquals(320, MediationPolicy.fallbackWidth(727, 1))
        assertEquals(728, MediationPolicy.fallbackWidth(728, 1))
        assertNull(MediationPolicy.fallbackWidth(728, 2))
    }

    @Test fun limitsRetries() {
        assertEquals(listOf(30000L, 60000L, 120000L, 240000L, 300000L, 300000L),
            (1..6).map { MediationPolicy.retryMs(it) })
    }

    @Test fun expiresAtOneHour() {
        assertFalse(MediationPolicy.fresh(-1L))
        assertTrue(MediationPolicy.fresh(0L))
        assertTrue(MediationPolicy.fresh(3599999L))
        assertFalse(MediationPolicy.fresh(3600000L))
    }
}
