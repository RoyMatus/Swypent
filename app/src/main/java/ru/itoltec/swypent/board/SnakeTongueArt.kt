package ru.itoltec.swypent.board

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.Food

private const val FLICK_FRAME_MS = 36L
private const val FLICK_FRAME_COUNT = 11
internal const val FLICK_DURATION_MS = FLICK_FRAME_MS * FLICK_FRAME_COUNT
private const val FLICK_NATIVE_PITCH = 192f
private const val FLICK_TILE_WIDTH = 64
private const val FLICK_TILE_HEIGHT = 104
private const val HEAD_NATIVE_CENTER_X = 128f
private const val FLICK_PIVOT_X = 32f
private const val FLICK_PIVOT_Y = 96f
private const val FLICK_BELOW_PIVOT = 8f
private const val BITE_PEAK = .78f
private const val VISIBLE_TIP_ALPHA = 128

internal data class SnakeBiteCue(val food: Food, val progress: Float)

/** Limit extension to the authored fork length even when the target is farther away. */
internal fun approachTongueScale(distance: Float, tipDepth: Float, forwardCellLocal: Float, progress: Float): Float =
    minOf(distance / tipDepth, forwardCellLocal / FLICK_NATIVE_PITCH) * (progress / BITE_PEAK).coerceIn(0f, 1f)

/** Map the fruit target back through the same transform as the head bitmap. */
internal fun biteAim(
    fruit: Offset,
    headCenter: Offset,
    angle: Float,
    headScale: Float,
    headBounds: HeadInkBounds,
): Offset {
    val x = fruit.x - headCenter.x
    val y = fruit.y - headCenter.y
    val radians = Math.toRadians(angle.toDouble())
    val s = sin(radians).toFloat()
    val c = cos(radians).toFloat()
    return Offset(headBounds.centerX + (x * c + y * s) / headScale,
        headBounds.centerY + (y * c - x * s) / headScale)
}

internal fun snakeFlickFrame(playedMs: Long): Int {
    if (playedMs < FACE_CYCLE_MS) return -1
    val age = playedMs % FACE_CYCLE_MS - IDLE_FLICK_START_MS
    return if (age in 0 until FLICK_DURATION_MS) (age / FLICK_FRAME_MS).toInt() else -1
}

private fun flickArt(palette: String): Pair<Int, Int> = when (palette) {
    "classic" -> R.drawable.snake_flick_classic to 0
    "monokai" -> R.drawable.snake_flick_monokai to 1
    "gruvbox" -> R.drawable.snake_flick_gruvbox to 1
    "vscode" -> R.drawable.snake_flick_vscode to 2
    "dracula" -> R.drawable.snake_flick_dracula to 1
    "nord" -> R.drawable.snake_flick_nord to 1
    "solarized_light" -> R.drawable.snake_flick_solarized_light to 1
    "solarized_dark" -> R.drawable.snake_flick_solarized_dark to 1
    "github_light" -> R.drawable.snake_flick_github_light to 1
    "tokyo_night" -> R.drawable.snake_flick_tokyo_night to 1
    "catppuccin" -> R.drawable.snake_flick_catppuccin to 1
    "synthwave_84" -> R.drawable.snake_flick_synthwave_84 to 1
    else -> R.drawable.snake_flick_classic to 0
}

internal class SnakeTongueArt(resources: Resources, paletteId: String) {
    private val descriptor = flickArt(paletteId)
    private val sheet = requireNotNull(BitmapFactory.decodeResource(resources, descriptor.first))
    private val source = Rect()
    private val destination = RectF()
    private val contact by lazy(LazyThreadSafetyMode.NONE) { findContactFrame() }
    /** Canvas is at the head's native 256 px transform, BEFORE its bitmap is drawn. */
    fun draw(canvas: Canvas, paint: Paint, frame: Int, crossCellLocal: Float, forwardCellLocal: Float) {
        val widthScale = crossCellLocal / FLICK_NATIVE_PITCH
        val heightScale = forwardCellLocal / FLICK_NATIVE_PITCH
        val noseY = descriptor.second.toFloat()
        source.set(FLICK_TILE_WIDTH * frame, 0, FLICK_TILE_WIDTH * (frame + 1), FLICK_TILE_HEIGHT)
        destination.set(
            HEAD_NATIVE_CENTER_X - FLICK_PIVOT_X * widthScale,
            noseY - FLICK_PIVOT_Y * heightScale,
            HEAD_NATIVE_CENTER_X + FLICK_PIVOT_X * widthScale,
            noseY + FLICK_BELOW_PIVOT * heightScale,
        )
        canvas.drawBitmap(sheet, source, destination, paint)
    }

    /** Aim the short fork toward the fruit using the rendered head pose. */
    fun drawBite(
        canvas: Canvas, paint: Paint, aim: Offset, progress: Float, crossCellLocal: Float, forwardCellLocal: Float,
    ) {
        val noseY = descriptor.second.toFloat()
        val dx = aim.x - HEAD_NATIVE_CENTER_X
        val dy = aim.y - noseY
        if (dy >= 0f || progress <= 0f) return

        val (frame, tipDepth) = contact
        val lengthScale = approachTongueScale(hypot(dx, dy), tipDepth, forwardCellLocal, progress)
        val widthScale = minOf(crossCellLocal / FLICK_NATIVE_PITCH, lengthScale)
        val angle = Math.toDegrees(atan2(dx, -dy).toDouble()).toFloat()
        val saved = canvas.save()
        canvas.rotate(angle, HEAD_NATIVE_CENTER_X, noseY)
        source.set(FLICK_TILE_WIDTH * frame, 0, FLICK_TILE_WIDTH * (frame + 1), FLICK_TILE_HEIGHT)
        destination.set(HEAD_NATIVE_CENTER_X - FLICK_PIVOT_X * widthScale, noseY - FLICK_PIVOT_Y * lengthScale,
            HEAD_NATIVE_CENTER_X + FLICK_PIVOT_X * widthScale, noseY + FLICK_BELOW_PIVOT * lengthScale)
        canvas.drawBitmap(sheet, source, destination, paint)
        canvas.restoreToCount(saved)
    }

    private fun findContactFrame(): Pair<Int, Float> {
        val row = IntArray(sheet.width)
        for (y in 0 until FLICK_PIVOT_Y.toInt()) {
            sheet.getPixels(row, 0, row.size, 0, y, row.size, 1)
            val tip = row.indexOfFirst { (it ushr 24) >= VISIBLE_TIP_ALPHA }
            if (tip >= 0) return tip / FLICK_TILE_WIDTH to FLICK_PIVOT_Y - y
        }
        error("Tongue atlas has no visible fork")
    }
}
