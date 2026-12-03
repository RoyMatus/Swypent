package ru.itoltec.swypent

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentFireworkTimingTest {
    @Test fun everyPossibleBodyHasOneStaggeredNonLoopingBurstPerSegment() {
        for (lastIndex in 0 until BoardGeometry.CAPACITY) {
            for (index in 0..lastIndex) {
                val expectedStart = 240L + 120L * index / maxOf(1, lastIndex)
                val start = SegmentFireworkTiming.start(index, lastIndex)
                assertEquals(expectedStart, start)
                assertEquals(-1, SegmentFireworkTiming.frame(start - 1L, start))
                for (frame in 0..15) {
                    val frameStart = start + frame * 30L
                    assertEquals(frame, SegmentFireworkTiming.frame(frameStart, start))
                    assertEquals(frame, SegmentFireworkTiming.frame(frameStart + 29L, start))
                }
                assertEquals(-1, SegmentFireworkTiming.frame(start + 480L, start))
                assertEquals(-1, SegmentFireworkTiming.frame(840L, start))
            }
        }
    }
}
