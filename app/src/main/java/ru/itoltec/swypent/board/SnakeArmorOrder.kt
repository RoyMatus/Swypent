package ru.itoltec.swypent.board

import ru.itoltec.swypent.game.BoardGeometry

private const val FNV_OFFSET_BASIS = -3750763034362895579L
private const val FNV_PRIME = 1099511628211L
private const val SPLIT_MIX_INCREMENT = -7046029254386353131L
private const val SPLIT_MIX_FIRST_SHIFT = 30
private const val SPLIT_MIX_FIRST_FACTOR = -4658895280553007687L
private const val SPLIT_MIX_SECOND_SHIFT = 27
private const val SPLIT_MIX_SECOND_FACTOR = -7723592293110705685L
private const val SPLIT_MIX_FINAL_SHIFT = 31
private const val ARMOR_VARIANTS = 10L

/** Converts the saved session ID to a stable, rendering-only seed. No game RNG state is consumed. */
internal fun snakeArmorSeed(sessionId: String): Long {
    var hash = FNV_OFFSET_BASIS
    for (c in sessionId) hash = (hash xor c.code.toLong()) * FNV_PRIME
    return hash
}

/** One draw-time lookup per scale; stable as the snake moves, turns, grows, or restores. */
internal class SnakeArmorOrder(seed: Long) {
    private val slots = IntArray(BoardGeometry.CAPACITY - 1)
    init {
        var state = seed
        var preceding = -1
        for (i in slots.indices) {
            state += SPLIT_MIX_INCREMENT
            var bits = state
            bits = (bits xor (bits ushr SPLIT_MIX_FIRST_SHIFT)) * SPLIT_MIX_FIRST_FACTOR
            bits = (bits xor (bits ushr SPLIT_MIX_SECOND_SHIFT)) * SPLIT_MIX_SECOND_FACTOR
            bits = (bits xor (bits ushr SPLIT_MIX_FINAL_SHIFT)) ushr 1
            val choices = if (i == 0) ARMOR_VARIANTS else ARMOR_VARIANTS - 1
            val candidate = (bits % choices).toInt()
            // Map the nine later possibilities to every slot except the preceding one.
            val pick = if (i > 0 && candidate >= preceding) candidate + 1 else candidate
            slots[i] = pick
            preceding = pick
        }
    }

    /** The head is index zero; body indices start at one. */
    fun slot(anatomicalIndex: Int): Int = slots[anatomicalIndex - 1]
}
