package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
private const val OPAQUE_ALPHA = 255

@Composable
internal fun SnakeBoard(
    state: GameState,
    palette: GamePalette,
    armorSeed: Long = 0L,
    impact: CollisionImpactPose? = null,
    impactElapsedMs: Long = 0L,
    faceTime: () -> Long = { -1L },
    sampleMovement: () -> MovementSlice? = { null },
) {
    val resources = LocalContext.current.resources
    val artwork = remember(resources, palette.id) {
        SnakeBoardArtwork(resources, snakeArtworkFor(palette.id), palette.id)
    }
    val effect = remember(resources, palette.id, impact) {
        impact?.let { ImpactArtwork(resources, palette.id, it) }
    }
    val materialOrder = remember(armorSeed) { SnakeArmorOrder(armorSeed) }
    SideEffect { artwork.materialOrder = materialOrder }
    Canvas(Modifier.fillMaxSize().testTag("snakeBoard")) {
        drawIntoCanvas {
            artwork.facePlayedMs = if (effect == null) faceTime() else -1L
            val motion = if (effect == null) sampleMovement() else null
            artwork.draw(it.nativeCanvas, size, state, effect, impactElapsedMs, motion)
        }
    }
}

private class SnakeBoardArtwork(resources: Resources, private val art: SnakeArtworkResources, paletteId: String) {
    var facePlayedMs = -1L
    private val blinkArt = SnakeBlinkArt(resources, paletteId)
    private val tongueArt = SnakeTongueArt(resources, paletteId)
    private val head = requireNotNull(BitmapFactory.decodeResource(resources, art.head))
    private val armor = requireNotNull(BitmapFactory.decodeResource(resources, art.armor))
    private val headDestination = RectF(0f, 0f, head.width.toFloat(), head.height.toFloat())
    private val armorSource = Rect()
    private val armorDestination = RectF(-ARMOR_ANCHOR, -ARMOR_ANCHOR, ARMOR_ANCHOR, ARMOR_ANCHOR)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val gainPaint = Paint(paint)
    private val mixPaint = Paint(paint)
    private val previousSource = Rect()
    private val plusMode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val gainMatrix = ColorMatrix()

    var materialOrder by mutableStateOf(SnakeArmorOrder(0L))

    fun draw(
        canvas: NativeCanvas,
        size: Size,
        state: GameState,
        effect: ImpactArtwork?,
        elapsedMs: Long,
        motion: MovementSlice?,
    ) {
        if (size.isEmpty()) return
        val cellSize = Size(size.width / BoardGeometry.WIDTH, size.height / BoardGeometry.HEIGHT)
        val impact = effect?.pose
        val saved = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        val visible = motion?.after ?: state
        val lastIndex = visible.body.lastIndex
        for (index in lastIndex downTo 1) {
            if (effect == null || elapsedMs < SegmentFireworkTiming.start(index, lastIndex)) {
                drawArmor(canvas, visible.body, index, cellSize, impact?.armor(index, elapsedMs), motion)
            }
        }
        if (effect == null || elapsedMs < SegmentFireworkTiming.start(0, lastIndex)) {
            val direction = impact?.heading ?: visible.direction
            val headScale = art.headBounds.scaleFor(direction, cellSize.width, cellSize.height)
            val headPose = effect?.head(elapsedMs, cellSize)
            drawHead(canvas, visible.body.first(), direction, cellSize, headScale, headPose, motion)
        }
        effect?.draw(canvas, cellSize, elapsedMs, paint)
        effect?.fireworks?.draw(canvas, state.body, cellSize.width, cellSize.height, elapsedMs)
        canvas.restoreToCount(saved)
    }

    private fun drawArmor(
        canvas: NativeCanvas,
        body: List<Cell>,
        index: Int,
        cellSize: Size,
        pose: ImpactScalePose?,
        motion: MovementSlice?,
    ) {
        val cell = body[index]
        val forward = directionFrom(cell, body[index - 1])
        val rear = body.getOrNull(index + 1)?.let { directionFrom(cell, it) }
        val sourceLeft = materialOrder.slot(index) * ARMOR_TILE_SIZE
        val nextRow = armorShape(forward, rear).row
        val priorRow = motion?.let { m ->
            val i = minOf(index, m.before.body.lastIndex)
            val priorRear = m.before.body.getOrNull(i + 1)?.let { directionFrom(m.before.body[i], it) }
            if (i == 0) nextRow else armorShape(m.priorDirection(i), priorRear).row
        } ?: nextRow
        val sourceTop = nextRow * ARMOR_TILE_SIZE
        armorSource.set(sourceLeft, sourceTop, sourceLeft + ARMOR_TILE_SIZE, sourceTop + ARMOR_TILE_SIZE)

        val saved = canvas.save()
        if (motion == null) canvas.translateToCellCenter(cell, cellSize, pose?.offset)
        else canvas.translate(motion.centerX(index) * cellSize.width, motion.centerY(index) * cellSize.height)
        // The local tile rotates before the board's potentially unequal axis scales are applied.
        canvas.scale(cellSize.width / ARMOR_CELL_PITCH, cellSize.height / ARMOR_CELL_PITCH)
        val priorRotation = motion?.priorDirection(index)?.snakeRotation ?: forward.snakeRotation
        canvas.rotate(motion?.angle(priorRotation, forward.snakeRotation) ?: forward.snakeRotation)
        val gain = pose?.rgbGain ?: 1f
        val armorPaint = if (gain == 1f) paint else {
            gainMatrix.setScale(gain, gain, gain, 1f)
            gainPaint.colorFilter = ColorMatrixColorFilter(gainMatrix)
            gainPaint
        }
        if (motion == null || priorRow == nextRow) canvas.drawBitmap(armor, armorSource, armorDestination, armorPaint)
        else {
            val layer = canvas.saveLayer(armorDestination, null)
            mixPaint.alpha = ((1f - motion.t) * OPAQUE_ALPHA).toInt()
            val oldTop = priorRow * ARMOR_TILE_SIZE
            previousSource.set(sourceLeft, oldTop, sourceLeft + ARMOR_TILE_SIZE, oldTop + ARMOR_TILE_SIZE)
            canvas.drawBitmap(armor, previousSource, armorDestination, mixPaint)
            mixPaint.alpha = OPAQUE_ALPHA - mixPaint.alpha
            mixPaint.xfermode = plusMode
            canvas.drawBitmap(armor, armorSource, armorDestination, mixPaint)
            mixPaint.xfermode = null
            canvas.restoreToCount(layer)
        }
        canvas.restoreToCount(saved)
    }

    private fun drawHead(
        canvas: NativeCanvas,
        cell: Cell,
        direction: Direction,
        cellSize: Size,
        scale: Float,
        pose: ImpactHeadPose?,
        motion: MovementSlice?,
    ) {
        val saved = canvas.save()
        if (motion == null) canvas.translateToCellCenter(cell, cellSize, pose?.offset)
        else canvas.translate(motion.centerX(0) * cellSize.width, motion.centerY(0) * cellSize.height)
        val priorRotation = motion?.before?.direction?.snakeRotation ?: direction.snakeRotation
        val faceAngle = motion?.angle(priorRotation, direction.snakeRotation) ?: direction.snakeRotation
        canvas.rotate(faceAngle)
        val currentScale = motion?.let {
            val oldScale = art.headBounds.scaleFor(it.before.direction, cellSize.width, cellSize.height)
            oldScale + (scale - oldScale) * it.t
        } ?: scale
        canvas.scale(currentScale * (pose?.acrossScale ?: 1f), currentScale * (pose?.forwardScale ?: 1f))
        canvas.translate(-art.headBounds.centerX, -art.headBounds.centerY)
        val flickFrame = snakeFlickFrame(facePlayedMs)
        if (flickFrame >= 0) {
            // Derive cell pitch along the rotating head axes, including non-square cells.
            val radians = Math.toRadians(faceAngle.toDouble())
            val s = kotlin.math.sin(radians)
            val c = kotlin.math.cos(radians)
            val forward = 1.0 / kotlin.math.hypot(s / cellSize.width, c / cellSize.height)
            val cross = 1.0 / kotlin.math.hypot(c / cellSize.width, s / cellSize.height)
            tongueArt.draw(canvas, paint, flickFrame, cross.toFloat() / currentScale, forward.toFloat() / currentScale)
        }
        canvas.drawBitmap(head, null, headDestination, paint)
        blinkArt.draw(canvas, paint, facePlayedMs)
        canvas.restoreToCount(saved)
    }
}

private class ImpactArtwork(resources: Resources, private val paletteId: String, val pose: CollisionImpactPose) {
    val fireworks = SegmentFireworks(resources, paletteId, pose)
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
