package com.wakeagenda.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockMathTest {
    private val outer = 0.8
    private val inner = 0.5

    @Test
    fun outerRingGivesTwelveAndOneToEleven() {
        assertEquals(12, ClockMath.hourAt(0.0, outer))
        assertEquals(3, ClockMath.hourAt(90.0, outer))
        assertEquals(6, ClockMath.hourAt(180.0, outer))
        assertEquals(11, ClockMath.hourAt(330.0, outer))
    }

    @Test
    fun innerRingGivesMidnightAndThirteenToTwentyThree() {
        assertEquals(0, ClockMath.hourAt(0.0, inner))
        assertEquals(15, ClockMath.hourAt(90.0, inner))
        assertEquals(18, ClockMath.hourAt(180.0, inner))
        assertEquals(23, ClockMath.hourAt(330.0, inner))
    }

    @Test
    fun anglesJustBeforeTwelveRoundToTheTopSlot() {
        assertEquals(12, ClockMath.hourAt(359.0, outer))
        assertEquals(0, ClockMath.hourAt(352.0, inner))
        assertEquals(0, ClockMath.minuteAt(359.0))
    }

    @Test
    fun hoursAreChosenByNearestSlot() {
        assertEquals(1, ClockMath.hourAt(44.0, outer))
        assertEquals(2, ClockMath.hourAt(46.0, outer))
    }

    @Test
    fun minutesFollowTheAngleInSixDegreeSteps() {
        assertEquals(0, ClockMath.minuteAt(0.0))
        assertEquals(15, ClockMath.minuteAt(90.0))
        assertEquals(30, ClockMath.minuteAt(180.0))
        assertEquals(45, ClockMath.minuteAt(270.0))
        assertEquals(37, ClockMath.minuteAt(222.5))
    }

    @Test
    fun angleOfHourPutsMidnightAndNoonAtTheTop() {
        assertEquals(0.0, ClockMath.angleOfHour(0), 0.0)
        assertEquals(0.0, ClockMath.angleOfHour(12), 0.0)
        assertEquals(30.0, ClockMath.angleOfHour(13), 0.0)
        assertEquals(90.0, ClockMath.angleOfHour(3), 0.0)
        assertEquals(330.0, ClockMath.angleOfHour(23), 0.0)
    }

    @Test
    fun everyHourSurvivesAnAngleRoundTrip() {
        for (h in 0..23) {
            val angle = ClockMath.angleOfHour(h)
            val fraction = if (ClockMath.isInnerRing(h)) 0.5 else 0.8
            assertEquals("hora $h", h, ClockMath.hourAt(angle, fraction))
        }
    }

    @Test
    fun everyMinuteSurvivesAnAngleRoundTrip() {
        for (m in 0..59) assertEquals(m, ClockMath.minuteAt(ClockMath.angleOfMinute(m)))
    }

    @Test
    fun innerRingIsMidnightAndAfternoonHours() {
        assertTrue(ClockMath.isInnerRing(0))
        assertTrue(ClockMath.isInnerRing(13))
        assertTrue(ClockMath.isInnerRing(23))
        assertFalse(ClockMath.isInnerRing(12))
        assertFalse(ClockMath.isInnerRing(1))
    }

    @Test
    fun touchAnglesAreMeasuredClockwiseFromTheTop() {
        assertEquals(0.0, ClockMath.angleOf(0.0, -10.0), 1e-9)
        assertEquals(90.0, ClockMath.angleOf(10.0, 0.0), 1e-9)
        assertEquals(180.0, ClockMath.angleOf(0.0, 10.0), 1e-9)
        assertEquals(270.0, ClockMath.angleOf(-10.0, 0.0), 1e-9)
    }
}
