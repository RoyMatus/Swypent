package ru.itoltec.swypent

private const val HEAD_CELL_SPAN = 1.5f
private const val ARMOR_MATERIAL_COUNT = 7
private const val RIGHT_ANGLE = 90f
private const val HALF_TURN = 180f
private const val THREE_QUARTER_TURN = 270f

internal data class HeadInkBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f

    fun scaleFor(direction: Direction, cellWidth: Float, cellHeight: Float): Float {
        val width = right - left
        val height = bottom - top
        val horizontal = direction.dx != 0
        val rotatedWidth = if (horizontal) height else width
        val rotatedHeight = if (horizontal) width else height
        return HEAD_CELL_SPAN * minOf(cellWidth / rotatedWidth, cellHeight / rotatedHeight)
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

internal fun armorColumn(anatomicalIndex: Int): Int = (anatomicalIndex - 1) % ARMOR_MATERIAL_COUNT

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
