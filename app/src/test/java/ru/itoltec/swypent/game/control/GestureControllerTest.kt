package ru.itoltec.swypent.game.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameRules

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
        assertNull(gestures.acceleration)
    }

    @Test fun immediateSwipeStartsTheDelayFromRecognitionAndReleasingAt299Cancels() {
        gestures.down(0f, 0f, 0)
        gestures.move(20f, 0f, 90)
        assertTrue(turns.isEmpty())
        gestures.move(21f, 0f, 100)
        assertEquals(listOf(Direction.RIGHT), turns)
        assertEquals(400L, gestures.acceleration?.at)
        gestures.up(21f, 0f, 399)
        assertNull(gestures.acceleration?.at)
        assertTrue(taps.isEmpty())
    }

    @Test fun continuationRecognizesBoostBeforeHoldWithoutSendingAnExtraTurn() {
        val gestures = GestureController(GestureConfig(), { direction, _ ->
            turns.add(direction)
        }, { taps.add(it) })

        gestures.down(100f, 100f, 0)
        gestures.move(100f, 79f, 20)
        gestures.move(100f, 75f, 30)
        assertEquals(320L, gestures.acceleration?.at)
        gestures.move(100f, 50f, 40)
        assertEquals(SwipeAcceleration(40L, MovementTempo.CONTINUED), gestures.acceleration)
        gestures.consumeAcceleration()
        gestures.move(96f, 48f, 50)
        gestures.move(100f, 50f, 60)
        assertEquals(listOf(Direction.UP), turns)

        gestures.move(79f, 50f, 80)
        gestures.move(79f, 71f, 100)
        assertEquals(listOf(Direction.UP, Direction.LEFT, Direction.DOWN), turns)
        assertNull(gestures.acceleration?.at)

        gestures.up(79f, 71f, 110)
        assertNull(gestures.acceleration?.at)
        assertTrue(taps.isEmpty())
    }

    @Test fun laterTurnsDoNotRestartConsumedHold() {
        gestures.down(0f, 0f, 0)
        gestures.move(0f, -21f, 20)
        gestures.consumeAcceleration()
        gestures.move(21f, -21f, 350)

        assertEquals(listOf(Direction.UP, Direction.RIGHT), turns)
        assertNull(gestures.acceleration?.at)
    }

    @Test fun acceptedBendAfterRejectedSwipeCanStartHold() {
        gestures.down(0f, 0f, 0)
        gestures.move(-21f, 0f, 20)
        assertNull(gestures.acceleration?.at)
        gestures.move(-21f, -21f, 60)

        assertEquals(listOf(Direction.LEFT, Direction.UP), turns)
        assertEquals(360L, gestures.acceleration?.at)
    }

    @Test fun longPressDoesNotTapAndRejectedSwipeDoesNotScheduleBoost() {
        gestures.down(0f, 0f, 0)
        gestures.up(0f, 0f, 350)
        assertTrue(taps.isEmpty())
        assertNull(gestures.acceleration?.at)
        gestures.down(0f, 0f, 500)
        gestures.move(-30f, 0f, 520)
        gestures.move(-60f, 0f, 540)
        assertEquals(listOf(Direction.LEFT), turns)
        assertNull(gestures.acceleration?.at)
    }

    @Test fun cancellationRemovesDeadlineAndSuppressesUp() {
        gestures.down(0f, 0f, 10)
        gestures.move(0f, 24f, 20)
        assertEquals(320L, gestures.acceleration?.at)
        gestures.cancel()
        gestures.up(0f, 24f, 50)
        assertEquals(listOf(Direction.DOWN), turns)
        assertTrue(taps.isEmpty())
        assertNull(gestures.acceleration?.at)
    }

    @Test fun continuedSwipeUsesOneThirdOfThePreviousHeldInterval() {
        val base = GameRules.stepMillis(1, 1)
        val timeline = GameTimeline(base, 0)
        gestures.down(0f, 0f, 0)
        gestures.move(0f, -26f, 20)
        gestures.move(0f, -52f, 60)

        val activation = requireNotNull(gestures.acceleration)
        timeline.setTempo(activation.tempo, activation.at, base)
        val firstStep = timeline.deadline
        timeline.nextStep(firstStep, base)

        assertEquals(115L, timeline.deadline - firstStep)
        assertEquals(161L, firstStep)

        timeline.setTempo(MovementTempo.BASE, 218L, base)
        assertEquals(461L, timeline.deadline)
    }

    @Test fun stationaryHoldMatchesContinuedSwipeBeforeAndAfterALevelChange() {
        val swipe = GestureController(GestureConfig(), { _, _ -> true }, {})
        gestures.down(0f, 0f, 0)
        gestures.move(4f, 6f, 290)
        swipe.down(0f, 0f, 260)
        swipe.move(0f, -21f, 280)
        swipe.move(0f, -42f, 300)

        assertEquals(SwipeAcceleration(300L, MovementTempo.CONTINUED), gestures.acceleration)
        assertTrue(turns.isEmpty())
        assertTrue(taps.isEmpty())

        val base = GameRules.stepMillis(1, 1)
        val nextBase = GameRules.stepMillis(2, 1)
        val timelines = listOf(gestures, swipe).map { controller ->
            val activation = requireNotNull(controller.acceleration)
            GameTimeline(base, 0).apply {
                setTempo(activation.tempo, activation.at, base)
            }
        }
        assertEquals(timelines[0].deadline, timelines[1].deadline)

        timelines.forEach { timeline ->
            val firstStep = timeline.deadline
            timeline.nextStep(firstStep, base)
            assertEquals(115L, timeline.deadline - firstStep)

            val levelUpStep = timeline.deadline
            timeline.nextStep(levelUpStep, nextBase)
            assertEquals(103L, timeline.deadline - levelUpStep)
        }
    }

    @Test fun movingOutsideHoldSlopDoesNotRearmTheStationaryDeadline() {
        gestures.down(0f, 0f, 10)
        gestures.move(0f, 8f, 100)
        assertEquals(310L, gestures.acceleration?.at)

        gestures.move(6f, 6f, 200)
        gestures.move(0f, 0f, 300)
        assertNull(gestures.acceleration)
        gestures.up(0f, 0f, 400)
        assertTrue(turns.isEmpty())
        assertTrue(taps.isEmpty())
    }

    @Test fun swipeAfterStationaryHoldDoesNotScheduleAnotherBoost() {
        gestures.down(0f, 0f, 0)
        assertEquals(SwipeAcceleration(300L, MovementTempo.CONTINUED), gestures.acceleration)
        gestures.consumeAcceleration()

        gestures.move(21f, 0f, 350)
        assertNull(gestures.acceleration)
        gestures.move(42f, 0f, 380)
        assertNull(gestures.acceleration)
        gestures.up(42f, 0f, 400)

        assertEquals(listOf(Direction.RIGHT), turns)
        assertTrue(taps.isEmpty())
    }

    @Test fun cancellationClearsPendingStationaryHold() {
        gestures.down(0f, 0f, 10)
        assertEquals(310L, gestures.acceleration?.at)

        gestures.cancel()
        gestures.up(0f, 0f, 350)
        assertNull(gestures.acceleration)
        assertTrue(turns.isEmpty())
        assertTrue(taps.isEmpty())
    }

    @Test fun continuingAfterTheHoldCanIncreaseTempoOnlyOnce() {
        gestures.down(0f, 0f, 0)
        gestures.move(0f, -26f, 20)
        assertEquals(SwipeAcceleration(320L, MovementTempo.HELD), gestures.acceleration)
        gestures.consumeAcceleration()

        gestures.move(0f, -52f, 350)
        assertEquals(SwipeAcceleration(350L, MovementTempo.CONTINUED), gestures.acceleration)
        gestures.consumeAcceleration()
        gestures.move(0f, -78f, 370)
        assertNull(gestures.acceleration)
        assertEquals(listOf(Direction.UP), turns)
    }

    @Test fun heldTempoConvertsOnlyTheRemainderAndRestoresBaseTempo() {
        val timeline = GameTimeline(480, 0)
        assertEquals(480L, timeline.deadline)
        timeline.setTempo(MovementTempo.HELD, 300, 480)
        assertEquals(MovementTempo.HELD, timeline.tempo)
        assertEquals(430L, timeline.deadline)
        timeline.nextStep(430, 480)
        assertEquals(776L, timeline.deadline)
        timeline.setTempo(MovementTempo.BASE, 430, 480)
        assertEquals(910L, timeline.deadline)
        assertEquals(480L, timeline.baseRemaining(430, 480))
    }
}
