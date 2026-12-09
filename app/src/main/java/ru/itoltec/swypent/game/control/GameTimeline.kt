package ru.itoltec.swypent.game.control

import ru.itoltec.swypent.game.GameRules

internal enum class MovementTempo { BASE, HELD, CONTINUED }

/** Monotonic event schedule for automatic movement and both swipe acceleration modes. */
internal class GameTimeline(baseMillis: Long, now: Long, remainingMillis: Long = baseMillis) {
    private var interval = baseMillis
    var deadline = now + remainingMillis
        private set
    var tempo = MovementTempo.BASE
        private set

    fun nextStep(at: Long, baseMillis: Long) {
        interval = stepInterval(baseMillis)
        deadline = at + interval
    }

    fun setTempo(value: MovementTempo, now: Long, baseMillis: Long) {
        tempo = value
        retime(now, baseMillis)
    }

    fun retime(now: Long, baseMillis: Long) {
        val next = stepInterval(baseMillis)
        if (next != interval) {
            deadline = now + scaledRemaining(now, next)
            interval = next
        }
    }

    fun baseRemaining(now: Long, baseMillis: Long): Long = scaledRemaining(now, baseMillis)

    /** The cue advances over the current cell interval, including when that interval is retimed. */
    fun approachProgress(now: Long): Float =
        (1f - (deadline - now).toFloat() / interval).coerceIn(0f, 1f)

    private fun stepInterval(baseMillis: Long): Long {
        val requested = when (tempo) {
            MovementTempo.BASE -> baseMillis
            MovementTempo.HELD -> GameRules.heldMillis(baseMillis)
            MovementTempo.CONTINUED -> GameRules.continuedSwipeMillis(baseMillis)
        }
        return minOf(baseMillis, requested)
    }

    private fun scaledRemaining(now: Long, target: Long): Long =
        ((deadline - now).coerceIn(0L, interval) * target + interval - 1) / interval
}
