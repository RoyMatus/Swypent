package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
internal fun SnakeBoard(
    state: GameState,
    palette: GamePalette,
    impact: CollisionImpactPose? = null,
    impactElapsedMs: Long = 0L,
) {
    val resources = LocalContext.current.resources
    val artwork = remember(resources, palette.id) { SnakeBoardArtwork(resources, snakeArtworkFor(palette.id)) }
    val effect = remember(resources, palette.id, impact) {
        impact?.let { ImpactArtwork(resources, palette.id, it) }
    }
    Canvas(Modifier.fillMaxSize().testTag("snakeBoard")) {
        drawIntoCanvas {
            artwork.draw(it.nativeCanvas, size, state, effect, impactElapsedMs)
        }
    }
}

private class SnakeBoardArtwork(resources: Resources, private val art: SnakeArtworkResources) {
    private val head = requireNotNull(BitmapFactory.decodeResource(resources, art.head))
    private val armor = requireNotNull(BitmapFactory.decodeResource(resources, art.armor))
    private val headDestination = RectF(0f, 0f, head.width.toFloat(), head.height.toFloat())
    private val armorSource = Rect()
    private val armorDestination = RectF(-ARMOR_ANCHOR, -ARMOR_ANCHOR, ARMOR_ANCHOR, ARMOR_ANCHOR)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val gainPaint = Paint(paint)
    private val gainMatrix = ColorMatrix()

    fun draw(
        canvas: NativeCanvas,
        size: Size,
        state: GameState,
        effect: ImpactArtwork?,
        elapsedMs: Long,
    ) {
        if (size.isEmpty()) return
        val cellSize = Size(size.width / BoardGeometry.WIDTH, size.height / BoardGeometry.HEIGHT)
        val impact = effect?.pose
        val saved = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        for (index in state.body.lastIndex downTo 1) {
            drawArmor(canvas, state.body, index, cellSize, impact?.armor(index, elapsedMs))
        }
        val direction = impact?.heading ?: state.direction
        val headScale = art.headBounds.scaleFor(direction, cellSize.width, cellSize.height)
        drawHead(canvas, state.body.first(), direction, cellSize, headScale, effect?.head(elapsedMs, cellSize))
        effect?.draw(canvas, cellSize, elapsedMs, paint)
        canvas.restoreToCount(saved)
    }

    private fun drawArmor(
        canvas: NativeCanvas,
        body: List<Cell>,
        index: Int,
        cellSize: Size,
        pose: ImpactScalePose?,
    ) {
        val cell = body[index]
        val forward = directionFrom(cell, body[index - 1])
        val rear = body.getOrNull(index + 1)?.let { directionFrom(cell, it) }
        val sourceLeft = armorColumn(index) * ARMOR_TILE_SIZE
        val sourceTop = armorShape(forward, rear).row * ARMOR_TILE_SIZE
        armorSource.set(sourceLeft, sourceTop, sourceLeft + ARMOR_TILE_SIZE, sourceTop + ARMOR_TILE_SIZE)

        val saved = canvas.save()
        canvas.translateToCellCenter(cell, cellSize, pose?.offset)
        // The local tile rotates before the board's potentially unequal axis scales are applied.
        canvas.scale(cellSize.width / ARMOR_CELL_PITCH, cellSize.height / ARMOR_CELL_PITCH)
        canvas.rotate(forward.snakeRotation)
        val gain = pose?.rgbGain ?: 1f
        val armorPaint = if (gain == 1f) paint else {
            gainMatrix.setScale(gain, gain, gain, 1f)
            gainPaint.colorFilter = ColorMatrixColorFilter(gainMatrix)
            gainPaint
        }
        canvas.drawBitmap(armor, armorSource, armorDestination, armorPaint)
        canvas.restoreToCount(saved)
    }

    private fun drawHead(
        canvas: NativeCanvas,
        cell: Cell,
        direction: Direction,
        cellSize: Size,
        scale: Float,
        pose: ImpactHeadPose?,
    ) {
        val saved = canvas.save()
        canvas.translateToCellCenter(cell, cellSize, pose?.offset)
        canvas.rotate(direction.snakeRotation)
        canvas.scale(scale * (pose?.acrossScale ?: 1f), scale * (pose?.forwardScale ?: 1f))
        canvas.translate(-art.headBounds.centerX, -art.headBounds.centerY)
        canvas.drawBitmap(head, null, headDestination, paint)
        canvas.restoreToCount(saved)
    }
}

private class ImpactArtwork(resources: Resources, private val paletteId: String, val pose: CollisionImpactPose) {
    private val clip = ImpactAtlases.load(resources).clip(paletteId, pose.kind.id)
    private val bitmap = requireNotNull(BitmapFactory.decodeResource(resources, clip.drawableRes))
    private val source = Rect()
    private val destination = RectF(clip.leftCells, clip.topCells,
        clip.leftCells + clip.widthCells, clip.topCells + clip.heightCells)
    private var lastCellSize = Size.Zero
    private var noseReach = 0f

    fun head(elapsedMs: Long, cellSize: Size): ImpactHeadPose {
        if (cellSize != lastCellSize) {
            noseReach = pose.noseReach(paletteId, cellSize.width, cellSize.height)
            lastCellSize = cellSize
        }
        return pose.head(elapsedMs, noseReach)
    }

    fun draw(canvas: NativeCanvas, cellSize: Size, elapsedMs: Long, paint: Paint) {
        val frame = clip.frameAt(elapsedMs) ?: return
        source.set(frame.srcX, frame.srcY, frame.srcX + frame.width, frame.srcY + frame.height)
        val saved = canvas.save()
        canvas.translate(pose.anchor.x * cellSize.width, pose.anchor.y * cellSize.height)
        canvas.scale(cellSize.width, cellSize.height)
        // The impact atlas points right, while the base snake artwork points up.
        canvas.rotate(pose.heading.snakeRotation - Direction.RIGHT.snakeRotation)
        canvas.drawBitmap(bitmap, source, destination, paint)
        canvas.restoreToCount(saved)
    }
}

private fun NativeCanvas.translateToCellCenter(cell: Cell, cellSize: Size, offset: ImpactPoint?) {
    translate((cell.x + CELL_CENTER + (offset?.x ?: 0f)) * cellSize.width,
        (cell.y + CELL_CENTER + (offset?.y ?: 0f)) * cellSize.height)
}

private fun directionFrom(cell: Cell, neighbor: Cell): Direction {
    val dx = neighbor.x - cell.x
    val dy = neighbor.y - cell.y
    return Direction.entries.first { it.dx == dx && it.dy == dy }
}
