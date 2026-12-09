package ru.itoltec.swypent.board

import kotlin.math.atan2
import kotlin.math.floor
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState

private const val CELL_CENTER = .5f
private const val HALF_TURN = 180f
private const val FULL_TURN = 360f
private const val MAX_RADIUS = .25f
private const val MIN_RADIUS = .06f
private const val TURN_MIDPOINT = .5f
private const val ARMOR_REAR_HISTORY = 3

/** The queue contains only committed moves. A pending turn can shape the end of its incoming edge. */
internal class CommittedSnakeMotion {
    private val frames = mutableListOf<MotionFrame>()
    private var startMs = 0L
    private var untilMs = 1L
    private var startPosition = 0.0

    fun reset() {
        frames.clear()
        startPosition = 0.0
    }

    private fun position(at: Long): Double {
        val fraction = ((at - startMs).toDouble() / (untilMs - startMs)).coerceIn(0.0, 1.0)
        return startPosition + (frames.lastIndex - startPosition) * fraction
    }

    fun anticipate(state: GameState, outgoing: Direction, at: Long, deadline: Long, canRound: Boolean) {
        if (frames.isEmpty()) frames += MotionFrame(state)
        val current = frames.last()
        if (current.pending != null) return
        val approach = (position(at) - (frames.lastIndex - 1)).toFloat().coerceIn(0f, 1f)
        val radius = (1f - approach).coerceAtMost(MAX_RADIUS)
        current.pending = TurnBend(
            state.direction, outgoing, radius.takeIf { canRound && it >= MIN_RADIUS } ?: 0f, at, deadline, approach,
        )
    }

    /** Retarget the outstanding path without skipping any committed edge. */
    fun commit(before: GameState, after: GameState, at: Long, deadline: Long) {
        if (before.gameOver || after.gameOver || before.body == after.body) {
            reset()
            return
        }
        if (frames.isEmpty() || frames.last().state.body != before.body) {
            reset()
            frames += MotionFrame(before)
            startPosition = 0.0
        } else {
            val p = position(at)
            val cut = floor(p).toInt().coerceIn(0, frames.lastIndex)
            if (cut > 0) frames.subList(0, cut).clear()
            startPosition = p - cut
        }
        val previous = frames.last()
        val accepted = previous.pending?.takeIf { it.outgoing == after.direction }
        accepted?.finishApproach(at)
        val corners = (listOf(null, accepted) + previous.corners.drop(1)).take(after.body.size)
        val tailTrail = if (before.body.last() == after.body.last()) previous.tailTrail
        else listOf(before.body.last()) + previous.tailTrail.take(ARMOR_REAR_HISTORY - 1)
        frames += MotionFrame(after, corners, tailTrail)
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
        val current = frames.lastOrNull() ?: return null
        val p = position(at)
        return when {
            frames.size == 1 -> current.pending?.let { MovementSlice(current, current, 1f, at) }
            p >= frames.lastIndex && !current.hasVisualBend -> null
            else -> {
                val index = floor(p).toInt().coerceAtMost(frames.lastIndex - 1)
                MovementSlice(frames[index], frames[index + 1], (p - index).toFloat(), at)
            }
        }
    }

    companion object { private const val MIN_VISUAL_MS = 34L }
}

internal class MotionFrame(
    val state: GameState,
    val corners: List<TurnBend?> = emptyList(),
    val tailTrail: List<Cell> = emptyList(),
) {
    var pending: TurnBend? = null
    private val tailBends = ArmorScalePath(state.body, tailTrail).hasRearBend()
    val hasVisualBend get() = pending != null || corners.any { it != null && it.radius > 0f } || tailBends

    fun corner(index: Int): TurnBend? = if (index == 0) pending else corners.getOrNull(index)
}

/** A quadratic contained in the two legal edges' corner, tangent to each straight section. */
internal class TurnBend(
    val incoming: Direction,
    val outgoing: Direction,
    val radius: Float,
    private val acceptedAt: Long,
    private val deadline: Long,
    private val approach: Float,
) {
    private var entryHeading = TURN_MIDPOINT
    fun x(cell: Cell, u: Float) = coordinate(cell.x, incoming.dx, outgoing.dx, u)
    fun y(cell: Cell, u: Float) = coordinate(cell.y, incoming.dy, outgoing.dy, u)

    private fun coordinate(center: Int, inAxis: Int, outAxis: Int, u: Float): Float {
        val remaining = 1f - u
        return center + CELL_CENTER + radius * (outAxis * u * u - inAxis * remaining * remaining)
    }

    fun incomingHeading(at: Long, progress: Float): Float {
        val duration = (deadline - acceptedAt).coerceAtLeast(1L).toFloat()
        val phase = if (approach == 1f) (at - acceptedAt).coerceAtLeast(1L) / duration
        else maxOf((progress - approach) / (1f - approach), 1f / duration)
        return TURN_MIDPOINT * phase.coerceIn(0f, 1f)
    }

    fun finishApproach(at: Long) {
        if (approach == 1f) entryHeading = incomingHeading(at, 1f)
    }

    fun outgoingHeading(t: Float): Float {
        val portion = (t / maxOf(radius, MIN_RADIUS)).coerceAtMost(1f)
        return entryHeading + (1f - entryHeading) * portion
    }

    fun tangent(u: Float): Float = angle((atan2(u, 1f - u) / (Math.PI / 2)).toFloat())

    fun angle(fraction: Float): Float = interpolateAngle(incoming.snakeRotation, outgoing.snakeRotation, fraction)
}

internal class MovementSlice(
    private val from: MotionFrame,
    private val to: MotionFrame,
    val t: Float,
    private val at: Long,
) {
    val before get() = from.state
    val after get() = to.state

    private fun prior(i: Int) = before.body[minOf(i, before.body.lastIndex)]

    // Position on the committed body guide, measured from the head in cell steps.
    fun armorStation(index: Int): Float = if (prior(index) == after.body[index]) {
        index.toFloat()
    } else {
        index + 1f - t
    }

    fun armorPath(): ArmorScalePath = ArmorScalePath(
        after.body,
        to.tailTrail.ifEmpty { listOf(before.body.last()).filterNot { it == after.body.last() } },
    )

    fun centerX(i: Int): Float {
        val bend = curve(i)
        return bend?.turn?.x(bend.cell, bend.u) ?: (prior(i).x + (after.body[i].x - prior(i).x) * t + CELL_CENTER)
    }

    fun centerY(i: Int): Float {
        val bend = curve(i)
        return bend?.turn?.y(bend.cell, bend.u) ?: (prior(i).y + (after.body[i].y - prior(i).y) * t + CELL_CENTER)
    }

    private fun curve(i: Int): CurvePoint? {
        if (from === to) return null
        val origin = prior(i)
        val target = after.body[i]
        val departing = from.corner(i)
        val arriving = to.corner(i)
        val remaining = 1f - t
        return when {
            origin == target -> arriving?.takeIf { it.radius > 0f }?.let { CurvePoint(it, target, TURN_MIDPOINT) }
            departing != null && t < departing.radius ->
                CurvePoint(departing, origin, TURN_MIDPOINT + TURN_MIDPOINT * t / departing.radius)
            arriving != null && remaining < arriving.radius ->
                CurvePoint(arriving, target, TURN_MIDPOINT - TURN_MIDPOINT * remaining / arriving.radius)
            else -> null
        }
    }

    fun headAngle(): Float {
        val next = to.corner(0)
        val previous = from.corner(0)
        val base = if (from !== to && previous != null) previous.angle(previous.outgoingHeading(t))
        else interpolateAngle(before.direction.snakeRotation, after.direction.snakeRotation, t)
        val anticipation = next?.let { it.angle(it.incomingHeading(at, t)) - it.incoming.snakeRotation } ?: 0f
        return base + anticipation
    }

    fun priorDirection(i: Int): Direction {
        val at = i.coerceAtMost(before.body.lastIndex)
        if (at == 0) return before.direction
        val a = before.body[at]
        val b = before.body[at - 1]
        return Direction.entries.first { it.dx == b.x - a.x && it.dy == b.y - a.y }
    }

    fun armorAngle(index: Int, forward: Direction): Float {
        val point = curve(index)
        val departing = from.corner(index)
        val arriving = to.corner(index)
        return when {
            point != null -> point.turn.tangent(point.u)
            departing != null && departing.radius > 0f && from !== to -> departing.outgoing.snakeRotation
            arriving != null && arriving.radius > 0f && from !== to -> arriving.incoming.snakeRotation
            else -> interpolateAngle(priorDirection(index).snakeRotation, forward.snakeRotation, t)
        }
    }

    private data class CurvePoint(val turn: TurnBend, val cell: Cell, val u: Float)
}

private fun interpolateAngle(from: Float, to: Float, fraction: Float): Float =
    from + ((to - from + (FULL_TURN + HALF_TURN)) % FULL_TURN - HALF_TURN) * fraction
