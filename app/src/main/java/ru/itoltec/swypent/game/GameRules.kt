package ru.itoltec.swypent.game

import kotlin.math.pow
import kotlin.math.roundToLong

internal const val MAX_PLAYER_NAME_LENGTH = 40

/** Marathon level goals and the independent base, held and manual movement rules. */
object GameRules {
    const val VERSION = 9
    const val PREVIOUS_VERSION = 8
    const val NANOS_PER_MILLI = 1_000_000L
    const val FRUIT_STEP = 10_000
    const val MIN_STARTING_LEVEL = 1
    const val MAX_STARTING_LEVEL = 15
    private const val FRUITS_PER_LEVEL = 10
    const val HOLD_DELAY_MILLIS = 300L
    private const val LATE_LEVEL_FRUITS = 15
    private val thresholds = intArrayOf(0, 5, 12, 20, 30, 42, 55, 70)
    private val intervals = longArrayOf(480, 430, 390, 350, 315, 285, 260, 235)
    private const val FRUIT_POINTS_PER_LEVEL = 400
    private const val FIRST_STEP_MILLIS = 480.0
    private const val LEVEL_RATE = .955
    private const val PROGRESSION_STRETCH = 4.5
    private const val MIN_BASE_MILLIS = 235L
    const val HOLD_INTERVAL_FACTOR = .72
    const val MIN_HELD_MILLIS = 175L
    private const val CONTINUED_SWIPE_SPEEDUP = 3.0

    private fun entryThreshold(level: Int): Long =
        thresholds.getOrNull(level - 1)?.toLong()
            ?: thresholds.last() + (level.toLong() - thresholds.size) * LATE_LEVEL_FRUITS

    fun level(fruits: Int, startingLevel: Int, rulesVersion: Int): Int {
        if (rulesVersion == PREVIOUS_VERSION) return maxOf(startingLevel, 1 + fruits / FRUITS_PER_LEVEL)
        val progress = fruits.toLong() + entryThreshold(startingLevel)
        val last = thresholds.last()
        return if (progress < last) thresholds.indexOfLast { it <= progress } + 1
        else thresholds.size + ((progress - last) / LATE_LEVEL_FRUITS).toInt()
    }

    fun fruitsUntilNextLevel(fruits: Int, startingLevel: Int, rulesVersion: Int = VERSION): Long {
        val current = level(fruits, startingLevel, rulesVersion)
        val next = if (rulesVersion == PREVIOUS_VERSION) current.toLong() * FRUITS_PER_LEVEL
        else entryThreshold(current + 1) - entryThreshold(startingLevel)
        return next - fruits
    }

    fun fruitPoints(level: Int): Int =
        (level.toLong() * FRUIT_POINTS_PER_LEVEL).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun stepMillis(level: Int, startingLevel: Int, rulesVersion: Int = VERSION): Long {
        if (rulesVersion != PREVIOUS_VERSION) return intervals.getOrNull(level - 1) ?: MIN_BASE_MILLIS
        val steps = startingLevel - 1 + (level - startingLevel) / PROGRESSION_STRETCH
        return (FIRST_STEP_MILLIS * LEVEL_RATE.pow(steps)).roundToLong().coerceAtLeast(MIN_BASE_MILLIS)
    }

    fun heldMillis(baseMillis: Long): Long =
        (baseMillis * HOLD_INTERVAL_FACTOR).roundToLong().coerceAtLeast(MIN_HELD_MILLIS)

    internal fun continuedSwipeMillis(baseMillis: Long): Long =
        (heldMillis(baseMillis) / CONTINUED_SWIPE_SPEEDUP).roundToLong()

    fun addScore(score: Long, points: Int): Long = score + points.toLong().coerceAtMost(Long.MAX_VALUE - score)
}
