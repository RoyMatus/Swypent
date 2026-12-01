package ru.itoltec.swypent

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

    private fun scaledRemaining(now: Long, target: Long): Long =
        ((deadline - now).coerceIn(0L, interval) * target + interval - 1) / interval
}
