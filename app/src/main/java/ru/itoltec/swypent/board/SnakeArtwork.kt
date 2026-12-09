package ru.itoltec.swypent.board

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction

private const val HEAD_CELL_SPAN = 1.5f
private const val RIGHT_ANGLE = 90f
private const val HALF_TURN = 180f
private const val THREE_QUARTER_TURN = 270f

internal data class HeadInkBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun scaleFor(cellWidth: Float, cellHeight: Float): Float {
        val width = right - left
        val height = bottom - top
        // Keep the existing horizontal size as the scale for every facing. Rotation changes
        // the ink bounds' screen-space width and height, but not the artwork's scale.
        return HEAD_CELL_SPAN * minOf(cellWidth / height, cellHeight / width)
    }
}

internal data class SnakeArtworkResources(val head: Int, val armor: Int, val headBounds: HeadInkBounds)

// Exclusive right/bottom coordinates for the alpha >= 8 bounds in art-pack v2.
private val snakeArtworkResources = mapOf(
    "classic" to SnakeArtworkResources(R.drawable.snake_head_classic, R.drawable.snake_armor_classic,
        HeadInkBounds(19, 0, 236, 256)),
    "monokai" to SnakeArtworkResources(R.drawable.snake_head_monokai, R.drawable.snake_armor_monokai,
        HeadInkBounds(12, 0, 244, 256)),
    "gruvbox" to SnakeArtworkResources(R.drawable.snake_head_gruvbox, R.drawable.snake_armor_gruvbox,
        HeadInkBounds(15, 0, 241, 256)),
    "vscode" to SnakeArtworkResources(R.drawable.snake_head_vscode, R.drawable.snake_armor_vscode,
        HeadInkBounds(19, 0, 236, 256)),
    "dracula" to SnakeArtworkResources(R.drawable.snake_head_dracula, R.drawable.snake_armor_dracula,
        HeadInkBounds(0, 1, 256, 254)),
    "nord" to SnakeArtworkResources(R.drawable.snake_head_nord, R.drawable.snake_armor_nord,
        HeadInkBounds(12, 0, 244, 256)),
    "solarized_light" to SnakeArtworkResources(R.drawable.snake_head_solarized_light,
        R.drawable.snake_armor_solarized_light, HeadInkBounds(5, 0, 250, 256)),
    "solarized_dark" to SnakeArtworkResources(R.drawable.snake_head_solarized_dark,
        R.drawable.snake_armor_solarized_dark, HeadInkBounds(9, 0, 246, 256)),
    "github_light" to SnakeArtworkResources(R.drawable.snake_head_github_light,
        R.drawable.snake_armor_github_light, HeadInkBounds(15, 0, 240, 256)),
    "tokyo_night" to SnakeArtworkResources(R.drawable.snake_head_tokyo_night, R.drawable.snake_armor_tokyo_night,
        HeadInkBounds(5, 0, 250, 256)),
    "catppuccin" to SnakeArtworkResources(R.drawable.snake_head_catppuccin, R.drawable.snake_armor_catppuccin,
        HeadInkBounds(11, 0, 244, 255)),
    "synthwave_84" to SnakeArtworkResources(R.drawable.snake_head_synthwave_84, R.drawable.snake_armor_synthwave_84,
        HeadInkBounds(2, 0, 254, 256))
)

internal fun snakeArtworkFor(paletteId: String): SnakeArtworkResources =
    snakeArtworkResources.getValue(GamePalettes.find(paletteId).id)

internal val Direction.snakeRotation: Float get() = when (this) {
    Direction.UP -> 0f
    Direction.RIGHT -> RIGHT_ANGLE
    Direction.DOWN -> HALF_TURN
    Direction.LEFT -> THREE_QUARTER_TURN
}

// Matches the top-to-bottom row order of every v2 atlas.
internal enum class ArmorShape { STRAIGHT, REAR_LEFT, REAR_RIGHT, TAIL;
    val row: Int get() = ordinal
}

internal fun armorShape(forward: Direction, rear: Direction?): ArmorShape {
    if (rear == null) return ArmorShape.TAIL

    // Signed side of the rear neighbor in the local, UP-facing tile coordinates.
    val rearSide = forward.dx * rear.dy - forward.dy * rear.dx
    return when {
        rearSide < 0 -> ArmorShape.REAR_LEFT
        rearSide > 0 -> ArmorShape.REAR_RIGHT
        else -> ArmorShape.STRAIGHT
    }
}

internal const val ARMOR_ANCHOR = 96f
internal const val ARMOR_CELL_PITCH = 128f
internal const val ARMOR_MESH_CROP = 33
internal const val ARMOR_MESH_ROWS = 24
internal const val ARMOR_MESH_ROW_COORDINATES = 4
private const val ARMOR_TILE_HALF_LENGTH = ARMOR_ANCHOR / ARMOR_CELL_PITCH
private const val ARMOR_MESH_HALF_WIDTH = (ARMOR_ANCHOR - ARMOR_MESH_CROP) / ARMOR_CELL_PITCH
private const val ARMOR_CELL_CENTER = .5f
private const val ARMOR_CORNER_RADIUS = .5f
private const val QUARTER_TURN_RADIANS = (Math.PI / 2).toFloat()

/** One path through the committed cells, shared by every row of every deforming scale. */
internal class ArmorScalePath(private val body: List<Cell>, private val tailTrail: List<Cell> = emptyList()) {
    private val lastStation = body.lastIndex + tailTrail.size

    // At rest the last scale can still straddle the bend in the first released tail cell.
    fun hasRearBend(): Boolean =
        body.lastIndex > 0 && (body.lastIndex..minOf(body.size, lastStation - 1)).any(::cornerAt)

    fun fillMesh(center: Float, vertices: FloatArray): Boolean {
        val firstTouched = (center - ARMOR_TILE_HALF_LENGTH).roundToInt().coerceAtLeast(1)
        val lastTouched = (center + ARMOR_TILE_HALF_LENGTH).roundToInt().coerceAtMost(lastStation - 1)
        if ((firstTouched..lastTouched).none(::cornerAt)) return false

        for (row in 0..ARMOR_MESH_ROWS) {
            val distance = center + ARMOR_TILE_HALF_LENGTH * (2f * row / ARMOR_MESH_ROWS - 1f)
            fillRow(distance, row * ARMOR_MESH_ROW_COORDINATES, vertices)
        }
        return true
    }

    private fun cell(station: Int): Cell =
        if (station < body.size) body[station] else tailTrail[station - body.size]

    private fun cornerAt(station: Int): Boolean = corner(cell(station - 1), cell(station + 1))

    private fun corner(ahead: Cell, behind: Cell): Boolean = ahead.x != behind.x && ahead.y != behind.y

    private fun fillRow(distance: Float, offset: Int, vertices: FloatArray) {
        val station = distance.roundToInt().coerceIn(0, lastStation)
        val place = cell(station)
        val ahead = cell((station - 1).coerceAtLeast(0))
        val behind = cell((station + 1).coerceAtMost(lastStation))
        val forward = station - distance
        val bends = corner(ahead, behind)
        val angle = (forward + ARMOR_CORNER_RADIUS) * QUARTER_TURN_RADIANS
        val cosine = if (bends) cos(angle) else 1f
        val sine = if (bends) sin(angle) else 0f
        val inX = if (bends) place.x - behind.x else ahead.x.compareTo(behind.x)
        val inY = if (bends) place.y - behind.y else ahead.y.compareTo(behind.y)
        val outX = ahead.x - place.x
        val outY = ahead.y - place.y
        val along = if (bends) ARMOR_CORNER_RADIUS * (sine - 1f) else forward
        val across = ARMOR_CORNER_RADIUS * (1f - cosine)
        val x = place.x + ARMOR_CELL_CENTER + along * inX + across * outX
        val y = place.y + ARMOR_CELL_CENTER + along * inY + across * outY
        val normalX = -(cosine * inY + sine * outY) * ARMOR_MESH_HALF_WIDTH
        val normalY = (cosine * inX + sine * outX) * ARMOR_MESH_HALF_WIDTH
        vertices[offset] = x - normalX
        vertices[offset + 1] = y - normalY
        val rightVertex = offset + 2
        vertices[rightVertex] = x + normalX
        vertices[rightVertex + 1] = y + normalY
    }
}
