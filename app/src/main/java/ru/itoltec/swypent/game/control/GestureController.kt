package ru.itoltec.swypent.game.control

import kotlin.math.abs
import kotlin.math.hypot
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameRules

internal data class GestureConfig(
    val tapSlop: Float = 8f,
    val swipeDistance: Float = 21f,
    val tapMillis: Long = 240L
)

internal data class SwipeAcceleration(val at: Long, val tempo: MovementTempo)

/** Recognizes taps, stationary holds and threshold-length swipe segments for the current contact. */
internal class GestureController(
    private val config: GestureConfig,
    private val turn: (Direction, Long) -> Boolean,
    private val tap: (Long) -> Unit
) {
    private var segmentStart: Touch? = null
    private var moved = false
    private var lastSwipe: Direction? = null
    private var lastSwipeAccepted = false
    private var requestedTempo = MovementTempo.BASE
    var acceleration: SwipeAcceleration? = null
        private set

    fun down(x: Float, y: Float, now: Long) {
        cancel()
        segmentStart = Touch(x, y, now)
        // The stationary hold claims its tempo only when the scheduled event fires.
        acceleration = SwipeAcceleration(now + GameRules.HOLD_DELAY_MILLIS, MovementTempo.CONTINUED)
    }

    fun move(x: Float, y: Float, now: Long) {
        val anchor = segmentStart ?: return
        val dx = x - anchor.x
        val dy = y - anchor.y
        trackMovement(dx, dy)
        if (maxOf(abs(dx), abs(dy)) < config.swipeDistance) return
        segmentStart = anchor.copy(x = x, y = y)
        val direction = if (abs(dx) >= abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
        if (direction == lastSwipe) {
            if (lastSwipeAccepted && requestedTempo != MovementTempo.CONTINUED) {
                requestTempo(MovementTempo.CONTINUED, now)
            }
        } else {
            lastSwipe = direction
            lastSwipeAccepted = turn(direction, now) && segmentStart != null
            if (lastSwipeAccepted && requestedTempo == MovementTempo.BASE) {
                requestTempo(MovementTempo.HELD, now + GameRules.HOLD_DELAY_MILLIS)
            }
        }
    }

    fun up(x: Float, y: Float, now: Long) {
        val anchor = segmentStart ?: return
        move(x, y, now)
        val isTap = lastSwipe == null && !moved && now - anchor.downAt <= config.tapMillis
        cancel()
        if (isTap) tap(now)
    }

    fun consumeAcceleration() {
        acceleration?.let { requestedTempo = it.tempo }
        acceleration = null
    }

    private fun trackMovement(dx: Float, dy: Float) {
        if (!moved && hypot(dx, dy) > config.tapSlop) {
            moved = true
            if (requestedTempo == MovementTempo.BASE) acceleration = null
        }
    }

    private fun requestTempo(tempo: MovementTempo, at: Long) {
        requestedTempo = tempo
        acceleration = SwipeAcceleration(at, tempo)
    }

    fun cancel() {
        segmentStart = null
        moved = false
        lastSwipe = null
        lastSwipeAccepted = false
        requestedTempo = MovementTempo.BASE
        acceleration = null
    }

    private data class Touch(val x: Float, val y: Float, val downAt: Long)
}
