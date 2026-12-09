package ru.itoltec.swypent.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.control.SegmentFireworkTiming

/** Original mono PCM for the collision cascade, including the contact lead-in. */
internal object SegmentPopWaveform {
    const val SAMPLE_RATE = 24_000
    private const val POP_DURATION_MS = 14
    private const val MILLIS_PER_SECOND = 1000
    private const val ATTACK_MS = .55
    private const val DECAY_MS = 2.6
    private const val LOW_TONE_HZ = 1130
    private const val HIGH_TONE_HZ = 2860
    private const val HIGH_TONE_GAIN = .32
    private const val PEAK_LIMIT = 7000

    private val pop = IntArray(POP_DURATION_MS * SAMPLE_RATE / MILLIS_PER_SECOND) { sample ->
        val seconds = sample.toDouble() / SAMPLE_RATE
        val elapsedMs = seconds * MILLIS_PER_SECOND
        val envelope = (1.0 - exp(-elapsedMs / ATTACK_MS)) * exp(-elapsedMs / DECAY_MS) *
            (1.0 - elapsedMs / POP_DURATION_MS)
        val phase = 2.0 * PI * seconds
        val tones = sin(LOW_TONE_HZ * phase) + HIGH_TONE_GAIN * sin(HIGH_TONE_HZ * phase)
        (tones * envelope * PEAK_LIMIT).roundToInt()
    }

    fun build(segmentCount: Int): ShortArray {
        require(segmentCount in 1..BoardGeometry.CAPACITY)
        val lastIndex = segmentCount - 1
        val samples = IntArray(onsetSample(lastIndex, lastIndex) + pop.size)
        for (index in 0..lastIndex) {
            val first = onsetSample(index, lastIndex)
            pop.forEachIndexed { offset, sample -> samples[first + offset] += sample }
        }
        val gain = PEAK_LIMIT.toDouble() / maxOf(PEAK_LIMIT, samples.maxOf { abs(it) })
        return ShortArray(samples.size) { (samples[it] * gain).roundToInt().toShort() }
    }

    private fun onsetSample(index: Int, lastIndex: Int): Int =
        (SegmentFireworkTiming.start(index, lastIndex) * SAMPLE_RATE / MILLIS_PER_SECOND).toInt()
}
