package ru.itoltec.swypent.audio

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistClockTest {
    @Test fun shufflePlaysAllSevenAndUsesRandomFirstTracks() {
        var time = 0L
        val clock = PlaylistClock(Song.entries.size, Random(45)) { time }
        assertEquals(7, Song.entries.size)
        clock.setActive(true)
        val first = mutableSetOf<Int>()
        repeat(5) {
            first.add(clock.index)
            val played = mutableSetOf<Int>()
            repeat(7) {
                assertTrue(played.add(clock.index))
                clock.completed()
                time += 1500
                assertTrue(clock.advance())
            }
            assertEquals((0..6).toSet(), played)
        }
        assertTrue(first.size > 1)
    }

    @Test fun oneTrackLoopsAndPauseFreezesGap() {
        var time = 0L
        val clock = PlaylistClock(7) { time }
        clock.select(3)
        clock.setActive(true)
        clock.completed()
        time = 500
        clock.setActive(false)
        time = 4000
        assertFalse(clock.advance())
        assertEquals(1000L, clock.remainingGap)
        clock.setActive(true)
        time = 5000
        assertTrue(clock.advance())
        assertEquals(3, clock.index)
        assertEquals(MusicSelection.Off, MusicSelection.restore("off", true))
    }
}
