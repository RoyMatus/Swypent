package ru.itoltec.swypent.board

import android.content.res.Resources
import android.graphics.Bitmap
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import ru.itoltec.swypent.appearance.GamePalette
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.control.SegmentFireworkTiming

internal const val ARMOR_TILE_SIZE = 192
private const val ARMOR_MESH_COLUMNS = 1
private const val CELL_CENTER = .5f

@Composable
internal fun SnakeBoard(
    state: GameState,
    palette: GamePalette,
    armorSeed: Long = 0L,
    impact: CollisionImpactPose? = null,
    impactElapsedMs: Long = 0L,
    faceTime: () -> Long = { -1L },
    biteCue: () -> SnakeBiteCue? = { null },
    sampleMovement: () -> MovementSlice? = { null },
    lightingTime: () -> Long = { -1L },
    fruitSprite: BoardFruitSprite? = null,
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
            val cue = if (effect == null) biteCue()?.takeIf { it.food == state.food } else null
            artwork.fruitBite = cue?.let { SnakeBoardBite(it, checkNotNull(fruitSprite)) }
            val motion = if (effect == null) sampleMovement() else null
            val lightingPlayedMs = if (effect == null) lightingTime() else -1L
            artwork.draw(it.nativeCanvas, size, state, effect, impactElapsedMs, motion, lightingPlayedMs)
        }
    }
}

internal data class SnakeBoardBite(val cue: SnakeBiteCue, val sprite: BoardFruitSprite)

internal class SnakeBoardArtwork(
    resources: Resources,
    private val art: SnakeArtworkResources,
    paletteId: String,
    lightingEnabled: Boolean = true,
    private val batchLighting: Boolean = true,
) {
    var facePlayedMs = -1L
    var fruitBite: SnakeBoardBite? = null
    private val blinkArt = SnakeBlinkArt(resources, paletteId)
    private val tongueArt = SnakeTongueArt(resources, paletteId)
    private val head = requireNotNull(BitmapFactory.decodeResource(resources, art.head))
    private val armor = requireNotNull(BitmapFactory.decodeResource(resources, art.armor))
    private val lighting = if (lightingEnabled) {
        SnakeArmorLightingRenderer(armor, snakeLightingProfiles.getValue(GamePalettes.find(paletteId).id))
    } else null
    private val headDestination = RectF(0f, 0f, head.width.toFloat(), head.height.toFloat())
    private val armorSource = Rect()
    private val armorDestination = RectF(-ARMOR_ANCHOR, -ARMOR_ANCHOR, ARMOR_ANCHOR, ARMOR_ANCHOR)
    private val armorMesh = FloatArray((ARMOR_MESH_ROWS + 1) * ARMOR_MESH_ROW_COORDINATES)
    private val bentArmorTiles = mutableMapOf<Int, Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val gainPaint = Paint(paint)
    private val gainMatrix = ColorMatrix()

    var materialOrder by mutableStateOf(SnakeArmorOrder(0L))

    fun draw(
        canvas: NativeCanvas,
        size: Size,
        state: GameState,
        effect: ImpactArtwork?,
        elapsedMs: Long,
        motion: MovementSlice?,
        lightingPlayedMs: Long = -1L,
    ) {
        if (size.isEmpty()) return
        val cellSize = size.boardCellSize()
        val impact = effect?.pose
        val saved = canvas.save()
        canvas.clipRect(0f, 0f, size.width, size.height)
        val visible = motion?.after ?: state
        val armorPath = if (effect == null) motion?.armorPath() ?: ArmorScalePath(visible.body) else null
        val lastIndex = visible.body.lastIndex
        val batch = lighting?.begin(
            canvas, batchLighting && effect == null, lightingPlayedMs, motion, lastIndex,
        ) == true
        for (index in lastIndex downTo 1) {
            if (effect == null || elapsedMs < SegmentFireworkTiming.start(index, lastIndex)) {
                drawArmor(canvas, visible.body, index, cellSize, impact?.armor(index, elapsedMs),
                    motion, armorPath, batch)
            }
        }
        if (batch) lighting?.drawBatch(canvas)
        if (effect == null || elapsedMs < SegmentFireworkTiming.start(0, lastIndex)) {
            val direction = impact?.heading ?: visible.direction
            val headScale = art.headBounds.scaleFor(cellSize.width, cellSize.height)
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
        path: ArmorScalePath?,
        batch: Boolean,
    ) {
        val cell = body[index]
        val forward = directionFrom(cell, body[index - 1])
        val rear = body.getOrNull(index + 1)?.let { directionFrom(cell, it) }
        val slot = materialOrder.slot(index)
        val sourceLeft = slot * ARMOR_TILE_SIZE
        val sourceTop = armorTileShape(forward, rear, pose != null).row * ARMOR_TILE_SIZE
        armorSource.set(sourceLeft, sourceTop, sourceLeft + ARMOR_TILE_SIZE, sourceTop + ARMOR_TILE_SIZE)
        val station = motion?.armorStation(index) ?: index.toFloat()
        if (path?.fillMesh(station, armorMesh) == true) {
            drawBentArmor(canvas, cellSize, index, slot, batch, station)
            return
        }

        val x = motion?.centerX(index) ?: cell.x + CELL_CENTER
        val y = motion?.centerY(index) ?: cell.y + CELL_CENTER
        val angle = motion?.armorAngle(index, forward) ?: forward.snakeRotation
        if (batch && lighting != null) {
            lighting.prepare(x, y, angle, index, slot, station)
            lighting.appendStraight(armorSource, x, y, angle, cellSize)
            return
        }
        val saved = canvas.save()
        canvas.translate((x + (pose?.offset?.x ?: 0f)) * cellSize.width,
            (y + (pose?.offset?.y ?: 0f)) * cellSize.height)
        // The local tile rotates before the board's potentially unequal axis scales are applied.
        canvas.scale(cellSize.width / ARMOR_CELL_PITCH, cellSize.height / ARMOR_CELL_PITCH)
        canvas.rotate(angle)
        if (lighting != null && path != null) {
            lighting.prepare(x, y, angle, index, slot, station)
            lighting.drawStraight(canvas, armorSource)
        } else {
            canvas.drawBitmap(armor, armorSource, armorDestination, originalArmorPaint(pose))
        }
        canvas.restoreToCount(saved)
    }

    private fun armorTileShape(forward: Direction, rear: Direction?, impact: Boolean): ArmorShape = when {
        rear == null -> ArmorShape.TAIL
        impact -> armorShape(forward, rear)
        else -> ArmorShape.STRAIGHT
    }

    private fun originalArmorPaint(pose: ImpactScalePose?): Paint {
        val gain = pose?.rgbGain ?: 1f
        if (gain == 1f) return paint
        gainMatrix.setScale(gain, gain, gain, 1f)
        gainPaint.colorFilter = ColorMatrixColorFilter(gainMatrix)
        return gainPaint
    }

    private fun drawBentArmor(
        canvas: NativeCanvas, cellSize: Size, index: Int, slot: Int, batch: Boolean, station: Float,
    ) {
        lighting?.prepareBent(armorMesh, index, slot, station)
        if (batch && lighting != null) {
            lighting.appendBent(armorSource, armorMesh, cellSize)
            return
        }
        val saved = canvas.save()
        canvas.scale(cellSize.width, cellSize.height)
        if (lighting == null) drawOriginalBentArmor(canvas)
        else lighting.drawBent(canvas, armorSource, armorMesh)
        canvas.restoreToCount(saved)
    }

    private fun drawOriginalBentArmor(canvas: NativeCanvas) {
        val tileId = armorSource.top * armor.width + armorSource.left
        val tile = bentArmorTiles.getOrPut(tileId) {
            // Only trim transparent sides. The textured width stays inside the bend radius,
            // so the inside edge can turn without mesh triangles folding over one another.
            Bitmap.createBitmap(armor, armorSource.left + ARMOR_MESH_CROP, armorSource.top,
                ARMOR_TILE_SIZE - 2 * ARMOR_MESH_CROP, ARMOR_TILE_SIZE)
        }
        canvas.drawBitmapMesh(tile, ARMOR_MESH_COLUMNS, ARMOR_MESH_ROWS, armorMesh, 0, null, 0, paint)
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
        val faceAngle = motion?.headAngle() ?: direction.snakeRotation
        canvas.rotate(faceAngle)
        canvas.scale(scale * (pose?.acrossScale ?: 1f), scale * (pose?.forwardScale ?: 1f))
        canvas.translate(-art.headBounds.centerX, -art.headBounds.centerY)
        val bite = fruitBite
        val flickFrame = snakeFlickFrame(facePlayedMs)
        if (bite != null || flickFrame >= 0) {
            // Derive cell pitch along the rotating head axes, including non-square cells.
            val radians = Math.toRadians(faceAngle.toDouble())
            val s = kotlin.math.sin(radians)
            val c = kotlin.math.cos(radians)
            val forward = 1.0 / kotlin.math.hypot(s / cellSize.width, c / cellSize.height)
            val cross = 1.0 / kotlin.math.hypot(c / cellSize.width, s / cellSize.height)
            val crossCellLocal = cross.toFloat() / scale
            val forwardCellLocal = forward.toFloat() / scale
            if (bite == null) {
                tongueArt.draw(canvas, paint, flickFrame, crossCellLocal, forwardCellLocal)
            } else {
                val headCenter = Offset((motion?.centerX(0) ?: (cell.x + CELL_CENTER)) * cellSize.width,
                    (motion?.centerY(0) ?: (cell.y + CELL_CENTER)) * cellSize.height)
                val fruitPoint = bite.sprite.bitePoint(bite.cue.food.cell, cellSize)
                val aim = biteAim(fruitPoint, headCenter, faceAngle, scale, art.headBounds)
                tongueArt.drawBite(canvas, paint, aim, bite.cue.progress, crossCellLocal, forwardCellLocal)
            }
        }
        canvas.drawBitmap(head, null, headDestination, paint)
        if (bite == null) blinkArt.draw(canvas, paint, facePlayedMs)
        canvas.restoreToCount(saved)
    }
}

internal class ImpactArtwork(resources: Resources, private val paletteId: String, val pose: CollisionImpactPose) {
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
