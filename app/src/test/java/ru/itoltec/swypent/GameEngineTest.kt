package ru.itoltec.swypent

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    @Test fun upcomingFoodUsesOnlyTheNextLegalStep() {
        val engine = GameEngine()
        val start = GameState(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)))
        val straight = Food(Cell(6, 5), Fruit.APPLE)
        val above = Food(Cell(5, 4), Fruit.PEAR)
        assertEquals(straight, engine.upcomingFood(start.copy(food = straight)))
        assertNull(engine.upcomingFood(start.copy(food = above)))
        val turningUp = start.copy(food = above, turns = listOf(Direction.UP, Direction.LEFT))
        val turningDown = turningUp.copy(turns = listOf(Direction.DOWN, Direction.RIGHT))
        assertEquals(above, engine.upcomingFood(turningUp))
        assertNull(engine.upcomingFood(turningDown))
        assertNull(engine.upcomingFood(start.copy(food = straight, gameOver = true)))
        val occupied = Food(start.body.last(), Fruit.PEAR)
        val loop = start.copy(body = listOf(Cell(3, 4), Cell(4, 4), Cell(4, 5), start.body.last()),
            direction = Direction.LEFT, turns = listOf(Direction.DOWN), food = occupied)
        assertNull(engine.upcomingFood(loop))
    }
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

    @Test fun foodIsSeparateFromCollectionAndManualMovementAddsNoPoints() {
        val state = engine.newGame(1)
        val head = state.body.first().move(state.direction)
        val ate = engine.step(state.copy(food = Food(head, Fruit.APPLE)))
        assertEquals(4, ate.body.size)
        assertEquals(400L, ate.score)
        assertEquals(0, ate.roundFruits)
        assertFalse(requireNotNull(ate.food).cell in ate.body)
        val away = state.copy(food = Food(Cell(0, 0), Fruit.APPLE))
        assertEquals(0L, engine.step(away).score)
        assertEquals(0L, engine.step(away, manual = true).score)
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
        assertEquals(7600L, full.score)
    }

    @Test fun playableRouteReachesFirstAwardAndFullRoundAtLevelOne() {
        val path = serpentine()
        var game = GameState(path.take(3).reversed())
        for ((index, cell) in path.drop(3).withIndex()) {
            val direction = Direction.entries.single { game.body.first().move(it) == cell }
            game = engine.step(requireNotNull(engine.turn(game, direction)).copy(food = Food(cell, Fruit.BANANA)))
            assertFalse(game.gameOver)
            when (index + 1) {
                4 -> {
                    assertEquals(1600L, game.score)
                    assertEquals(480L, game.stepMillis)
                    assertEquals(1L, game.fruitsUntilNextLevel)
                }
                5 -> {
                    assertEquals(2000L, game.score)
                    assertEquals(430L, game.stepMillis)
                    assertEquals(7L, game.fruitsUntilNextLevel)
                }
                6 -> assertEquals(2800L, game.score)
                13 -> assertEquals(0, game.roundFruits)
                14 -> assertEquals(1, game.roundFruits)
                51 -> assertFalse(game.victoryPending)
                52 -> break
            }
        }
        assertEquals(81_200L, game.score)
        assertEquals(52, game.eaten)
        assertEquals(8, game.roundFruits)
        assertTrue(game.victoryPending)
        val next = engine.nextRound(game)
        assertEquals(1L, next.completedRounds)
        assertEquals(3, next.body.size)
        assertEquals(0, next.roundFruits)
        assertEquals(game.stepMillis, next.stepMillis)
        assertEquals(game.eaten, next.eaten)
        assertEquals(game.fruitsUntilNextLevel, next.fruitsUntilNextLevel)
        assertEquals(game.score, next.score)
        assertEquals(game.fruitCounts, next.fruitCounts)
    }

    @Test fun oneAwardCanCrossSeveralThresholdsAndCarryTheExcess() {
        val base = engine.newGame(1)
        val atHead = Food(base.body.first().move(base.direction), Fruit.PEAR)
        val state = base.copy(food = atHead, score = 79_999, eaten = 990)
        val won = engine.step(state)
        assertEquals(107_599L, won.score)
        assertEquals(10L, fruitCount(won.score))
        val next = engine.nextRound(won)
        assertEquals(2, next.roundFruits)
        assertEquals(1L, fruitQuantity(next.score, Fruit.GRAPES))
        assertEquals(1L, fruitQuantity(next.score, Fruit.APPLE))
    }

    @Test fun thresholdsAndQuickStartsUseTheSameIntervals() {
        val thresholds = listOf(0, 5, 12, 20, 30, 42, 55, 70, 85, 100, 115, 130, 145, 160, 175, 190)
        val intervals = listOf(480L, 430L, 390L, 350L, 315L, 285L, 260L) + List(9) { 235L }
        val normal = engine.newGame(1)
        thresholds.zipWithNext().forEachIndexed { index, (threshold, next) ->
            val start = normal.copy(eaten = threshold)
            val end = normal.copy(eaten = next - 1)
            val quick = engine.newGame(index + 1)
            assertEquals(index + 1, start.level)
            assertEquals(start.level, end.level)
            assertEquals(intervals[index], start.stepMillis)
            assertEquals(1L, end.fruitsUntilNextLevel)
            assertEquals(start.stepMillis, quick.stepMillis)
            assertEquals(start.fruitsUntilNextLevel, quick.fruitsUntilNextLevel)
            assertEquals(index + 2, quick.copy(eaten = next - threshold).level)
        }
    }

    private fun serpentine(): List<Cell> = (0 until BoardGeometry.HEIGHT).flatMap { row ->
        val columns = 0 until BoardGeometry.WIDTH
        (if (row % 2 == 0) columns.toList() else columns.reversed().toList()).map { Cell(it, row) }
    }
}
