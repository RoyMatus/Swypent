package ru.itoltec.swypent.board

import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState

class SnakeArtworkTest {
    @Test fun everyPaletteSelectsDistinctHeadAndArmorWithClassicFallback() {
        val classic = snakeArtworkFor("classic")
        assertEquals(R.drawable.snake_head_classic, classic.head)
        assertEquals(R.drawable.snake_armor_classic, classic.armor)
        assertEquals(classic, snakeArtworkFor("retired-palette"))

        val artwork = GamePalettes.all.map { snakeArtworkFor(it.id) }
        assertEquals(12, artwork.map { it.head }.toSet().size)
        assertEquals(12, artwork.map { it.armor }.toSet().size)
    }

    @Test fun committedRotationAndInkSizeFitSquareAndRectangularCells() {
        val classic = snakeArtworkFor("classic").headBounds
        val rotations = mapOf(Direction.UP to 0f, Direction.RIGHT to 90f,
            Direction.DOWN to 180f, Direction.LEFT to 270f)
        rotations.forEach { (direction, degrees) ->
            assertEquals(degrees, direction.snakeRotation, .001f)
            assertEquals(90f / 256, classic.scaleFor(60f, 60f), .001f)
        }

        val horizontalScale = classic.scaleFor(40f, 80f)
        assertEquals(60f / 256, horizontalScale, .001f)
        val horizontalInkWidth = 256f * horizontalScale
        val horizontalInkHeight = 217f * horizontalScale
        val verticalInkWidth = 217f * horizontalScale
        val verticalInkHeight = 256f * horizontalScale
        assertEquals(horizontalInkWidth, verticalInkHeight, .001f)
        assertEquals(horizontalInkHeight, verticalInkWidth, .001f)
        assertEquals(127.5f, classic.centerX, .001f)
        assertEquals(128f, classic.centerY, .001f)

        val dracula = snakeArtworkFor("dracula").headBounds
        assertNotEquals(classic, dracula)
        assertEquals(128f, dracula.centerX, .001f)
        assertEquals(127.5f, dracula.centerY, .001f)
        assertEquals(60f / 253, dracula.scaleFor(40f, 80f), .001f)
    }

    @Test fun armorRowsFollowCanonicalRearNeighborForEveryForwardDirection() {
        val neighbors = mapOf(
            Direction.UP to listOf(Direction.DOWN, Direction.LEFT, Direction.RIGHT),
            Direction.RIGHT to listOf(Direction.LEFT, Direction.UP, Direction.DOWN),
            Direction.DOWN to listOf(Direction.UP, Direction.RIGHT, Direction.LEFT),
            Direction.LEFT to listOf(Direction.RIGHT, Direction.DOWN, Direction.UP)
        )
        neighbors.forEach { (forward, rears) ->
            val rows = rears.map { rear -> armorShape(forward, rear).row }
            assertEquals(listOf(0, 1, 2), rows)
            assertEquals(3, armorShape(forward, rear = null).row)
        }
    }

    @Test fun armorOrderIsStableAndNeverRepeatsNeighbors() {
        val seed = snakeArmorSeed("saved-game")
        val n = BoardGeometry.CAPACITY - 1
        val order = SnakeArmorOrder(seed)
        val actual = (1..n).map(order::slot)
        assertEquals((0..9).toSet(), actual.toSet())
        assertTrue(actual.zipWithNext().none { (first, second) -> first == second })
        assertEquals(actual, (1..n).map(SnakeArmorOrder(seed)::slot))
        assertTrue(actual != (1..n).map(SnakeArmorOrder(snakeArmorSeed("new-game"))::slot))
        assertTrue(actual.take(10) != actual.drop(10).take(10))
    }

    @Test fun tailKeepsItsBendUntilTheWholeScaleLeavesTheCorner() {
        val initial = GameState(
            listOf(Cell(5, 6), Cell(5, 5), Cell(5, 4), Cell(4, 4)),
            direction = Direction.DOWN,
        )
        val settled = initial.copy(body = listOf(Cell(5, 7)) + initial.body.dropLast(1))
        val next = settled.copy(body = listOf(Cell(5, 8)) + settled.body.dropLast(1))
        val pastCorner = next.copy(body = listOf(Cell(5, 9)) + next.body.dropLast(1))
        val movement = CommittedSnakeMotion()
        movement.commit(initial, settled, at = 0, deadline = 100)
        val oldSlice = movement.sample(100)
        assertNotNull(oldSlice)
        val oldMesh = tailMesh(requireNotNull(oldSlice))
        movement.commit(settled, next, at = 100, deadline = 200)
        val newMesh = tailMesh(requireNotNull(movement.sample(100)))
        assertArrayEquals(oldMesh, newMesh, .0001f)

        val tailLeavingCorner = tailMesh(requireNotNull(movement.sample(200)))
        movement.commit(next, pastCorner, at = 200, deadline = 300)
        assertArrayEquals(tailLeavingCorner, tailMesh(requireNotNull(movement.sample(200))), .0001f)
        assertNull(movement.sample(300))
    }

    private fun tailMesh(slice: MovementSlice): FloatArray {
        val mesh = FloatArray((ARMOR_MESH_ROWS + 1) * ARMOR_MESH_ROW_COORDINATES)
        val center = slice.armorStation(slice.after.body.lastIndex)
        assertTrue(slice.armorPath().fillMesh(center, mesh))
        return mesh
    }
}
