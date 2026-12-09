package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class CollisionLifecycleTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private var time = 0L
    private val wall = GameState(listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)),
        food = Food(Cell(0, 0), Fruit.PEAR))

    @Test fun fatalManualStepKeepsFrozenBoardUntilImpactCompletes() = onMain {
        val model = model()
        time = 30L
        model.input.tap()
        assertEquals(GameScreen.COLLISION, model.screen)
        assertEquals(wall.body, model.game!!.body)
        assertEquals(wall.score, model.game!!.score)
        val result = model.results.single()
        assertEquals(30L, result.durationMillis)
        assertEquals(model.game, model(state = null).game)
        time += 839L
        model.simulation.advanceFrame(time)
        assertEquals(GameScreen.COLLISION, model.screen)
        assertFalse(model.input.turn(Direction.UP))
        model.input.tap()
        assertEquals(839L, model.collisionElapsedMs)
        time++
        model.simulation.advanceFrame(time)
        assertEquals(GameScreen.GAME_OVER, model.screen)
        assertNull(model.collisionImpact)
        assertEquals(wall.body, model.game!!.body)
        assertEquals(listOf(result), model.results)
    }

    @Test fun overdueBufferedFatalTickCanRestoreWithoutReplay() = onMain {
        val nearTop = wall.copy(body = listOf(Cell(5, 0), Cell(4, 0), Cell(3, 0)))
        val model = model(nearTop)
        assertTrue(model.input.turn(Direction.UP))
        time = 700L
        model.simulation.advanceFrame(time)
        assertEquals(GameScreen.COLLISION, model.screen)
        assertEquals(0L, model.collisionElapsedMs)
        assertEquals(Direction.UP, model.collisionImpact?.heading)
        assertTrue(model.game!!.turns.isEmpty())
        assertEquals(nearTop.stepMillis, model.results.single().durationMillis)
        val restored = model(state = null)
        assertEquals(GameScreen.MENU, restored.screen)
        assertNull(restored.collisionImpact)
        assertEquals(model.game, restored.game)
        assertEquals(model.results, restored.results)
        restored.resume()
        assertEquals(GameScreen.MENU, restored.screen)
    }

    @Test fun recordRouteSurvivesBackAndBackgroundDuringImpact() = onMain {
        val record = model(wall.copy(score = 12L))
        record.input.tap()
        assertEquals(GameScreen.COLLISION, record.screen)
        assertTrue(record.requestRecordName)
        record.navigation.back()
        assertEquals(GameScreen.RECORD, record.screen)
        record.statistics.saveRecordName("Impact")
        assertEquals(GameScreen.GAME_OVER, record.screen)
        assertEquals("Impact", record.results.single().name)

        val ordinary = model()
        ordinary.input.tap()
        assertEquals(GameScreen.COLLISION, ordinary.screen)
        val persisted = ordinary.results
        ordinary.onBackground()
        ordinary.onForeground()
        time = 1_000L
        ordinary.simulation.advanceFrame(time)
        assertEquals(GameScreen.GAME_OVER, ordinary.screen)
        assertNull(ordinary.collisionImpact)
        assertEquals(persisted, ordinary.results)
    }

    @Test fun disabledMotionOpensTheExistingResultImmediately() = onMain {
        var motion = false
        val direct = model(animationsEnabled = { motion })
        direct.input.tap()
        assertEquals(GameScreen.GAME_OVER, direct.screen)
        assertNull(direct.collisionImpact)

        motion = true
        val record = model(wall.copy(score = 12L), animationsEnabled = { motion })
        record.input.tap()
        assertEquals(GameScreen.COLLISION, record.screen)
        motion = false
        record.simulation.advanceFrame(time)
        assertEquals(GameScreen.RECORD, record.screen)
        assertNull(record.collisionImpact)
        assertTrue(record.requestRecordName)
    }

    private fun model(state: GameState? = wall, animationsEnabled: () -> Boolean = { true }) =
        GameViewModel(app, state, { time }, false, animationsEnabled = animationsEnabled)

    private fun onMain(block: () -> Unit) {
        var outcome: Result<Unit>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { outcome = runCatching(block) }
        checkNotNull(outcome).getOrThrow()
    }
}
