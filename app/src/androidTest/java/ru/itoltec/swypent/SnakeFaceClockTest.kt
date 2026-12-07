package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SnakeFaceClockTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val wall = GameState(
        listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)),
        food = Food(Cell(0, 0), Fruit.PEAR),
    )

    @Test fun eyelidsFollowAllBoundariesInRepeatedFiveSecondCycles() {
        val boundaries = listOf(
            0L to 0, 31L to 0, 32L to 1, 59L to 1, 60L to 2, 89L to 2,
            90L to 3, 135L to 3, 136L to 2, 165L to 2, 166L to 1, 193L to 1,
            194L to 0, 225L to 0, 226L to -1, 4999L to -1,
        )
        assertEquals(-1, snakeBlinkFrame(4_999L))
        for (start in listOf(5_000L, 10_000L)) {
            for ((offset, frame) in boundaries) {
                assertEquals(frame, snakeBlinkFrame(start + offset))
            }
        }
    }

    @Test fun playTimeSurvivesRestoreWithoutCountingBackgroundOrCollisionTime() {
        var time = 0L
        var animations = true
        val model = GameViewModel(app, wall, { time }, false, animationsEnabled = { animations })
        time = 5_090L
        assertEquals(5_090L, model.snakeFaceTimeMs)
        model.onBackground()
        assertNull(model.snakeFaceTimeMs)

        time = 20_000L
        val restored = GameViewModel(app, null, { time }, false, animationsEnabled = { animations })
        assertNull(restored.snakeFaceTimeMs)
        restored.resume()
        assertEquals(5_090L, restored.snakeFaceTimeMs)
        time += 30L
        assertEquals(5_120L, restored.snakeFaceTimeMs)
        animations = false
        assertNull(restored.snakeFaceTimeMs)
        animations = true
        restored.input.tap()
        assertEquals(GameScreen.COLLISION, restored.screen)
        assertNull(restored.snakeFaceTimeMs)
    }

    @Test fun biteTracksTheAcceptedTurnWithoutChangingPickupTime() {
        var time = 0L
        val food = Food(Cell(5, 4), Fruit.PEAR)
        val start = GameState(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)), food = food)
        val model = GameViewModel(app, start, { time }, false, animationsEnabled = { true })

        time = start.stepMillis - 40L
        assertNull(model.snakeBiteCue)
        assertFalse(model.input.turn(Direction.LEFT))
        assertNull(model.snakeBiteCue)
        assertTrue(model.input.turn(Direction.UP))
        assertEquals(food, model.snakeBiteCue?.food)
        assertEquals(food, model.game?.food)
        assertEquals(0, model.game?.eaten)

        time = start.stepMillis
        assertNull(model.snakeBiteCue)
        model.simulation.advanceFrame(time)
        assertEquals(1, model.game?.eaten)
        assertEquals(food.cell, model.game?.body?.first())
        assertNull(model.snakeBiteCue)
    }
}
