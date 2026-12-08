package ru.itoltec.swypent

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class SnakeTongueFrameTest {
    @Test fun approachProgressStartsAtIntervalBeginningAndSurvivesRetiming() {
        val base = 235L
        val timeline = GameTimeline(base, 0)
        assertEquals(0f, timeline.approachProgress(0L))
        assertEquals(32f / base, timeline.approachProgress(32L), .001f)

        timeline.setTempo(MovementTempo.CONTINUED, 32L, base)
        assertEquals(32f / base, timeline.approachProgress(32L), .02f)
        val boostedDeadline = timeline.deadline
        timeline.nextStep(boostedDeadline, base)
        assertEquals(58L, timeline.deadline - boostedDeadline)
        assertEquals(0f, timeline.approachProgress(boostedDeadline))
        assertEquals(16f / 58f, timeline.approachProgress(boostedDeadline + 16L), .001f)
        assertEquals(1f, timeline.approachProgress(timeline.deadline))
    }

    @Test fun approachUsesTheExistingForkLengthForDistantFruit() {
        val tipDepth = 90f
        val localPitch = 192f
        assertEquals(0f, approachTongueScale(2 * localPitch, tipDepth, localPitch, progress = 0f))
        val firstBoostedFrame = approachTongueScale(2 * localPitch, tipDepth, localPitch, progress = 16f / 58f)
        assertEquals(16f / 58f / .78f, firstBoostedFrame, .001f)
        assertEquals(1f, approachTongueScale(2 * localPitch, tipDepth, localPitch, progress = 1f))
        assertEquals(.5f, approachTongueScale(45f, tipDepth, localPitch, progress = 1f))
    }

    @Test fun fruitTargetUsesTheRenderedHeadTransformAndRectangularCellPitch() {
        val bounds = HeadInkBounds(19, 0, 236, 256)
        val cell = Size(40f, 60f)
        val head = Offset(220f, 330f)
        val vector = biteAim(fruitBitePoint(Food(Cell(6, 5), Fruit.APPLE), cell), head, 90f, .25f, bounds)
        assertEquals(bounds.centerX, vector.x, .001f)
        assertEquals(bounds.centerY - 160f, vector.y, .001f)
        val tilted = biteAim(fruitBitePoint(Food(Cell(5, 4), Fruit.PEAR), cell), head, 45f, .25f, bounds)
        assertEquals(bounds.centerX - 169.7056f, tilted.x, .01f)
        assertEquals(bounds.centerY - 169.7056f, tilted.y, .01f)
    }

    @Test fun bananaContactIsInsideTheCurvedFruitInsteadOfInItsEmptyMiddle() {
        val aim = fruitBitePoint(Food(Cell(5, 5), Fruit.BANANA), Size(40f, 60f))
        assertEquals(224.25334f, aim.x, .01f)
        assertEquals(335.99333f, aim.y, .01f)
    }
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
