package ru.itoltec.swypent

import org.junit.Assert.assertEquals
import org.junit.Test

class SnakeTongueFrameTest {
    @Test fun elevenFramesFollowTheSharedFaceCycle() {
        assertEquals(-1, snakeFlickFrame(-1L))
        assertEquals(-1, snakeFlickFrame(4_999L))
        for (start in listOf(5_000L, 10_000L)) {
            for (frame in 0..10) {
                val frameStart = start + frame * 36L
                assertEquals(frame, snakeFlickFrame(frameStart))
                assertEquals(frame, snakeFlickFrame(frameStart + 35L))
            }
            assertEquals(-1, snakeFlickFrame(start + 396L))
            assertEquals(-1, snakeFlickFrame(start + 4_999L))
        }
    }
}
