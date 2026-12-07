package ru.itoltec.swypent

import kotlin.math.abs
import kotlin.math.hypot

internal data class GestureConfig(
    val tapSlop: Float = 8f,
    val swipeDistance: Float = 21f,
    val tapMillis: Long = 240L
)

/** Recognizes threshold-length swipe segments and schedules one boost per contact. */
internal class GestureController(
    private val config: GestureConfig,
    private val turn: (Direction, Long) -> Boolean,
    private val tap: (Long) -> Unit
) {
    private var segmentStart: Touch? = null
    private var moved = false
    private var lastSwipe: Direction? = null
    private var lastSwipeAccepted = false
    private var holdScheduled = false
    var holdDeadline: Long? = null
        private set

    fun down(x: Float, y: Float, now: Long) {
        cancel()
        segmentStart = Touch(x, y, now)
    }

    fun move(x: Float, y: Float, now: Long) {
        val anchor = segmentStart ?: return
        val dx = x - anchor.x
        val dy = y - anchor.y
        moved = moved || hypot(dx, dy) > config.tapSlop
        if (maxOf(abs(dx), abs(dy)) < config.swipeDistance) return
        segmentStart = anchor.copy(x = x, y = y)
        val direction = if (abs(dx) >= abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
        if (direction == lastSwipe) {
            if (lastSwipeAccepted) holdDeadline = holdDeadline?.coerceAtMost(now)
        } else {
            lastSwipe = direction
            lastSwipeAccepted = turn(direction, now) && segmentStart != null
            if (lastSwipeAccepted && !holdScheduled) {
                holdScheduled = true
                holdDeadline = now + GameRules.HOLD_DELAY_MILLIS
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

    fun consumeHold() { holdDeadline = null }

    fun cancel() {
        segmentStart = null
        moved = false
        lastSwipe = null
        lastSwipeAccepted = false
        holdScheduled = false
        holdDeadline = null
    }

    private data class Touch(val x: Float, val y: Float, val downAt: Long)
}
