package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.board.snakeRotation
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class ResponsiveTurnTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val engine = GameEngine()

    @Test fun acceptedSwipeStartsTurningBeforeTheNextGridStep() {
        for (level in listOf(1, 15)) {
            for (phase in listOf(.15, .5, .99)) {
                val start = engine.newGame(level).copy(food = Food(Cell(0, 0), Fruit.APPLE))
                val round = Round(start)
                round.tick()
                val straight = round.state
                round.now += (straight.stepMillis * phase).toLong()
                val before = round.pose
                assertTrue(round.model.input.turn(Direction.UP))
                val first = round.pose
                assertTrue("The head should already be turning at level $level, phase $phase",
                    first.headAngle() in 0f..<Direction.RIGHT.snakeRotation)
                assertEquals(straight.body, round.state.body)
                assertEquals(before.centerX(0), first.centerX(0), EPSILON)
                assertEquals(before.centerY(0), first.centerY(0), EPSILON)

                round.now = 2 * start.stepMillis
                val atCorner = round.pose
                val rowCenter = straight.body.first().y + .5f
                if (phase < .99) assertTrue(atCorner.centerY(0) < rowCenter)
                else assertEquals(rowCenter, atCorner.centerY(0), EPSILON)
                val headX = atCorner.centerX(0)
                val headY = atCorner.centerY(0)
                val headAngle = atCorner.headAngle()

                round.tick(2)
                assertEquals(straight.body.first().move(Direction.UP), round.state.body.first())
                assertEquals(headX, round.pose.centerX(0), .025f)
                assertEquals(headY, round.pose.centerY(0), .025f)
                assertEquals(headAngle, round.pose.headAngle(), 2f)
                round.now = 3 * start.stepMillis
                val tailing = round.model.sampledMovement
                val bodyCell = round.state.body[1]
                assertEquals(headX, tailing?.centerX(1) ?: bodyCell.x + .5f, EPSILON)
                assertEquals(headY, tailing?.centerY(1) ?: bodyCell.y + .5f, EPSILON)
            }
        }
    }

    @Test fun rejectedTurnLeavesPoseAloneAndBufferedTurnsKeepTheirOrder() {
        val start = engine.newGame(1).copy(food = Food(Cell(0, 0), Fruit.APPLE))
        val round = Round(start)
        round.tick()
        round.now += 20
        assertFalse(round.model.input.turn(Direction.LEFT))
        assertEquals(Direction.RIGHT.snakeRotation, round.pose.headAngle(), EPSILON)
        assertTrue(round.model.input.turn(Direction.UP))
        val firstPreview = round.pose.headAngle()
        assertTrue(round.model.input.turn(Direction.LEFT))
        assertFalse(round.model.input.turn(Direction.DOWN))
        assertEquals(firstPreview, round.pose.headAngle(), EPSILON)
        round.tick(2)
        assertEquals(Direction.UP, round.state.direction)
        round.tick(3)
        assertEquals(Direction.LEFT, round.state.direction)
    }

    @Test fun earlySwipeFromRestDoesNotMoveTheGridOrCollectFood() {
        val start = engine.newGame(1)
        val target = start.body.first().move(Direction.UP)
        val round = Round(start.copy(food = Food(target, Fruit.APPLE)))
        assertTrue(round.model.input.turn(Direction.UP))
        assertTrue(round.pose.headAngle() < Direction.RIGHT.snakeRotation)
        assertEquals(start.body.first().y + .5f, round.pose.centerY(0), EPSILON)
        assertEquals(0L, round.state.score)
        round.tick()
        assertEquals(target, round.state.body.first())
        assertEquals(start.body.size + 1, round.state.body.size)
        assertEquals(GameRules.fruitPoints(start.level).toLong(), round.state.score)
    }

    @Test fun aTurnIntoTheWallOrBodyKeepsTheApproachOnTheCommittedEdge() {
        val bodies = listOf(
            listOf(Cell(4, 0), Cell(3, 0), Cell(2, 0)),
            listOf(Cell(4, 2), Cell(4, 1), Cell(5, 1), Cell(6, 1), Cell(6, 2)),
        )
        for (body in bodies) {
            val start = GameState(body, food = Food(Cell(0, 5), Fruit.APPLE))
            val round = Round(start)
            round.tick()
            round.now += 10
            assertTrue(round.model.input.turn(Direction.UP))
            round.now = 2 * start.stepMillis
            assertEquals(body.first().y + .5f, round.pose.centerY(0), EPSILON)
            round.tick(2)
            assertTrue(round.state.gameOver)
            assertEquals(GameScreen.COLLISION, round.model.screen)
            assertNull(round.model.sampledMovement)
        }
    }

    private inner class Round(private val start: GameState) {
        var now = 0L
        val model = GameViewModel(app, start, { now }, false, animationsEnabled = { true })
        val state get() = checkNotNull(model.game)
        val pose get() = checkNotNull(model.sampledMovement)

        fun tick(step: Int = 1) {
            now = step * start.stepMillis
            model.simulation.advanceFrame()
        }
    }

    companion object { private const val EPSILON = .001f }
}
