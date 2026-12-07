package ru.itoltec.swypent

import kotlin.random.Random

object BoardGeometry {
    const val WIDTH = 12
    const val HEIGHT = 20
    const val CAPACITY = WIDTH * HEIGHT
    const val INITIAL_LENGTH = 3
    const val START_HEAD_X = 4
    fun contains(cell: Cell): Boolean = cell.x in 0 until WIDTH && cell.y in 0 until HEIGHT
}

data class Cell(val x: Int, val y: Int) {
    fun move(direction: Direction): Cell = Cell(x + direction.dx, y + direction.dy)
}

enum class Direction(val dx: Int, val dy: Int) {
    RIGHT(1, 0), DOWN(0, 1), LEFT(-1, 0), UP(0, -1);

    fun opposes(other: Direction): Boolean = dx == -other.dx && dy == -other.dy
}

data class Food(val cell: Cell, val fruit: Fruit)

data class GameState(
    val body: List<Cell>,
    val direction: Direction = Direction.RIGHT,
    val turns: List<Direction> = emptyList(),
    val food: Food? = null,
    val score: Long = 0,
    val eaten: Int = 0,
    val startingLevel: Int = 1,
    val completedRounds: Long = 0,
    val gameOver: Boolean = false,
    val rulesVersion: Int = GameRules.VERSION
) {
    val level: Int get() = GameRules.level(eaten, startingLevel, rulesVersion)
    val stepMillis: Long get() = GameRules.stepMillis(level, startingLevel, rulesVersion)
    val fruitsUntilNextLevel: Long get() = GameRules.fruitsUntilNextLevel(eaten, startingLevel, rulesVersion)
    val boardFull: Boolean get() = body.size == BoardGeometry.CAPACITY
    val roundFruits: Int get() = (fruitCount(score) - completedRounds * Fruit.entries.size)
        .coerceIn(0, Fruit.entries.size.toLong()).toInt()
    val victoryPending: Boolean get() = !gameOver && roundFruits == Fruit.entries.size
    val fruitCounts: List<Long> get() = Fruit.entries.map { fruitQuantity(score, it) }
}

class GameEngine(private val random: Random = Random.Default) {
    fun newGame(startingLevel: Int): GameState {
        val y = BoardGeometry.HEIGHT / 2
        val body = List(BoardGeometry.INITIAL_LENGTH) { Cell(BoardGeometry.START_HEAD_X - it, y) }
        return GameState(body, food = spawnFood(body), startingLevel = startingLevel)
    }

    fun nextRound(state: GameState): GameState {
        require(state.victoryPending)
        return newGame(state.startingLevel).copy(score = state.score, eaten = state.eaten,
            completedRounds = state.completedRounds + 1, rulesVersion = state.rulesVersion)
    }

    /** Null denotes a rejected swipe. Each successful step consumes at most one buffered turn. */
    fun turn(state: GameState, direction: Direction): GameState? {
        val previous = state.turns.lastOrNull() ?: state.direction
        return when {
            state.gameOver || state.victoryPending || direction.opposes(previous) -> null
            direction == previous -> state
            state.turns.size == MAX_BUFFERED_TURNS -> null
            else -> state.copy(turns = state.turns + direction)
        }
    }

    fun step(state: GameState, manual: Boolean = false): GameState {
        if (state.gameOver || state.victoryPending) return state
        val direction = nextDirection(state)
        val head = state.body.first().move(direction)
        val growing = head == state.food?.cell
        return if (!canEnter(state, head)) {
            state.copy(gameOver = true, turns = emptyList())
        } else {
            val occupied = if (growing) state.body else state.body.dropLast(1)
            move(state, direction, listOf(head) + occupied, growing, manual)
        }
    }

    /** Predict a pickup without consuming the turn queue or drawing a new fruit. */
    internal fun upcomingFood(state: GameState): Food? {
        if (state.gameOver || state.victoryPending) return null
        val head = state.body.first().move(nextDirection(state))
        return state.food?.takeIf { it.cell == head && canEnter(state, head) }
    }

    private fun nextDirection(state: GameState): Direction = state.turns.firstOrNull() ?: state.direction

    internal fun canEnter(state: GameState, head: Cell): Boolean {
        val occupiedIndex = state.body.indexOf(head)
        val occupiedSize = if (head == state.food?.cell) state.body.size else state.body.lastIndex
        return BoardGeometry.contains(head) && (occupiedIndex == -1 || occupiedIndex >= occupiedSize)
    }

    private fun move(state: GameState, direction: Direction, body: List<Cell>, growing: Boolean,
        manual: Boolean): GameState {
        val points = (if (growing) GameRules.fruitPoints(state.level).toLong() else 0L) +
            if (manual && state.rulesVersion == GameRules.PREVIOUS_VERSION) 1 else 0
        return state.copy(body = body, direction = direction, turns = state.turns.drop(1),
            food = if (growing) spawnFood(body) else state.food,
            score = GameRules.addScore(state.score, points.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
            eaten = if (growing && state.eaten < Int.MAX_VALUE) state.eaten + 1 else state.eaten,
            gameOver = body.size == BoardGeometry.CAPACITY)
    }

    private fun spawnFood(body: List<Cell>): Food? {
        if (body.size == BoardGeometry.CAPACITY) return null
        val occupied = body.toHashSet()
        val free = (0 until BoardGeometry.CAPACITY).map { Cell(it % BoardGeometry.WIDTH, it / BoardGeometry.WIDTH) }
            .filterNot(occupied::contains)
        return Food(free.random(random), Fruit.entries.random(random))
    }

    companion object {
        const val MAX_BUFFERED_TURNS = 2
    }
}
