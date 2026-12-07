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

    @Test fun continuationRecognizesBoostBeforeHoldWithoutSendingAnExtraTurn() {
        val gestures = GestureController(GestureConfig(), { direction, _ ->
            turns.add(direction)
        }, { taps.add(it) })

        gestures.down(100f, 100f, 0)
        gestures.move(100f, 79f, 20)
        gestures.move(100f, 75f, 30)
        assertEquals(320L, gestures.holdDeadline)
        gestures.move(100f, 50f, 40)
        assertEquals(40L, gestures.holdDeadline)
        gestures.consumeHold()
        gestures.move(96f, 48f, 50)
        gestures.move(100f, 50f, 60)
        assertEquals(listOf(Direction.UP), turns)

        gestures.move(79f, 50f, 80)
        gestures.move(79f, 71f, 100)
        assertEquals(listOf(Direction.UP, Direction.LEFT, Direction.DOWN), turns)
        assertNull(gestures.holdDeadline)

        gestures.up(79f, 71f, 110)
        assertNull(gestures.holdDeadline)
        assertTrue(taps.isEmpty())
    }

    @Test fun laterTurnsDoNotRestartConsumedHold() {
        gestures.down(0f, 0f, 0)
        gestures.move(0f, -21f, 20)
        gestures.consumeHold()
        gestures.move(21f, -21f, 350)

        assertEquals(listOf(Direction.UP, Direction.RIGHT), turns)
        assertNull(gestures.holdDeadline)
    }

    @Test fun acceptedBendAfterRejectedSwipeCanStartHold() {
        gestures.down(0f, 0f, 0)
        gestures.move(-21f, 0f, 20)
        assertNull(gestures.holdDeadline)
        gestures.move(-21f, -21f, 60)

        assertEquals(listOf(Direction.LEFT, Direction.UP), turns)
        assertEquals(360L, gestures.holdDeadline)
    }

    @Test fun longPressAndRejectedSwipeNeverScheduleBoost() {
        gestures.down(0f, 0f, 0)
        gestures.up(0f, 0f, 350)
        assertTrue(taps.isEmpty())
        assertNull(gestures.holdDeadline)
        gestures.down(0f, 0f, 500)
        gestures.move(-30f, 0f, 520)
        gestures.move(-60f, 0f, 540)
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
