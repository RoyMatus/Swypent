package ru.itoltec.swypent.game.control

import org.junit.Assert.assertEquals
import org.junit.Test

class GameTimelineTest {
    @Test fun boostAcceleratesWhenNormalMovementIsSlower() {
        assertTempo(MovementTempo.HELD, base = 200, expected = 175)
        assertTempo(MovementTempo.CONTINUED, base = 70, expected = 58)
    }

    @Test fun boostKeepsTheDeadlineWhenNormalMovementMatchesTheBoost() {
        assertTempo(MovementTempo.HELD, base = 175, expected = 175)
        assertTempo(MovementTempo.CONTINUED, base = 58, expected = 58)
    }

    @Test fun boostKeepsTheDeadlineWhenNormalMovementIsFaster() {
        assertTempo(MovementTempo.HELD, base = 150, expected = 150)
        assertTempo(MovementTempo.CONTINUED, base = 50, expected = 50)
    }

    @Test fun nextStepUsesFasterNormalMovementWhenProgressionCrossesTheBoostTarget() {
        assertProgression(MovementTempo.HELD, initialBase = 200, progressedBase = 150)
        assertProgression(MovementTempo.CONTINUED, initialBase = 70, progressedBase = 50)
    }

    private fun assertTempo(tempo: MovementTempo, base: Long, expected: Long) {
        val timeline = GameTimeline(base, 0)
        timeline.setTempo(tempo, base / 2, base)
        assertEquals("$tempo activation", base / 2 + (expected + 1) / 2, timeline.deadline)

        val step = timeline.deadline
        timeline.nextStep(step, base)
        assertEquals("$tempo next step", step + expected, timeline.deadline)
        timeline.setTempo(MovementTempo.BASE, step, base)
        assertEquals("$tempo release", step + base, timeline.deadline)
    }

    private fun assertProgression(tempo: MovementTempo, initialBase: Long, progressedBase: Long) {
        // Use synthetic intervals because the current Marathon curve stops above both boost minima.
        val timeline = GameTimeline(initialBase, 0)
        timeline.setTempo(tempo, 0, initialBase)
        val fruitStep = timeline.deadline

        timeline.nextStep(fruitStep, progressedBase)
        assertEquals("$tempo after progression", fruitStep + progressedBase, timeline.deadline)

        val cancelAt = fruitStep + progressedBase / 2
        timeline.setTempo(MovementTempo.BASE, cancelAt, progressedBase)
        assertEquals("$tempo cancellation", fruitStep + progressedBase, timeline.deadline)
        timeline.nextStep(timeline.deadline, progressedBase)
        assertEquals("$tempo next normal step", fruitStep + 2 * progressedBase, timeline.deadline)
    }
}
