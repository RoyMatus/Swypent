package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

private const val ARMOR_TILE_SIZE = 192
private const val ARMOR_ANCHOR = 96f
private const val ARMOR_CELL_PITCH = 128f
private const val CELL_CENTER = .5f

@Composable
internal fun SnakeBoard(state: GameState, palette: GamePalette) {
    val resources = LocalContext.current.resources
    val artwork = remember(resources, palette.id) { SnakeBoardArtwork(resources, snakeArtworkFor(palette.id)) }
    Canvas(Modifier.fillMaxSize().testTag("snakeBoard")) {
        drawIntoCanvas { artwork.draw(it.nativeCanvas, size, state) }
    }
}

private class SnakeBoardArtwork(resources: Resources, private val art: SnakeArtworkResources) {
    private val head = requireNotNull(BitmapFactory.decodeResource(resources, art.head))
    private val armor = requireNotNull(BitmapFactory.decodeResource(resources, art.armor))
    private val headDestination = RectF(0f, 0f, head.width.toFloat(), head.height.toFloat())
    private val armorSource = Rect()
    private val armorDestination = RectF(-ARMOR_ANCHOR, -ARMOR_ANCHOR, ARMOR_ANCHOR, ARMOR_ANCHOR)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: NativeCanvas, size: Size, state: GameState) {
        val cellSize = Size(size.width / BoardGeometry.WIDTH, size.height / BoardGeometry.HEIGHT)
        val saved = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        for (index in state.body.lastIndex downTo 1) {
            drawArmor(canvas, state.body, index, cellSize)
        }
        drawHead(canvas, state.body.first(), state.direction, cellSize)
        canvas.restoreToCount(saved)
    }

    private fun drawArmor(canvas: NativeCanvas, body: List<Cell>, index: Int, cellSize: Size) {
        val cell = body[index]
        val forward = directionFrom(cell, body[index - 1])
        val rear = body.getOrNull(index + 1)?.let { directionFrom(cell, it) }
        val sourceLeft = armorColumn(index) * ARMOR_TILE_SIZE
        val sourceTop = armorShape(forward, rear).row * ARMOR_TILE_SIZE
        armorSource.set(sourceLeft, sourceTop, sourceLeft + ARMOR_TILE_SIZE, sourceTop + ARMOR_TILE_SIZE)

        val saved = canvas.save()
        canvas.translateToCellCenter(cell, cellSize)
        // The local tile rotates before the board's potentially unequal axis scales are applied.
        canvas.scale(cellSize.width / ARMOR_CELL_PITCH, cellSize.height / ARMOR_CELL_PITCH)
        canvas.rotate(forward.snakeRotation)
        canvas.drawBitmap(armor, armorSource, armorDestination, paint)
        canvas.restoreToCount(saved)
    }

    private fun drawHead(canvas: NativeCanvas, cell: Cell, direction: Direction, cellSize: Size) {
        val scale = art.headBounds.scaleFor(direction, cellSize.width, cellSize.height)
        val saved = canvas.save()
        canvas.translateToCellCenter(cell, cellSize)
        canvas.rotate(direction.snakeRotation)
        canvas.scale(scale, scale)
        canvas.translate(-art.headBounds.centerX, -art.headBounds.centerY)
        canvas.drawBitmap(head, null, headDestination, paint)
        canvas.restoreToCount(saved)
    }
}

private fun NativeCanvas.translateToCellCenter(cell: Cell, cellSize: Size) {
    translate((cell.x + CELL_CENTER) * cellSize.width, (cell.y + CELL_CENTER) * cellSize.height)
}

private fun directionFrom(cell: Cell, neighbor: Cell): Direction {
    val dx = neighbor.x - cell.x
    val dy = neighbor.y - cell.y
    return Direction.entries.first { it.dx == dx && it.dy == dy }
}
