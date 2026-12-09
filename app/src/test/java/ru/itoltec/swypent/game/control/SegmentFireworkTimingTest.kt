package ru.itoltec.swypent.game.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.game.BoardGeometry

class SegmentFireworkTimingTest {
    @Test fun everyPossibleBodyHasStrictlyOrderedOnsetsAndFinishesBeforeTheLossScreen() {
        for (lastIndex in 0 until BoardGeometry.CAPACITY) {
            var previousStart = 0L
            for (index in 0..lastIndex) {
                val start = SegmentFireworkTiming.start(index, lastIndex)
                assertTrue("Onset $index must follow the previous onset for length ${lastIndex + 1}",
                    start > previousStart)
                assertEquals(-1, SegmentFireworkTiming.frame(start - 1L, start))
                assertEquals(0, SegmentFireworkTiming.frame(start, start))
                assertEquals(15, SegmentFireworkTiming.frame(start + 119L, start))
                assertEquals(-1, SegmentFireworkTiming.frame(start + 120L, start))
                assertEquals(-1, SegmentFireworkTiming.frame(840L, start))
                previousStart = start
            }
        }
    }

    @Test fun shortSnakeRetainsTheContactLeadInAndSeparatedBursts() {
        val head = SegmentFireworkTiming.start(0, 2)
        val middle = SegmentFireworkTiming.start(1, 2)
        val tail = SegmentFireworkTiming.start(2, 2)
        assertEquals(240L, head)
        assertTrue(middle - head in 65L..85L)
        assertTrue(tail - middle in 65L..85L)
    }
}
