package ru.itoltec.swypent

import kotlin.math.pow
import kotlin.math.roundToLong

internal const val MAX_PLAYER_NAME_LENGTH = 40

/** Marathon level goals and the independent base, held and manual movement rules. */
object GameRules {
    const val VERSION = 8
    const val PREVIOUS_VERSION = 7
    const val NANOS_PER_MILLI = 1_000_000L
    const val FRUIT_STEP = 10_000
    const val ROUND_SCORE = FRUIT_STEP * 8
    const val MIN_STARTING_LEVEL = 1
    const val MAX_STARTING_LEVEL = 15
    const val FRUITS_PER_LEVEL = 10
    const val HOLD_DELAY_MILLIS = 300L
    const val MANUAL_POINTS = 1
    private const val FRUIT_POINTS_PER_LEVEL = 400
    private const val FIRST_STEP_MILLIS = 480.0
    private const val LEVEL_RATE = .955
    private const val PROGRESSION_STRETCH = 4.5
    private const val MIN_BASE_MILLIS = 235L
    const val HOLD_INTERVAL_FACTOR = .72
    const val MIN_HELD_MILLIS = 175L

    fun level(fruits: Int, startingLevel: Int): Int = maxOf(startingLevel, 1 + fruits / FRUITS_PER_LEVEL)

    fun nextThreshold(fruits: Int, startingLevel: Int): Long = level(fruits, startingLevel).toLong() * FRUITS_PER_LEVEL

    fun nearingLevel(fruits: Int, startingLevel: Int): Boolean =
        fruits.toLong() == nextThreshold(fruits, startingLevel) - 1

    fun fruitPoints(level: Int): Int =
        (level.toLong() * FRUIT_POINTS_PER_LEVEL).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun stepMillis(level: Int, startingLevel: Int): Long {
        val steps = startingLevel - 1 + (level - startingLevel) / PROGRESSION_STRETCH
        return (FIRST_STEP_MILLIS * LEVEL_RATE.pow(steps)).roundToLong().coerceAtLeast(MIN_BASE_MILLIS)
    }

    fun heldMillis(baseMillis: Long): Long =
        (baseMillis * HOLD_INTERVAL_FACTOR).roundToLong().coerceAtLeast(MIN_HELD_MILLIS)

    fun addScore(score: Long, points: Int): Long = score + points.toLong().coerceAtMost(Long.MAX_VALUE - score)
}
