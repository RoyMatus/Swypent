package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.board.snakeBlinkFrame
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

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

    @Test fun approachStartsAfterTheTurnCommitsAndEndsBeforePickup() {
        var time = 0L
        val food = Food(Cell(5, 2), Fruit.PEAR)
        val start = GameState(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)), food = food)
        val model = GameViewModel(app, start, { time }, false, animationsEnabled = { true })

        time = start.stepMillis - 40L
        assertFalse(model.input.turn(Direction.LEFT))
        assertTrue(model.input.turn(Direction.UP))
        assertNull(model.snakeBiteCue)

        time = start.stepMillis
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 4), model.game?.body?.first())
        assertEquals(food, model.snakeBiteCue?.food)
        assertEquals(0, model.game?.eaten)

        time += 16L
        assertTrue(checkNotNull(model.snakeBiteCue).progress > 0f)
        time = 2 * start.stepMillis
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 3), model.game?.body?.first())
        assertNull(model.snakeBiteCue)
        assertEquals(0, model.game?.eaten)

        time = 3 * start.stepMillis
        model.simulation.advanceFrame(time)
        assertEquals(1, model.game?.eaten)
        assertEquals(food.cell, model.game?.body?.first())
        assertNull(model.snakeBiteCue)
    }

    @Test fun approachIsVisibleWithinAHighLevelBoostedStepWithoutChangingItsDeadline() {
        var time = 0L
        val food = Food(Cell(5, 2), Fruit.PEAR)
        val start = GameState(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)), food = food, startingLevel = 8)
        val model = GameViewModel(app, start, { time }, false, animationsEnabled = { true })

        model.input.pointerDown(0f, 0f, time)
        time = 10L
        model.input.pointerMove(0f, -30f, time)
        time = 20L
        model.input.pointerMove(0f, -60f, time)
        assertNull(model.snakeBiteCue)

        time = 74L
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 4), model.game?.body?.first())
        time += 16L
        val cue = checkNotNull(model.snakeBiteCue)
        assertEquals(food, cue.food)
        assertTrue(cue.progress > 0f)
        assertEquals(0, model.game?.eaten)

        time = 132L
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 3), model.game?.body?.first())
        assertNull(model.snakeBiteCue)
        assertEquals(0, model.game?.eaten)

        time = 190L
        model.simulation.advanceFrame(time)
        assertEquals(food.cell, model.game?.body?.first())
        assertEquals(1, model.game?.eaten)
        assertEquals(3_200L, model.game?.score)
    }

    @Test fun aTurnAwayCancelsTheCueBeforeTheNextGridStep() {
        var time = 0L
        val food = Food(Cell(7, 5), Fruit.PEAR)
        val start = GameState(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)), food = food)
        val model = GameViewModel(app, start, { time }, false, animationsEnabled = { true })

        time = 32L
        assertEquals(food, model.snakeBiteCue?.food)
        assertTrue(model.input.turn(Direction.UP))
        assertNull(model.snakeBiteCue)
        assertEquals(Cell(5, 5), model.game?.body?.first())
    }
}
