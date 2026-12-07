package ru.itoltec.swypent

private const val MAX_BITE_CUE_MS = 90L

/** Monotonic event schedule, shared by automatic movement and the held-swipe transition. */
internal class GameTimeline(baseMillis: Long, now: Long, remainingMillis: Long = baseMillis) {
    private var interval = baseMillis
    var deadline = now + remainingMillis
        private set
    var held = false
        private set

    fun nextStep(at: Long, baseMillis: Long) {
        interval = if (held) GameRules.heldMillis(baseMillis) else baseMillis
        deadline = at + interval
    }

    fun setHeld(value: Boolean, now: Long, baseMillis: Long) {
        held = value
        retime(now, baseMillis)
    }

    fun retime(now: Long, baseMillis: Long) {
        val next = if (held) GameRules.heldMillis(baseMillis) else baseMillis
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

    private fun scaledRemaining(now: Long, target: Long): Long =
        ((deadline - now).coerceIn(0L, interval) * target + interval - 1) / interval
}
