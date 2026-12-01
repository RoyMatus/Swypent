package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SnakeLifecycleTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private var time = 0L
    private val lane = GameState(listOf(Cell(3, 5), Cell(2, 5), Cell(1, 5)),
        food = Food(Cell(0, 0), Fruit.PEAR))

    private fun model(state: GameState? = lane) = GameViewModel(app, state, { time }, false)
    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test fun boostStartsAfter300MillisAndCancellationRestoresNormalDeadline() = onMain {
        val model = model()
        model.input.pointerDown(0f, 0f, time)
        model.input.pointerMove(26f, 0f, time)
        time = 299
        model.simulation.advanceFrame(time)
        assertEquals(lane.body, model.game!!.body)
        time = 300
        model.simulation.advanceFrame(time)
        time = 430
        model.simulation.advanceFrame(time)
        assertEquals(Cell(4, 5), model.game!!.body.first())
        model.input.cancelGesture()
        time = 909
        model.simulation.advanceFrame(time)
        assertEquals(Cell(4, 5), model.game!!.body.first())
        time = 910
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 5), model.game!!.body.first())
    }

    @Test fun releaseJustBeforeThresholdKeepsBaseAndTapMovesOnce() = onMain {
        val model = model()
        model.input.pointerDown(0f, 0f, time)
        model.input.pointerMove(26f, 0f, time)
        time = 299
        model.input.pointerUp(26f, 0f, time)
        time = 430
        model.simulation.advanceFrame(time)
        assertEquals(lane.body, model.game!!.body)
        model.input.pointerDown(0f, 0f, time)
        model.input.pointerUp(0f, 0f, time)
        assertEquals(Cell(4, 5), model.game!!.body.first())
        assertEquals(1L, model.game!!.score)
        time = 480
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 5), model.game!!.body.first())
        assertEquals(1L, model.game!!.score)
    }

    @Test fun backgroundWhileHeldRestoresPausedStateAndBaseRemainder() = onMain {
        val model = model()
        model.input.pointerDown(0f, 0f, time)
        model.input.pointerMove(26f, 0f, time)
        time = 430
        model.simulation.advanceFrame(time)
        model.onBackground()
        assertEquals(GameScreen.MENU, model.screen)
        time = 100_000
        val restored = model(null)
        assertEquals(GameScreen.MENU, restored.screen)
        assertEquals(model.game, restored.game)
        restored.resume()
        restored.simulation.advanceFrame(time + 479)
        assertEquals(Cell(4, 5), restored.game!!.body.first())
        restored.simulation.advanceFrame(time + 480)
        assertEquals(Cell(5, 5), restored.game!!.body.first())
    }

    @Test fun victoryAndTerminalHistoryAreIdempotentAcrossRestoration() = onMain {
        val model = model(lane.copy(score = 79_999, food = Food(Cell(4, 5), Fruit.CHERRY)))
        time = 480
        model.simulation.advanceFrame(time)
        assertEquals(GameScreen.VICTORY, model.screen)
        assertEquals(80_399L, model.game!!.score)
        model.pause()
        val restored = model(null)
        restored.resume()
        assertEquals(GameScreen.VICTORY, restored.screen)
        assertTrue(restored.game!!.fruitCounts.all { it == 1L })
        restored.nextRound()
        assertEquals(1L, restored.game!!.completedRounds)
        repeat(8) {
            time += restored.game!!.stepMillis
            restored.simulation.advanceFrame(time)
        }
        assertTrue(restored.game!!.gameOver)
        val reopened = model(null)
        assertEquals(1, reopened.results.size)
        assertEquals(restored.results, reopened.results)
        assertEquals(restored.game!!.score, reopened.results.single().score)
    }
}
