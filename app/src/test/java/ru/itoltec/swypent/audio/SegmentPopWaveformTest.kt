package ru.itoltec.swypent.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.control.SegmentFireworkTiming

class SegmentPopWaveformTest {
    @Test fun shortCascadeHasTheSamePopAtEachVisualOnset() {
        val single = SegmentPopWaveform.build(1)
        val short = SegmentPopWaveform.build(3)
        val firstOnset = sampleAt(SegmentFireworkTiming.start(0, 0))
        val pop = single.copyOfRange(firstOnset, single.size)
        assertTrue(pop.any { it != 0.toShort() })
        assertTrue(short.take(firstOnset).all { it == 0.toShort() })
        for (index in 0..2) {
            val onset = sampleAt(SegmentFireworkTiming.start(index, 2))
            assertArrayEquals(pop, short.copyOfRange(onset, onset + pop.size))
            if (index < 2) {
                val nextOnset = sampleAt(SegmentFireworkTiming.start(index + 1, 2))
                assertTrue(short.sliceArray(onset + pop.size until nextOnset).all { it == 0.toShort() })
            }
        }
    }

    @Test fun maximumLengthIsDeterministicAndKeepsTheMixedAmplitudeSoft() {
        val maxLength = SegmentPopWaveform.build(BoardGeometry.CAPACITY)
        assertArrayEquals(maxLength, SegmentPopWaveform.build(BoardGeometry.CAPACITY))
        assertTrue(maxLength.maxOf { abs(it.toInt()) } in 1..8192)
        assertTrue(maxLength.size < sampleAt(840L))
        assertEquals(0.toShort(), maxLength.last())
    }

    private fun sampleAt(timeMs: Long): Int =
        (timeMs * SegmentPopWaveform.SAMPLE_RATE / 1000L).toInt()
}
