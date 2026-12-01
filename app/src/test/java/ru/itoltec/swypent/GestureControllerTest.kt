package ru.itoltec.swypent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureControllerTest {
    private val turns = mutableListOf<Direction>()
    private val taps = mutableListOf<Long>()
    private val gestures = GestureController(GestureConfig(), { direction, _ ->
        turns.add(direction)
        direction != Direction.LEFT
    }, { taps.add(it) })

    @Test fun tapHasOneActionAndNeverTurns() {
        gestures.down(0f, 0f, 0)
        gestures.up(2f, 3f, 80)
        gestures.up(2f, 3f, 81)
        assertEquals(listOf(80L), taps)
        assertTrue(turns.isEmpty())
    }

    @Test fun immediateSwipeStartsTheDelayFromRecognitionAndReleasingAt299Cancels() {
        gestures.down(0f, 0f, 0)
        gestures.move(20f, 0f, 90)
        assertTrue(turns.isEmpty())
        gestures.move(21f, 0f, 100)
        assertEquals(listOf(Direction.RIGHT), turns)
        assertEquals(400L, gestures.holdDeadline)
        gestures.up(21f, 0f, 399)
        assertNull(gestures.holdDeadline)
        assertTrue(taps.isEmpty())
    }

    @Test fun longPressAndRejectedSwipeNeverScheduleBoost() {
        gestures.down(0f, 0f, 0)
        gestures.up(0f, 0f, 350)
        assertTrue(taps.isEmpty())
        assertNull(gestures.holdDeadline)
        gestures.down(0f, 0f, 500)
        gestures.move(-30f, 0f, 520)
        assertEquals(listOf(Direction.LEFT), turns)
        assertNull(gestures.holdDeadline)
    }

    @Test fun cancellationRemovesDeadlineAndSuppressesUp() {
        gestures.down(0f, 0f, 10)
        gestures.move(0f, 24f, 20)
        assertEquals(320L, gestures.holdDeadline)
        gestures.cancel()
        gestures.up(0f, 24f, 50)
        assertEquals(listOf(Direction.DOWN), turns)
        assertTrue(taps.isEmpty())
        assertNull(gestures.holdDeadline)
    }

    @Test fun heldTempoConvertsOnlyTheRemainderAndRestoresBaseTempo() {
        val timeline = GameTimeline(480, 0)
        assertEquals(480L, timeline.deadline)
        timeline.setHeld(true, 300, 480)
        assertTrue(timeline.held)
        assertEquals(430L, timeline.deadline)
        timeline.nextStep(430, 480)
        assertEquals(776L, timeline.deadline)
        timeline.setHeld(false, 430, 480)
        assertEquals(910L, timeline.deadline)
        assertEquals(480L, timeline.baseRemaining(430, 480))
    }
}
