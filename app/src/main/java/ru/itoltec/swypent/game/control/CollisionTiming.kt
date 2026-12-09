package ru.itoltec.swypent.game.control

internal const val COLLISION_DURATION_MS = 840L

/** One collision-relative onset per segment, shared by rendering and audio. */
internal object SegmentFireworkTiming {
    private const val FIRST_MS = 240L
    private const val SHORT_SPACING_MS = 72L
    const val DURATION_MS = 120L
    private const val MAX_SPREAD_MS = COLLISION_DURATION_MS - FIRST_MS - DURATION_MS
    private const val FRAMES = 16

    fun start(index: Int, lastIndex: Int): Long {
        val spread = minOf(SHORT_SPACING_MS * lastIndex, MAX_SPREAD_MS)
        return FIRST_MS + spread * index / maxOf(1, lastIndex)
    }

    fun frame(elapsedMs: Long, startMs: Long): Int {
        val age = elapsedMs - startMs
        return if (age in 0 until DURATION_MS) (age * FRAMES / DURATION_MS).toInt() else -1
    }
}
