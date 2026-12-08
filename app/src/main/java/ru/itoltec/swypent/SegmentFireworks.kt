package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb

/** One collision-relative onset per segment, shared by rendering and audio. */
internal object SegmentFireworkTiming {
    private const val FIRST_MS = 240L
    private const val SHORT_SPACING_MS = 72L
    const val DURATION_MS = 120L
    private const val MAX_SPREAD_MS = COLLISION_DURATION_MS - FIRST_MS - DURATION_MS
    private const val FRAMES = 16

    fun start(index: Int, lastIndex: Int): Long {
        val spread = minOf(SHORT_SPACING_MS * lastIndex, MAX_SPREAD_MS)
        return FIRST_MS + spread * index / maxOf(1, lastIndex)
    }

    fun frame(elapsedMs: Long, startMs: Long): Int {
        val age = elapsedMs - startMs
        return if (age in 0 until DURATION_MS) (age * FRAMES / DURATION_MS).toInt() else -1
    }
}

/** Draws each themed burst at the segment's committed contact pose when it ignites. */
internal class SegmentFireworks(
    resources: Resources,
    private val themeId: String,
    private val pose: CollisionImpactPose,
) {
    private val palette = GamePalettes.find(themeId)
    private val sheet = requireNotNull(BitmapFactory.decodeResource(resources, R.drawable.segment_firework_v1))
    private val fragmentPaint = Paint().apply {
        isFilterBitmap = false
        colorFilter = PorterDuffColorFilter(palette.accent.copy(alpha = TINT_ALPHA).toArgb(),
            PorterDuff.Mode.SRC_ATOP)
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.secondary.toArgb()
        style = Paint.Style.STROKE
        strokeWidth = RING_WIDTH
    }
    private val flash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text.toArgb() }
    private val flashPath = Path()
    private val src = Rect()
    private val dst = RectF()
    private var cachedBody: List<Cell>? = null
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var bursts = emptyList<Burst>()

    fun draw(canvas: Canvas, body: List<Cell>, cw: Float, ch: Float, elapsedMs: Long) {
        if (body.isEmpty() || elapsedMs < SegmentFireworkTiming.start(0, body.lastIndex)) return
        if (cachedBody !== body || cachedWidth != cw || cachedHeight != ch) {
            prepareBursts(body, cw, ch)
        }
        for (burst in bursts) {
            val frame = SegmentFireworkTiming.frame(elapsedMs, burst.startMs)
            if (frame == -1) continue
            val progress = (elapsedMs - burst.startMs).toFloat() / SegmentFireworkTiming.DURATION_MS
            val saved = canvas.save()
            canvas.translate(burst.x * cw, burst.y * ch)
            canvas.scale(cw, ch)
            drawBurst(canvas, burst.row, frame, progress)
            canvas.restoreToCount(saved)
        }
    }

    private fun prepareBursts(body: List<Cell>, width: Float, height: Float) {
        cachedBody = body
        cachedWidth = width
        cachedHeight = height
        val nose = pose.noseReach(themeId, width, height)
        bursts = body.mapIndexed { index, cell ->
            val start = SegmentFireworkTiming.start(index, body.lastIndex)
            val offset = if (index == 0) pose.head(start, nose).offset else pose.armor(index, start).offset
            val row = (index + ROW_X_WEIGHT * cell.x + ROW_Y_WEIGHT * cell.y) % ROW_COUNT
            Burst(start, cell.x + CELL_CENTER + offset.x, cell.y + CELL_CENTER + offset.y, row)
        }
    }

    private fun drawBurst(canvas: Canvas, row: Int, frame: Int, progress: Float) {
        val fade = 1f - progress
        val radius = RING_INNER_RADIUS + RING_TRAVEL * progress
        dst.set(-radius, -radius, radius, radius)
        ring.alpha = (RING_OPACITY * fade * fade).toInt()
        canvas.drawOval(dst, ring)

        src.set(frame * TILE, row * TILE, (frame + 1) * TILE, (row + 1) * TILE)
        dst.set(-HALF_SPAN, -HALF_SPAN, HALF_SPAN, HALF_SPAN)
        canvas.drawBitmap(sheet, src, dst, fragmentPaint)

        if (progress < FLASH_PHASE) {
            val strength = 1f - progress / FLASH_PHASE
            val reach = FLASH_RADIUS * strength
            flashPath.reset()
            flashPath.moveTo(0f, -reach)
            flashPath.lineTo(reach, 0f)
            flashPath.lineTo(0f, reach)
            flashPath.lineTo(-reach, 0f)
            flashPath.close()
            flash.alpha = (OPAQUE * strength).toInt()
            canvas.drawPath(flashPath, flash)
        }
    }

    private data class Burst(val startMs: Long, val x: Float, val y: Float, val row: Int)

    private companion object {
        const val TILE = 96
        const val HALF_SPAN = 1.5f
        const val CELL_CENTER = .5f
        const val ROW_X_WEIGHT = 3
        const val ROW_Y_WEIGHT = 5
        const val ROW_COUNT = 4
        const val TINT_ALPHA = .68f
        const val RING_WIDTH = .055f
        const val RING_INNER_RADIUS = .3f
        const val RING_TRAVEL = .8f
        const val RING_OPACITY = 192
        const val FLASH_PHASE = .38f
        const val FLASH_RADIUS = .32f
        const val OPAQUE = 255
    }
}
