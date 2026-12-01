package ru.itoltec.swypent

import kotlin.math.abs
import kotlin.math.hypot

internal data class GestureConfig(
    val tapSlop: Float = 8f,
    val swipeDistance: Float = 21f,
    val tapMillis: Long = 240L
)

/** Recognizes one turn per contact on threshold crossing, with a separate hold deadline. */
internal class GestureController(
    private val config: GestureConfig,
    private val turn: (Direction, Long) -> Boolean,
    private val tap: (Long) -> Unit
) {
    private var start: Touch? = null
    private var moved = false
    private var swiped = false
    var holdDeadline: Long? = null
        private set

    fun down(x: Float, y: Float, now: Long) {
        cancel()
        start = Touch(x, y, now)
    }

    fun move(x: Float, y: Float, now: Long) {
        val first = start?.takeUnless { swiped } ?: return
        val dx = x - first.x
        val dy = y - first.y
        moved = moved || hypot(dx, dy) > config.tapSlop
        if (maxOf(abs(dx), abs(dy)) < config.swipeDistance) return
        swiped = true
        val direction = if (abs(dx) >= abs(dy)) {
            if (dx > 0) Direction.RIGHT else Direction.LEFT
        } else {
            if (dy > 0) Direction.DOWN else Direction.UP
        }
        if (turn(direction, now) && start != null) holdDeadline = now + GameRules.HOLD_DELAY_MILLIS
    }

    fun up(x: Float, y: Float, now: Long) {
        val first = start ?: return
        move(x, y, now)
        val isTap = !swiped && !moved && now - first.at <= config.tapMillis
        cancel()
        if (isTap) tap(now)
    }

    fun consumeHold() { holdDeadline = null }

    fun cancel() {
        start = null
        moved = false
        swiped = false
        holdDeadline = null
    }

    private data class Touch(val x: Float, val y: Float, val at: Long)
}
