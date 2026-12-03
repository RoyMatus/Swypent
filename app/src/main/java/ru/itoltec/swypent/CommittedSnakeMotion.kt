package ru.itoltec.swypent

import kotlin.math.floor

private const val CELL_CENTER = .5f
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f

/** Only successful, already committed grid moves enter this presentation-only queue. */
internal class CommittedSnakeMotion {
    private val frames = mutableListOf<GameState>()
    private var startMs = 0L
    private var untilMs = 1L
    private var startPosition = 0.0

    fun reset() {
        frames.clear()
    }

    private fun position(at: Long): Double {
        val fraction = ((at - startMs).toDouble() / (untilMs - startMs)).coerceIn(0.0, 1.0)
        return startPosition + (frames.lastIndex - startPosition) * fraction
    }

    /** Retarget the outstanding path; never cut a buffered corner or extrapolate an uncommitted cell. */
    fun commit(before: GameState, after: GameState, at: Long, deadline: Long) {
        val roundEnded = before.gameOver || after.gameOver || after.victoryPending
        if (roundEnded || before.body == after.body) {
            reset()
            return
        }
        if (frames.isEmpty() || frames.last().body != before.body) {
            frames.clear()
            frames += before
            startPosition = 0.0
        } else {
            val p = position(at)
            val cut = floor(p).toInt().coerceIn(0, frames.lastIndex)
            if (cut > 0) frames.subList(0, cut).clear()
            startPosition = p - cut
        }
        frames += after
        startMs = at
        untilMs = maxOf(at + MIN_VISUAL_MS, deadline)
    }

    /** A hold or release may rescale an interval without committing a movement. */
    fun retime(at: Long, deadline: Long) {
        if (frames.size < 2 || deadline == untilMs) return
        val p = position(at)
        if (p >= frames.lastIndex) return
        startPosition = p
        startMs = at
        untilMs = maxOf(at + MIN_VISUAL_MS, deadline)
    }

    fun sample(at: Long): MovementSlice? {
        if (frames.size < 2) return null
        val p = position(at)
        return if (p >= frames.lastIndex) null else {
            val index = floor(p).toInt()
            MovementSlice(frames[index], frames[index + 1], (p - index).toFloat())
        }
    }

    companion object { private const val MIN_VISUAL_MS = 34L }
}

/** Linear centers on an actual single grid edge. Extra tail stays pinned for a growth step. */
internal data class MovementSlice(val before: GameState, val after: GameState, val t: Float) {
    private fun prior(i: Int) = before.body[minOf(i, before.body.lastIndex)]
    fun centerX(i: Int) = prior(i).x + (after.body[i].x - prior(i).x) * t + CELL_CENTER
    fun centerY(i: Int) = prior(i).y + (after.body[i].y - prior(i).y) * t + CELL_CENTER
    fun priorDirection(i: Int): Direction {
        val at = i.coerceAtMost(before.body.lastIndex)
        if (at == 0) return before.direction
        val a = before.body[at]
        val b = before.body[at - 1]
        return Direction.entries.first { it.dx == b.x - a.x && it.dy == b.y - a.y }
    }
    fun angle(a: Float, b: Float): Float = a + ((b - a + (FULL_TURN + HALF_TURN)) % FULL_TURN - HALF_TURN) * t
}
