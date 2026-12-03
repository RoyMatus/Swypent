package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CollisionFruitRoutingTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val wall = GameState(
        listOf(Cell(11, 8), Cell(10, 8), Cell(9, 8)),
        food = Food(Cell(0, 0), Fruit.PEAR),
    )
    private val self = GameState(listOf(Cell(4, 8), Cell(4, 7), Cell(5, 7), Cell(5, 8), Cell(6, 8)))
    private val pickup = GameState(
        listOf(Cell(4, 8), Cell(3, 8), Cell(2, 8)),
        food = Food(Cell(5, 8), Fruit.CHERRY),
    )

    @Test fun contactsPlayOnceEvenWithMotionOffAndNeverAddAHaptic() {
        for (state in listOf(wall, self)) {
            for (motion in listOf(true, false)) {
                assertEquals(listOf(Triple("COLLISION", true, false)), events(state, motion = motion))
            }
        }
    }

    @Test fun ordinaryFruitRetainsVibrationAndMuteStillGatesSound() {
        assertEquals(listOf(Triple("FRUIT", true, true)), events(pickup))
        assertEquals(listOf(Triple("FRUIT", false, true)), events(pickup, sound = false))
        assertEquals(listOf(Triple("COLLISION", false, false)), events(wall, sound = false))
    }

    @Test fun terminalPickupsAreFruitAndNotCollisions() {
        val nextPickupWins = pickup.copy(score = (GameRules.ROUND_SCORE - GameRules.fruitPoints(1)).toLong())
        assertEquals(listOf(Triple("FRUIT", true, false)), events(nextPickupWins))

        val cells = (0 until BoardGeometry.HEIGHT).flatMap { row ->
            val columns = if (row % 2 == 0) 0 until BoardGeometry.WIDTH else BoardGeometry.WIDTH - 1 downTo 0
            columns.map { Cell(it, row) }
        }
        val full = GameState(cells.drop(1), direction = Direction.LEFT, food = Food(cells.first(), Fruit.APPLE))
        assertEquals(listOf(Triple("FRUIT", true, false)), events(full))
    }

    @Test fun noCueWithoutAnEvent() {
        val ordinary = pickup.copy(food = null)
        assertTrue(events(ordinary).isEmpty())
        assertTrue(events(ordinary, manual = false).isEmpty())
        val nextTapWins = ordinary.copy(score = GameRules.ROUND_SCORE.toLong() - GameRules.MANUAL_POINTS)
        assertTrue(events(nextTapWins).isEmpty())
    }

    @Test fun restoredLossDoesNotReplayTheCollisionCue() {
        assertEquals(listOf(Triple("COLLISION", true, false)), events(wall))
        val feedback = RecordingFeedback()
        val restored = GameViewModel(app, null, { 3000L }, false, feedback = feedback)
        assertTrue(checkNotNull(restored.game).gameOver)
        restored.resume()
        restored.simulation.advanceFrame(4000L)
        assertTrue(feedback.calls.isEmpty())
    }

    private fun events(
        state: GameState,
        sound: Boolean = true,
        motion: Boolean = true,
        manual: Boolean = true,
    ): List<Triple<String, Boolean, Boolean>> {
        val feedback = RecordingFeedback()
        val start = 1000L
        val model = GameViewModel(app, state, { start }, false, feedback = feedback, animationsEnabled = { motion })
        model.options.setSound(sound)
        if (manual) model.input.tap() else model.simulation.advanceFrame(start + state.stepMillis)
        if (checkNotNull(model.game).gameOver) {
            model.simulation.advanceFrame(2000L)
            model.simulation.advanceFrame(3000L)
        }
        return feedback.calls
    }

    private class RecordingFeedback : GameFeedback {
        val calls = mutableListOf<Triple<String, Boolean, Boolean>>()

        override fun play(event: FeedbackEvent, sound: Boolean, vibration: Boolean) {
            calls += Triple(event.name, sound, vibration)
        }
        override fun stop() = Unit
        override fun release() = Unit
    }
}
