package ru.itoltec.swypent

import org.junit.Assert.assertEquals
import org.junit.Test

class SnakeTongueFrameTest {
    @Test fun elevenFramesFollowTheSharedFaceCycle() {
        assertEquals(-1, snakeFlickFrame(-1L))
        assertEquals(-1, snakeFlickFrame(4_999L))
        for (start in listOf(5_000L, 10_000L)) {
            for (frame in 0..10) {
                val frameStart = start + 286L + frame * 36L
                assertEquals(frame, snakeFlickFrame(frameStart))
                assertEquals(frame, snakeFlickFrame(frameStart + 35L))
            }
            for (offset in 0L until 286L) {
                assertEquals(-1, snakeFlickFrame(start + offset))
            }
            assertEquals(-1, snakeFlickFrame(start + 682L))
            assertEquals(-1, snakeFlickFrame(start + 4_999L))
        }
    }
}
