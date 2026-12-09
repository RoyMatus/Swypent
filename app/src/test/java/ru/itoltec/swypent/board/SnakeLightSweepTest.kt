package ru.itoltec.swypent.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TEST_TILE_HALF_LENGTH = .75f

class SnakeLightSweepTest {
    @Test fun oneConnectedBandAdvancesTowardTheTail() {
        val sweep = SnakeLightSweep()
        val early = visibleStations(sweep, 800)
        val late = visibleStations(sweep, 1_800)
        assertTrue(early.isNotEmpty())
        assertTrue(late.isNotEmpty())
        assertTrue(early.last() < late.first())
        assertEquals((early.first()..early.last()).toList(), early)
        assertEquals((late.first()..late.last()).toList(), late)
    }

    @Test fun nearbyBoardCoilsAtDifferentBodyStationsDoNotShareTheBand() {
        val sweep = SnakeLightSweep()
        sweep.prepare(400, 40f, TEST_TILE_HALF_LENGTH)
        assertTrue(sweep.alphaAt(3f) > .5f)
        assertEquals(0f, sweep.alphaAt(35f), 0f)
    }

    @Test fun aShortSnakeDoesNotLightAllAtOnceAndTheRestartIsDark() {
        val sweep = SnakeLightSweep()
        sweep.prepare(1_200, 2f, TEST_TILE_HALF_LENGTH)
        assertTrue(sweep.alphaAt(1f) > .5f)
        assertEquals(0f, sweep.alphaAt(2f), 0f)
        for (elapsed in listOf(2_800L, 3_599L, 3_600L)) {
            sweep.prepare(elapsed, 2f, TEST_TILE_HALF_LENGTH)
            assertEquals(0f, sweep.alphaAt(1f), 0f)
            assertEquals(0f, sweep.alphaAt(2f), 0f)
        }
    }

    @Test fun reducedMotionDoesNotStartASweep() {
        val sweep = SnakeLightSweep()
        sweep.prepare(400, 40f, TEST_TILE_HALF_LENGTH)
        assertTrue(sweep.active)
        sweep.prepare(-1, 40f, TEST_TILE_HALF_LENGTH)
        assertFalse(sweep.active)
        assertEquals(0f, sweep.alphaAt(3f), 0f)
    }

    private fun visibleStations(sweep: SnakeLightSweep, playedMs: Long): List<Int> {
        sweep.prepare(playedMs, 40f, TEST_TILE_HALF_LENGTH)
        return (1..40).filter { sweep.alphaAt(it.toFloat()) > 0f }
    }
}
