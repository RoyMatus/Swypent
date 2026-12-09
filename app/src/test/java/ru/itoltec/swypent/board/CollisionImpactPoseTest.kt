package ru.itoltec.swypent.board

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameState

class CollisionImpactPoseTest {
    private val engine = GameEngine(Random(4))

    @Test fun allFourWallsUseTheirActualEdgeAndRotateWithoutMirroring() {
        val cases = listOf(
            WallCase(Direction.RIGHT, Cell(11, 9), ImpactPoint(12f, 9.5f), ImpactPoint(2f, 1f)),
            WallCase(Direction.DOWN, Cell(5, 19), ImpactPoint(5.5f, 20f), ImpactPoint(-1f, 2f)),
            WallCase(Direction.LEFT, Cell(0, 9), ImpactPoint(0f, 9.5f), ImpactPoint(-2f, -1f)),
            WallCase(Direction.UP, Cell(6, 0), ImpactPoint(6.5f, 0f), ImpactPoint(1f, -2f))
        )
        for (case in cases) {
            val pose = wallPose(case.head, case.heading)
            assertEquals(CollisionImpactKind.WALL, pose.kind)
            assertEquals(case.heading, pose.heading)
            assertNull(pose.struckIndex)
            assertEquals(case.anchor, pose.anchor)
            assertEquals(case.rotated, pose.orient(2f, 1f))
        }
    }

    @Test fun bufferedFatalTurnCapturesTheBentPlateAndLegalTailMoveRemainsPlayable() {
        val tailLoop = GameState(listOf(Cell(5, 5), Cell(5, 6), Cell(6, 6), Cell(6, 5)), Direction.UP)
        val queued = requireNotNull(engine.turn(tailLoop, Direction.RIGHT))
        val legalStep = engine.step(queued)
        assertFalse(legalStep.gameOver)
        assertEquals(Cell(6, 5), legalStep.body.first())
        assertNull(CollisionImpactPose.fromStep(queued, legalStep))

        val before = requireNotNull(engine.turn(queued.copy(body = queued.body + Cell(7, 5)), Direction.DOWN))
        val terminal = engine.step(before, manual = true)
        val pose = requireNotNull(CollisionImpactPose.fromStep(before, terminal))
        assertTrue(terminal.gameOver)
        assertEquals(before.body, terminal.body)
        assertEquals(before.score, terminal.score)
        assertTrue(terminal.turns.isEmpty())
        assertEquals(CollisionImpactKind.SELF, pose.kind)
        assertEquals(Direction.RIGHT, pose.heading)
        assertEquals(3, pose.struckIndex)
        // The elbow's incoming alpha edge is 49 atlas pixels to the left of cell center at 128 px/cell.
        assertEquals(6.5f - 49f / 128f + .025f, pose.anchor.x, EPSILON)
        assertEquals(5.5f, pose.anchor.y, EPSILON)
        assertNull(CollisionImpactPose.fromStep(terminal, engine.step(terminal)))
    }

    @Test fun onlyAnatomicalNeighborsReceiveTheDelayedSelfImpact() {
        val before = GameState(listOf(
            Cell(6, 9), Cell(5, 9), Cell(4, 9), Cell(4, 10), Cell(4, 11),
            Cell(5, 11), Cell(6, 11), Cell(7, 11), Cell(7, 10), Cell(7, 9),
            Cell(7, 8), Cell(7, 7), Cell(7, 6), Cell(7, 5), Cell(7, 4)
        ))
        val pose = requireNotNull(CollisionImpactPose.fromStep(before, engine.step(before)))
        val struck = requireNotNull(pose.struckIndex)
        assertEquals(9, struck)
        val plateAt80 = pose.armor(struck, 80)
        assertTrue(plateAt80.offset.x > 0f)
        assertTrue(plateAt80.rgbGain > 1f)
        assertEquals(1f, pose.armor(struck + 1, 80).rgbGain, EPSILON)
        assertEquals(-pose.armor(struck + 1, 80).offset.y, pose.armor(struck - 1, 80).offset.y, EPSILON)
        assertStill(pose.armor(struck + 4, 200))
        assertTrue(abs(pose.armor(struck + 4, 400).offset.x) > EPSILON)
        assertStill(pose.armor(struck + 5, 400))
        for (index in 1 until before.body.size) assertStill(pose.armor(index, 840))
    }

    @Test fun headStartsAtContactUsingTheActualRectangularRendererScaleAndReturnsToRest() {
        val cases = listOf(Cell(11, 9) to Direction.RIGHT, Cell(6, 0) to Direction.UP)
        val cellWidth = 48f
        val cellHeight = 24f
        for ((head, direction) in cases) {
            val pose = wallPose(head, direction)
            for (palette in GamePalettes.all) {
                val bounds = snakeArtworkFor(palette.id).headBounds
                val pitch = if (direction == Direction.RIGHT) cellWidth else cellHeight
                val fitted = bounds.scaleFor(cellWidth, cellHeight)
                val expectedNose = (bounds.bottom - bounds.top) * fitted / (2f * pitch)
                val nose = pose.noseReach(palette.id, cellWidth, cellHeight)
                assertEquals(expectedNose, nose, EPSILON)
                val contact = pose.head(0, nose)
                val extension = pose.orient(nose, 0f)
                assertEquals(pose.anchor.x, head.x + .5f + contact.offset.x + extension.x, EPSILON)
                assertEquals(pose.anchor.y, head.y + .5f + contact.offset.y + extension.y, EPSILON)
                assertTrue(pose.head(80, nose).forwardScale < 1f)
                assertTrue(pose.head(200, nose).forwardScale > 1f)
                val rest = pose.head(840, nose)
                assertEquals(0f, rest.offset.x, EPSILON)
                assertEquals(0f, rest.offset.y, EPSILON)
                assertEquals(1f, rest.forwardScale, EPSILON)
                assertEquals(1f, rest.acrossScale, EPSILON)
            }
        }
    }

    @Test fun oldRoundBoundaryAndFinalGrowthDoNotCreateAnImpact() {
        val initial = engine.newGame(1)
        val nearBoundary = initial.copy(score = 79_999,
            food = Food(initial.body.first().move(initial.direction), Fruit.CHERRY))
        val afterBoundary = engine.step(nearBoundary)
        assertTrue(afterBoundary.score > 80_000L)
        assertNull(CollisionImpactPose.fromStep(nearBoundary, afterBoundary))

        val path = (0 until BoardGeometry.HEIGHT).flatMap { row ->
            val columns = 0 until BoardGeometry.WIDTH
            (if (row % 2 == 0) columns.toList() else columns.reversed().toList()).map { Cell(it, row) }
        }
        val oneFreeCell = GameState(path.dropLast(1).reversed(), Direction.LEFT,
            food = Food(path.last(), Fruit.CHERRY))
        val full = engine.step(oneFreeCell)
        assertTrue(full.gameOver)
        assertTrue(full.boardFull)
        assertNull(CollisionImpactPose.fromStep(oneFreeCell, full))
    }

    private fun wallPose(head: Cell, heading: Direction): CollisionImpactPose {
        val rear = Direction.entries.single { it.opposes(heading) }
        val before = GameState(listOf(head, head.move(rear), head.move(rear).move(rear)), heading)
        return requireNotNull(CollisionImpactPose.fromStep(before, engine.step(before)))
    }

    private fun assertStill(armor: ImpactScalePose) {
        assertEquals(0f, armor.offset.x, EPSILON)
        assertEquals(0f, armor.offset.y, EPSILON)
        assertEquals(1f, armor.rgbGain, EPSILON)
    }

    private data class WallCase(
        val heading: Direction,
        val head: Cell,
        val anchor: ImpactPoint,
        val rotated: ImpactPoint
    )

    companion object {
        private const val EPSILON = .00001f
    }
}
