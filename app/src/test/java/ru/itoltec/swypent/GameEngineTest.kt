package ru.itoltec.swypent

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    private val engine = GameEngine(Random(4))

    @Test fun rapidTurnsCommitInOrderEvenWhenEndingOppositeTheOriginalDirection() {
        val starting = engine.newGame(1).copy(food = Food(Cell(0, 0), Fruit.APPLE))
        assertNull(engine.turn(starting, Direction.LEFT))
        val up = requireNotNull(engine.turn(starting, Direction.UP))
        assertNull(engine.turn(up, Direction.DOWN))
        val two = requireNotNull(engine.turn(up, Direction.LEFT))
        assertNull(engine.turn(two, Direction.DOWN))
        val first = engine.step(two)
        assertEquals(starting.body.first().move(Direction.UP), first.body.first())
        assertEquals(Direction.UP, first.direction)
        assertEquals(Direction.LEFT, engine.step(first).direction)
    }

    @Test fun tailVacatesButOtherBodyCellsAndWallsEndTheGame() {
        val loop = GameState(listOf(Cell(1, 1), Cell(1, 2), Cell(0, 2), Cell(0, 1)),
            Direction.UP, food = Food(Cell(4, 4), Fruit.APPLE))
        val towardTail = requireNotNull(engine.turn(loop, Direction.LEFT))
        assertEquals(Cell(0, 1), engine.step(towardTail).body.first())
        val longer = towardTail.copy(body = loop.body + Cell(0, 0))
        assertTrue(engine.step(longer).gameOver)
        val towardWall = GameState(listOf(Cell(0, 1), Cell(1, 1), Cell(2, 1)),
            Direction.LEFT, food = Food(Cell(4, 4), Fruit.APPLE))
        val crashed = engine.step(towardWall, manual = true)
        assertTrue(crashed.gameOver)
        assertEquals(0L, crashed.score)
    }

    @Test fun foodIsSeparateFromCollectionAndOnlySuccessfulManualMovementAddsOne() {
        val state = engine.newGame(1)
        val head = state.body.first().move(state.direction)
        val ate = engine.step(state.copy(food = Food(head, Fruit.APPLE)))
        assertEquals(4, ate.body.size)
        assertEquals(400L, ate.score)
        assertEquals(0, ate.roundFruits)
        assertFalse(requireNotNull(ate.food).cell in ate.body)
        val away = state.copy(food = Food(Cell(0, 0), Fruit.APPLE))
        assertEquals(0L, engine.step(away).score)
        assertEquals(1L, engine.step(away, manual = true).score)
    }

    @Test fun fullBoardTerminatesWithNoFoodAndPreservesPoints() {
        val path = serpentine()
        val food = Food(path.last(), Fruit.CHERRY)
        val before = GameState(path.dropLast(1).reversed(), Direction.LEFT, food = food, eaten = 236)
        val full = engine.step(before)
        assertTrue(full.gameOver)
        assertTrue(full.boardFull)
        assertNull(full.food)
        assertEquals(BoardGeometry.CAPACITY, full.body.size)
        assertEquals(9600L, full.score)
    }

    @Test fun playableRouteReachesFirstAwardAndFullRoundAtLevelOne() {
        val path = serpentine()
        var game = GameState(path.take(3).reversed())
        for ((index, cell) in path.drop(3).withIndex()) {
            val direction = Direction.entries.single { game.body.first().move(it) == cell }
            game = engine.step(requireNotNull(engine.turn(game, direction)).copy(food = Food(cell, Fruit.BANANA)))
            assertFalse(game.gameOver)
            when (index + 1) {
                17 -> assertEquals(0, game.roundFruits)
                18 -> assertEquals(1, game.roundFruits)
                58 -> assertFalse(game.victoryPending)
                59 -> break
            }
        }
        assertEquals(81_600L, game.score)
        assertEquals(59, game.eaten)
        assertEquals(8, game.roundFruits)
        assertTrue(game.victoryPending)
        val next = engine.nextRound(game)
        assertEquals(1L, next.completedRounds)
        assertEquals(3, next.body.size)
        assertEquals(0, next.roundFruits)
        assertEquals(game.stepMillis, next.stepMillis)
        assertEquals(game.score, next.score)
        assertEquals(game.fruitCounts, next.fruitCounts)
    }

    @Test fun oneAwardCanCrossSeveralThresholdsAndCarryTheExcess() {
        val base = engine.newGame(1)
        val atHead = Food(base.body.first().move(base.direction), Fruit.PEAR)
        val state = base.copy(food = atHead, score = 79_999, eaten = 990)
        val won = engine.step(state)
        assertEquals(119_999L, won.score)
        assertEquals(12L - 1, fruitCount(won.score))
        val next = engine.nextRound(won)
        assertEquals(3, next.roundFruits)
        assertEquals(2L, fruitQuantity(next.score, Fruit.GRAPES))
        assertEquals(1L, fruitQuantity(next.score, Fruit.APPLE))
    }

    private fun serpentine(): List<Cell> = (0 until BoardGeometry.HEIGHT).flatMap { row ->
        val columns = 0 until BoardGeometry.WIDTH
        (if (row % 2 == 0) columns.toList() else columns.reversed().toList()).map { Cell(it, row) }
    }
}
