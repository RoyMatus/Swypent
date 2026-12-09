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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameSession
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.game.SessionStore
import ru.itoltec.swypent.game.control.GameTimer
import ru.itoltec.swypent.game.control.GestureConfig
import ru.itoltec.swypent.screens.play.GameContent
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class SnakeLifecycleTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private var time = 0L
    private val lane = GameState(listOf(Cell(3, 5), Cell(2, 5), Cell(1, 5)),
        food = Food(Cell(0, 0), Fruit.PEAR))

    private fun model(state: GameState? = lane) = GameViewModel(app, state, { time }, false)
    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private inner class ControlledGameTimer : GameTimer {
        var deadline: Long? = null
            private set
        private var pending: (() -> Unit)? = null

        override fun schedule(delayMillis: Long, action: () -> Unit) {
            deadline = time + delayMillis
            pending = action
        }

        override fun cancel() {
            deadline = null
            pending = null
        }

        fun runNext() {
            time = checkNotNull(deadline)
            val action = checkNotNull(pending)
            cancel()
            action()
        }
    }

    @Test fun heldGameAreaSwipeQueuesThirdBendAfterMovementTick() {
        compose.mainClock.autoAdvance = false
        val model = compose.runOnIdle {
            time = compose.mainClock.currentTime
            model()
        }
        compose.setContent { SwypentApp(model) {} }
        val field = compose.onNodeWithTag("gameArea")
        val stepMillis = lane.stepMillis
        // Each bend crosses the swipe threshold once. This test exercises the turn queue.
        val dragDistance = (GestureConfig().swipeDistance + 5f) * app.resources.displayMetrics.density
        // Start the drag late enough for the first movement tick to precede the hold deadline.
        compose.mainClock.advanceTimeBy(320)
        field.performTouchInput {
            val upPoint = Offset(center.x, center.y - dragDistance)
            val leftPoint = Offset(center.x - dragDistance, upPoint.y)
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
        field.performTouchInput { moveTo(Offset(center.x - dragDistance, center.y), 40) }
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

    @Test fun stationaryHoldSchedulesTheFirstBoostAndKeepsSingleStepsThroughALevelChange() = onMain {
        val timer = ControlledGameTimer()
        val before = GameState(
            body = listOf(Cell(3, 1), Cell(2, 1), Cell(1, 1)),
            food = Food(Cell(4, 1), Fruit.CHERRY),
            score = 1600,
            eaten = 4
        )
        val model = GameViewModel(app, before, { time }, false, timer = timer)

        model.input.pointerDown(0f, 0f, time)
        assertEquals(300L, timer.deadline)
        timer.runNext()
        assertEquals(before, model.game)
        assertEquals(344L, timer.deadline)
        timer.runNext()
        assertEquals(Cell(4, 1), model.game!!.body.first())
        assertEquals(Direction.RIGHT, model.game!!.direction)
        assertEquals(2000L, model.game!!.score)
        assertEquals(2, model.game!!.level)
        assertEquals(447L, timer.deadline)

        time += 5
        model.input.pointerMove(0f, -26f, time)
        time += 5
        model.input.pointerMove(0f, -52f, time)
        assertEquals(listOf(Direction.UP), model.game!!.turns)
        assertEquals(447L, timer.deadline)
        timer.runNext()
        assertEquals(Cell(4, 0), model.game!!.body.first())
        assertEquals(Direction.UP, model.game!!.direction)
        assertEquals(550L, timer.deadline)

        model.input.pointerUp(0f, -52f, time)
        assertEquals(877L, timer.deadline)
        val beforeCollision = checkNotNull(model.game)
        timer.runNext()
        assertTrue(model.game!!.gameOver)
        assertEquals(beforeCollision.body, model.game!!.body)
        assertEquals(Direction.UP, model.game!!.direction)
        assertEquals(beforeCollision.score, model.game!!.score)
    }

    @Test fun releasingBeforeActivationAndCancelingActiveStationaryHoldRestoreTheNormalSchedule() = onMain {
        val timer = ControlledGameTimer()
        val model = GameViewModel(app, lane, { time }, false, timer = timer)

        model.input.pointerDown(0f, 0f, time)
        assertEquals(300L, timer.deadline)
        time = 299
        model.input.pointerUp(0f, 0f, time)
        assertEquals(lane, model.game)
        assertEquals(480L, timer.deadline)
        timer.runNext()

        model.input.pointerDown(0f, 0f, time)
        assertEquals(780L, timer.deadline)
        timer.runNext()
        timer.runNext()
        val beforeCancel = checkNotNull(model.game)
        assertEquals(Cell(5, 5), beforeCancel.body.first())
        assertEquals(time + 115L, timer.deadline)

        model.input.cancelGesture()
        assertEquals(beforeCancel, model.game)
        assertEquals(time + lane.stepMillis, timer.deadline)
        timer.runNext()
        assertEquals(Cell(6, 5), model.game!!.body.first())
        assertEquals(Direction.RIGHT, model.game!!.direction)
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

        time = 160
        model.simulation.advanceFrame(time)
        assertEquals(lane.body, model.game!!.body)
        time = 161
        model.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), model.game!!.body.first())
        assertEquals(2, model.game!!.level)
        assertEquals(listOf(Direction.LEFT), model.game!!.turns)

        time = 263
        model.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), model.game!!.body.first())
        time = 264
        model.simulation.advanceFrame(time)
        assertEquals(Cell(2, 4), model.game!!.body.first())
        assertTrue(model.game!!.turns.isEmpty())

        model.input.pointerUp(-26f, -52f, time)
        time = 693
        model.simulation.advanceFrame(time)
        assertEquals(Cell(2, 4), model.game!!.body.first())
        time = 694
        model.simulation.advanceFrame(time)
        assertEquals(Cell(1, 4), model.game!!.body.first())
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

    @Test fun inactiveLifecycleCallbacksDoNotTraverseTheFrozenBoardAgain() = onMain {
        var cellReads = 0
        val body = object : AbstractList<Cell>() {
            override val size get() = lane.body.size
            override fun get(index: Int): Cell {
                cellReads++
                return lane.body[index]
            }
        }
        val model = model(lane.copy(body = body))
        time = 123
        model.onWindowFocusChanged(false)
        val saved = checkNotNull(SessionStore(GameStorage.sessionPreferences(app)).read())
        assertEquals(lane, saved.state)
        assertEquals(time, saved.playedMillis)
        assertEquals(lane.stepMillis - time, saved.remainingMillis)

        cellReads = 0
        model.onBackground()
        model.onBackground()
        model.navigation.menu()
        assertEquals(0, cellReads)
    }

    @Test fun thresholdStepKeepsQueuedTurnAndContinueUsesNewDeadline() {
        val before = lane.copy(score = 1600, eaten = 4, food = Food(Cell(3, 4), Fruit.CHERRY),
            turns = listOf(Direction.UP, Direction.LEFT))
        val model = model(before)
        val displayedModel = mutableStateOf(model)
        compose.setContent { SwypentApp(displayedModel.value) {} }
        val score = compose.onNodeWithTag("score").assertIsDisplayed()
        score.assertContentDescriptionEquals("Очки 1600")
        compose.runOnIdle {
            time = 480
            model.simulation.advanceFrame()
            assertEquals(Cell(3, 4), model.game!!.body.first())
            assertEquals(listOf(Direction.LEFT), model.game!!.turns)
            assertEquals(2000L, model.game!!.score)
        }
        score.assertContentDescriptionEquals("Очки 2000")
        val restored = compose.runOnIdle {
            time = 500
            model.pause()
            time = 1000
            val restored = model(null)
            restored.resume()
            displayedModel.value = restored
            restored
        }
        score.assertContentDescriptionEquals("Очки 2000")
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

    @Test fun continueRestoresLegacySaveAtTheOldRoundBoundary() = onMain {
        val store = SessionStore(GameStorage.sessionPreferences(app))
        val saved = lane.copy(score = 160_399L, eaten = 55, completedRounds = 1, turns = listOf(Direction.UP))
        val previous = GameSession("legacy-round-boundary", saved, 4_800L, 175L, 180_000L)
        store.write(previous)

        val restored = model(null)
        restored.resume()

        assertEquals(GameScreen.PLAYING, restored.screen)
        assertEquals(previous, store.read())
        time = 174L
        restored.simulation.advanceFrame(time)
        assertEquals(saved, restored.game)

        time = 175L
        restored.simulation.advanceFrame(time)
        assertEquals(Cell(3, 4), restored.game!!.body.first())
        assertEquals(saved.score, restored.game!!.score)
        assertEquals(saved.eaten, restored.game!!.eaten)
        assertEquals(previous.id, store.read()?.id)
        assertEquals(previous.recordAtStart, store.read()?.recordAtStart)
    }

    @Test fun onlyLossStrictlyAboveThePreRunBestShowsTheRecordScreen() = onMain {
        val resultStore = ResultStore(GameStorage.preferences(app))
        val wall = lane.copy(body = listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)))
        val best = GameResult("previous-best", 1L, "Игрок", 1_000L, 5, 1, 200L)

        for (score in listOf(999L, 1_000L, 1_001L)) {
            resultStore.write(listOf(best))
            time = 0L
            val run = GameViewModel(app, wall.copy(score = score), { time }, false, animationsEnabled = { false })
            assertEquals(GameScreen.PLAYING, run.screen)
            assertEquals(best.score, run.record)

            time = wall.stepMillis
            run.simulation.advanceFrame(time)
            val beaten = score > best.score
            assertEquals(if (beaten) GameScreen.RECORD else GameScreen.GAME_OVER, run.screen)
            assertEquals(beaten, run.requestRecordName)
            assertEquals(maxOf(best.score, score), run.record)

            val reopened = model(null)
            assertEquals(GameScreen.MENU, reopened.screen)
            assertEquals(run.results, reopened.results)
            assertEquals(2, reopened.results.size)
            assertEquals(score, reopened.results.first().score)
        }
    }

    @Test fun fillingTheBoardEndsTheRunWithoutCollisionOrLossRecordPrompt() = onMain {
        val path = (0 until BoardGeometry.HEIGHT).flatMap { row ->
            val columns = (0 until BoardGeometry.WIDTH).toList()
            (if (row % 2 == 0) columns else columns.reversed()).map { Cell(it, row) }
        }
        val before = GameState(path.dropLast(1).reversed(), Direction.LEFT,
            food = Food(path.last(), Fruit.CHERRY), score = 80_000L, eaten = 236)
        val run = model(before)
        time = before.stepMillis
        run.simulation.advanceFrame(time)

        assertTrue(run.game!!.boardFull)
        assertNull(run.collisionImpact)
        assertEquals(GameScreen.GAME_OVER, run.screen)
        assertEquals(before.score + GameRules.fruitPoints(before.level), run.results.single().score)
    }
}
