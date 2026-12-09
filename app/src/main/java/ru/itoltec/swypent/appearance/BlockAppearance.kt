package ru.itoltec.swypent.appearance

private const val CELLS_PER_FIGURE = 4
private const val QUARTER_TURNS = 4

/** Identity within a connected figure atlas; independent of the currently selected theme. */
data class BlockAppearance(val cellIndex: Int = 0, val quarterTurns: Int = 0) {
    init { require(cellIndex in 0 until CELLS_PER_FIGURE && quarterTurns in 0 until QUARTER_TURNS) }

    companion object {
        /** Type-only legacy boards cannot recover the original figure cell or orientation. */
        val legacy = BlockAppearance()
    }
}
