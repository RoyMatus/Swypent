package ru.itoltec.swypent

private const val MAX_BITE_CUE_MS = 90L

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

    fun biteProgress(now: Long): Float? {
        val window = minOf(MAX_BITE_CUE_MS, interval / 2).coerceAtLeast(1L)
        val remaining = deadline - now
        return if (remaining in 1..window) 1f - remaining.toFloat() / window else null
    }

    private fun stepInterval(baseMillis: Long): Long = when (tempo) {
        MovementTempo.BASE -> baseMillis
        MovementTempo.HELD -> GameRules.heldMillis(baseMillis)
        MovementTempo.CONTINUED -> GameRules.continuedSwipeMillis(baseMillis)
    }

    private fun scaledRemaining(now: Long, target: Long): Long =
        ((deadline - now).coerceIn(0L, interval) * target + interval - 1) / interval
}
