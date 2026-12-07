package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.test.filters.SdkSuppress
import java.io.File
import ru.itoltec.swypent.ui.theme.SwypentTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SnakeLifecycleTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private var time = 0L
    private val lane = GameState(listOf(Cell(3, 5), Cell(2, 5), Cell(1, 5)),
        food = Food(Cell(0, 0), Fruit.PEAR))

    private fun model(state: GameState? = lane) = GameViewModel(app, state, { time }, false)
    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test fun heldGameAreaSwipeQueuesThirdBendAfterMovementTick() {
        compose.mainClock.autoAdvance = false
        val model = compose.runOnIdle {
            time = compose.mainClock.currentTime
            model()
        }
        compose.setContent { SwypentApp(model) {} }
        val field = compose.onNodeWithTag("gameArea")
        val stepMillis = lane.stepMillis
        // Start the drag late enough for the first movement tick to precede the hold deadline.
        compose.mainClock.advanceTimeBy(320)
        field.performTouchInput {
            val upPoint = Offset(center.x, center.y - height * .2f)
            val leftPoint = Offset(center.x - width * .2f, upPoint.y)
            down(center)
            moveTo(upPoint, 40)
            moveTo(leftPoint, 40)
        }
        compose.runOnIdle {
            assertEquals(listOf(Direction.UP, Direction.LEFT), model.game!!.turns)
            assertEquals(lane.body, model.game!!.body)
            time += stepMillis
            model.simulation.advanceFrame(time)
            assertEquals(listOf(Direction.LEFT), model.game!!.turns)
            assertEquals(Direction.UP, model.game!!.direction)
            assertEquals(Cell(3, 4), model.game!!.body.first())
        }
        // Keep the same pointer down; once one buffered turn is consumed, the third bend fits.
        compose.mainClock.advanceTimeBy(time - compose.mainClock.currentTime)
        field.performTouchInput { moveTo(Offset(center.x - width * .2f, center.y), 40) }
        compose.runOnIdle {
            assertEquals(listOf(Direction.LEFT, Direction.DOWN), model.game!!.turns)
        }
        field.performTouchInput { up() }
        compose.runOnIdle {
            time += stepMillis
            model.simulation.advanceFrame(time)
            assertEquals(listOf(Direction.DOWN), model.game!!.turns)
            assertEquals(Direction.LEFT, model.game!!.direction)
            assertEquals(Cell(2, 4), model.game!!.body.first())
            time += stepMillis
            model.simulation.advanceFrame(time)
            assertTrue(model.game!!.turns.isEmpty())
            assertEquals(Direction.DOWN, model.game!!.direction)
            assertEquals(Cell(2, 5), model.game!!.body.first())
        }
    }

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
        assertEquals(0L, model.game!!.score)
        time = 480
        model.simulation.advanceFrame(time)
        assertEquals(Cell(5, 5), model.game!!.body.first())
        assertEquals(0L, model.game!!.score)
    }

    @Test fun swipeContinuationBoostSurvivesSecondTurnAndReleaseUsesNewLevelTempo() = onMain {
        val model = model(lane.copy(eaten = 4, food = Food(Cell(3, 4), Fruit.CHERRY)))
        model.input.pointerDown(0f, 0f, time)
        time = 20
        model.input.pointerMove(0f, -26f, time)
        time = 60
        model.input.pointerMove(0f, -52f, time)
        time = 80
        model.input.pointerMove(-26f, -52f, time)
        assertEquals(listOf(Direction.UP, Direction.LEFT), model.game!!.turns)

        time = 362
        model.simulation.advanceFrame(time)
        assertEquals(lane.body, model.game!!.body)
        time = 363
        model.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), model.game!!.body.first())
        assertEquals(2, model.game!!.level)
        assertEquals(listOf(Direction.LEFT), model.game!!.turns)

        model.input.pointerUp(-26f, -52f, time)
        time = 792
        model.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), model.game!!.body.first())
        time = 793
        model.simulation.advanceFrame(time)
        assertEquals(Cell(2, 4), model.game!!.body.first())
        assertTrue(model.game!!.turns.isEmpty())
    }

    @Test fun bendOnReleaseEndsBoostEvenIfTheHoldDeadlineWasPending() = onMain {
        val model = model()
        model.input.pointerDown(0f, 0f, time)
        model.input.pointerMove(0f, -26f, time)
        time = 400
        model.input.pointerUp(-26f, -26f, time)
        assertEquals(listOf(Direction.UP, Direction.LEFT), model.game!!.turns)

        time = 441
        model.simulation.advanceFrame(time)
        assertEquals(lane.body, model.game!!.body)
        time = 442
        model.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), model.game!!.body.first())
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

    @Test fun thresholdStepKeepsQueuedTurnAndContinueUsesNewDeadline() {
        val before = lane.copy(score = 1600, eaten = 4, food = Food(Cell(3, 4), Fruit.CHERRY),
            turns = listOf(Direction.UP, Direction.LEFT))
        val model = model(before)
        val displayedModel = mutableStateOf(model)
        compose.setContent { SwypentApp(displayedModel.value) {} }
        val counter = compose.onNodeWithTag("fruitsEaten").assertIsDisplayed()
        counter.assertContentDescriptionEquals("Съедено фруктов: 4")
        compose.runOnIdle {
            time = 480
            model.simulation.advanceFrame()
            assertEquals(Cell(3, 4), model.game!!.body.first())
            assertEquals(listOf(Direction.LEFT), model.game!!.turns)
            assertEquals(2000L, model.game!!.score)
        }
        counter.assertContentDescriptionEquals("Съедено фруктов: 5")
        val restored = compose.runOnIdle {
            time = 500
            model.pause()
            time = 1000
            val restored = model(null)
            restored.resume()
            displayedModel.value = restored
            restored
        }
        counter.assertContentDescriptionEquals("Съедено фруктов: 5")
        compose.runOnIdle {
            restored.simulation.advanceFrame(1409)
            assertEquals(Cell(3, 4), restored.game!!.body.first())
            restored.simulation.advanceFrame(1410)
            assertEquals(Cell(2, 4), restored.game!!.body.first())
        }
    }

    @SdkSuppress(minSdkVersion = 26)
    @Test fun captureNormalStartAcrossFirstLevelTransition() {
        val engine = GameEngine(kotlin.random.Random(32))
        val frame = mutableStateOf(engine.newGame(1))
        val model = model(frame.value)
        val evidence = File(app.cacheDir, "ticket-32").apply { check(isDirectory || mkdirs()) }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SwypentTheme(darkTheme = true, dynamicColor = false) { GameContent(model, frame.value) }
        }
        for (fruit in 1..6) {
            compose.runOnIdle {
                val before = frame.value
                val nextCell = before.body.first().move(before.direction)
                frame.value = engine.step(before.copy(food = Food(nextCell, Fruit.CHERRY)))
            }
            compose.mainClock.advanceTimeByFrame()
            if (fruit >= 4) {
                compose.mainClock.advanceTimeByFrame()
                val image = compose.onRoot().captureToImage().asAndroidBitmap()
                File(evidence, "fruit-$fruit.png").outputStream().use {
                    check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
        assertEquals(2800L, frame.value.score)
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
