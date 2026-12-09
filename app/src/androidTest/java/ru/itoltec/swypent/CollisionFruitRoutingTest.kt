package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.FeedbackEvent
import ru.itoltec.swypent.audio.GameFeedback
import ru.itoltec.swypent.board.CollisionImpactKind
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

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
                val cascade = state.body.size.takeIf { motion }
                assertEquals(listOf(Triple("COLLISION", true, false)),
                    events(state, motion = motion, expectedCascadeLength = cascade))
            }
        }
    }

    @Test fun longWallAndSelfCollisionsStartOneCascadeAndStopAtTheLossScreen() {
        val longBody = (0 until BoardGeometry.HEIGHT).flatMap { row ->
            val columns = if (row % 2 == 0) 0 until BoardGeometry.WIDTH else BoardGeometry.WIDTH - 1 downTo 0
            columns.map { Cell(it, row) }
        }.dropLast(1)
        val wallHit = GameState(longBody, direction = Direction.LEFT)
        val selfHit = wallHit.copy(turns = listOf(Direction.DOWN))
        for ((state, kind) in listOf(wallHit to CollisionImpactKind.WALL, selfHit to CollisionImpactKind.SELF)) {
            var now = 1000L
            val feedback = RecordingFeedback()
            val model = GameViewModel(app, state, { now }, false, feedback = feedback, animationsEnabled = { true })
            model.options.setSound(true)
            model.input.tap()
            assertEquals(kind, model.collisionImpact?.kind)
            assertEquals(listOf("COLLISION", "cascade"), feedback.order)
            assertEquals(listOf(state.body.size), feedback.cascadeLengths)
            assertEquals(0L, checkNotNull(feedback.cascadeClock).invoke())

            now += 239L
            model.simulation.advanceFrame(now)
            assertEquals(239L, checkNotNull(feedback.cascadeClock).invoke())
            now += 600L
            model.simulation.advanceFrame(now)
            assertEquals(GameScreen.COLLISION, model.screen)
            assertEquals(0, feedback.cascadeStops)
            now++
            model.simulation.advanceFrame(now)
            assertEquals(GameScreen.GAME_OVER, model.screen)
            assertEquals(1, feedback.cascadeStops)
            assertEquals(listOf("COLLISION", "cascade"), feedback.order)
        }
    }

    @Test fun mutingAndReturningFromTheBackgroundNeverReplayTheCascade() {
        var now = 1000L
        val feedback = RecordingFeedback()
        val model = GameViewModel(app, wall, { now }, false, feedback = feedback, animationsEnabled = { true })
        model.options.setSound(true)
        model.input.tap()
        now += 260L
        model.simulation.advanceFrame(now)
        model.options.setSound(false)
        assertEquals(1, feedback.soundStops)
        model.options.setSound(true)
        model.onBackground()
        assertEquals(1, feedback.cascadeStops)
        model.onForeground()
        model.simulation.advanceFrame(now + 1000L)
        assertEquals(GameScreen.GAME_OVER, model.screen)
        assertEquals(listOf("COLLISION", "cascade"), feedback.order)
    }

    @Test fun disablingMotionDuringTheCascadeStopsItAndDoesNotReplay() {
        var motion = true
        var now = 1000L
        val feedback = RecordingFeedback()
        val model = GameViewModel(app, self, { now }, false, feedback = feedback, animationsEnabled = { motion })
        model.options.setSound(true)
        model.input.tap()
        now += 260L
        model.simulation.advanceFrame(now)
        motion = false
        model.simulation.advanceFrame(now)
        assertEquals(GameScreen.GAME_OVER, model.screen)
        assertEquals(1, feedback.cascadeStops)
        motion = true
        model.simulation.advanceFrame(now + 1000L)
        assertEquals(listOf("COLLISION", "cascade"), feedback.order)
    }

    @Test fun ordinaryFruitRetainsVibrationAndMuteStillGatesSound() {
        assertEquals(listOf(Triple("FRUIT", true, true)), events(pickup))
        assertEquals(listOf(Triple("FRUIT", false, true)), events(pickup, sound = false))
        assertEquals(listOf(Triple("COLLISION", false, false)), events(wall, sound = false))
    }

    @Test fun oldRoundBoundaryIsAnOrdinaryPickupAndFullBoardHasNoCollision() {
        val nearBoundary = pickup.copy(score = 80_000L - GameRules.fruitPoints(1))
        assertEquals(listOf(Triple("FRUIT", true, true)), events(nearBoundary))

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
        val nearBoundary = ordinary.copy(score = 79_999L)
        assertTrue(events(nearBoundary).isEmpty())
    }

    @Test fun restoredLossDoesNotReplayTheCollisionCue() {
        assertEquals(listOf(Triple("COLLISION", true, false)), events(wall, expectedCascadeLength = wall.body.size))
        val feedback = RecordingFeedback()
        val restored = GameViewModel(app, null, { 3000L }, false, feedback = feedback)
        assertTrue(checkNotNull(restored.game).gameOver)
        restored.resume()
        restored.simulation.advanceFrame(4000L)
        assertTrue(feedback.order.isEmpty())
    }

    private fun events(
        state: GameState,
        sound: Boolean = true,
        motion: Boolean = true,
        manual: Boolean = true,
        expectedCascadeLength: Int? = null,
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
        assertEquals(listOfNotNull(expectedCascadeLength), feedback.cascadeLengths)
        return feedback.calls
    }

    private class RecordingFeedback : GameFeedback {
        val calls = mutableListOf<Triple<String, Boolean, Boolean>>()
        val order = mutableListOf<String>()
        val cascadeLengths = mutableListOf<Int>()
        var cascadeClock: (() -> Long)? = null
        var cascadeStops = 0
        var soundStops = 0

        override fun play(event: FeedbackEvent, sound: Boolean, vibration: Boolean) {
            calls += Triple(event.name, sound, vibration)
            order += event.name
        }

        override fun playCollisionCascade(segmentCount: Int, elapsedMillis: () -> Long) {
            cascadeLengths += segmentCount
            cascadeClock = elapsedMillis
            order += "cascade"
        }

        override fun stopCollisionCascade() { cascadeStops++ }
        override fun stopSound() { soundStops++ }
        override fun stop() = Unit
        override fun release() = Unit
    }
}
