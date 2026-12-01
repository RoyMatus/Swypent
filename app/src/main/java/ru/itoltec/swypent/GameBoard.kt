package ru.itoltec.swypent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag

private const val EYE_FORWARD = .17f
private const val EYE_SPACING = .19f
private const val EYE_RADIUS = .12f
private const val PUPIL_RADIUS = .063f
private const val PUPIL_FORWARD = .02f
private val PupilColor = Color(0xff121927)

@Composable
internal fun SnakeBoard(state: GameState, palette: GamePalette) {
    val material = blockMaterial(palette)
    val color = palette.piece(MosaicShape.S)
    val headColor = lerp(color, palette.piece(MosaicShape.I), .50f)
    Canvas(Modifier.fillMaxSize().testTag("snakeBoard")) {
        val step = Size(size.width / BoardGeometry.WIDTH, size.height / BoardGeometry.HEIGHT)
        val unit = minOf(step.width, step.height)
        val tail = state.body.last()
        for (cell in state.body.asReversed()) {
            val head = cell == state.body.first()
            val tailInset = if (cell == tail) .19f else 0f
            val top = Offset((cell.x + .05f + tailInset) * step.width, (cell.y + .05f + tailInset) * step.height)
            val bounds = Size(step.width * (.90f - 2 * tailInset), step.height * (.90f - 2 * tailInset))
            val shade = if (head) headColor else color
            bevelBlock(top, bounds, shade, palette.finish, palette.texture, material = material,
                type = if (head) MosaicShape.I else MosaicShape.S)
        }
        val head = state.body.first()
        val center = Offset((head.x + .5f) * step.width, (head.y + .5f) * step.height)
        val heading = Offset(state.direction.dx * step.width, state.direction.dy * step.height)
        val across = Offset(-state.direction.dy * step.width, state.direction.dx * step.height)
        for (side in listOf(-1, 1)) {
            val eye = center + heading * EYE_FORWARD + across * (EYE_SPACING * side)
            drawCircle(Color.White, unit * EYE_RADIUS, eye)
            drawCircle(PupilColor, unit * PUPIL_RADIUS, eye + heading * PUPIL_FORWARD)
        }
    }
}
