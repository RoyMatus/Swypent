package ru.itoltec.swypent.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.control.GameTimeline
import ru.itoltec.swypent.game.control.MovementTempo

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
        val head = Offset(220f, 330f)
        val vector = biteAim(Offset(260f, 330f), head, 90f, .25f, bounds)
        assertEquals(bounds.centerX, vector.x, .001f)
        assertEquals(bounds.centerY - 160f, vector.y, .001f)
        val tilted = biteAim(Offset(220f, 270f), head, 45f, .25f, bounds)
        assertEquals(bounds.centerX - 169.7056f, tilted.x, .01f)
        assertEquals(bounds.centerY - 169.7056f, tilted.y, .01f)
    }

    @Test fun bananaContactIsInsideTheCurvedFruitInsteadOfInItsEmptyMiddle() {
        val sourceSize = Size(256f, 256f)
        val classic = BoardFruitSprite(R.drawable.board_fruit_classic_banana,
            Rect(12f, 15f, 244f, 240f), Offset(135f, 189f), sourceSize)
        val light = BoardFruitSprite(R.drawable.board_fruit_github_light_banana,
            Rect(12f, 15f, 244f, 241f), Offset(143f, 188f), sourceSize)
        val cell = Cell(5, 5)
        val pitch = Size(40f, 60f)
        val classicAim = classic.bitePoint(cell, pitch)
        val lightAim = light.bitePoint(cell, pitch)
        // A 51 px destination projects the two authored bite pixels from different raster origins.
        val rasterScale = 51f / 256f
        assertEquals(194 + 135 * rasterScale, classicAim.x, .01f)
        assertEquals(305 + 189 * rasterScale, classicAim.y, .01f)
        assertEquals(194 + 143 * rasterScale, lightAim.x, .01f)
        assertEquals(304 + 188 * rasterScale, lightAim.y, .01f)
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
