package com.wakeagenda.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DragStepsTest {

    @Test
    fun swipingUpAddsAndSwipingDownSubtracts() {
        val up = DragSteps(10f)
        assertEquals(1, up.consume(-10f))
        assertEquals(3, up.consume(-30f))
        val down = DragSteps(10f)
        assertEquals(-2, down.consume(20f))
    }

    @Test
    fun smallMovementsAccumulateUntilTheyMakeAStep() {
        val s = DragSteps(10f)
        assertEquals(0, s.consume(-4f))
        assertEquals(0, s.consume(-4f))
        assertEquals(1, s.consume(-4f)) // 12 px en total: un paso y sobran 2
        assertEquals(0, s.consume(-4f)) // 6 px de resto
        assertEquals(1, s.consume(-4f)) // 10 px: otro paso
    }

    @Test
    fun slowAndFastDragsCoverTheSameTotal() {
        val slow = DragSteps(10f)
        val fast = DragSteps(10f)
        val slowTotal = (1..100).sumOf { slow.consume(-1f) }
        assertEquals(10, slowTotal)
        assertEquals(10, fast.consume(-100f))
    }

    @Test
    fun changingDirectionCancelsThePartialMovement() {
        val s = DragSteps(10f)
        assertEquals(0, s.consume(-6f))
        assertEquals(0, s.consume(6f))
        assertEquals(0, s.consume(6f))
        assertEquals(-1, s.consume(6f))
    }

    @Test
    fun resetDiscardsTheLeftover() {
        val s = DragSteps(10f)
        s.consume(-9f)
        s.reset()
        assertEquals(0, s.consume(-9f))
    }

    @Test
    fun invalidStepSizeNeverMovesAnything() {
        assertEquals(0, DragSteps(0f).consume(-500f))
    }
}
