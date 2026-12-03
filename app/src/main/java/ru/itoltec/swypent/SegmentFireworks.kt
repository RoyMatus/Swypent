package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF

/** Times share #6's collision clock. Every committed segment has one non-looping burst. */
internal object SegmentFireworkTiming {
    private const val FIRST_MS = 240L
    private const val SPREAD_MS = 120L
    private const val STEP_MS = 30L
    const val FRAMES = 16
    fun start(index: Int, lastIndex: Int): Long =
        FIRST_MS + if (lastIndex <= 0) 0L else SPREAD_MS * index / lastIndex
    fun frame(elapsedMs: Long, startMs: Long): Int {
        val age = elapsedMs - startMs
        return if (age in 0 until STEP_MS * FRAMES) (age / STEP_MS).toInt() else -1
    }
}

/** Per-pose sprite origins come from the exact visible #6 head/body pose at ignition, not the failed step. */
internal class SegmentFireworks(
    resources: Resources,
    private val themeId: String,
    private val pose: CollisionImpactPose,
) {
    private val sheet = requireNotNull(BitmapFactory.decodeResource(resources, R.drawable.segment_firework_v1))
    private val paint = Paint().apply {
        isFilterBitmap = false
        isDither = false
    }
    private val src = Rect()
    private val dst = RectF()
    private var cachedBody: List<Cell>? = null
    private var cachedW = -1f
    private var cachedH = -1f
    private var centers = FloatArray(0)
    private var rows = IntArray(0)

    fun draw(canvas: Canvas, body: List<Cell>, cw: Float, ch: Float, elapsedMs: Long) {
        if (body.isEmpty() || elapsedMs < SegmentFireworkTiming.start(0, body.lastIndex)) return
        if (cachedBody !== body || cachedW != cw || cachedH != ch) {
            cachedBody = body
            cachedW = cw
            cachedH = ch
            centers = FloatArray(body.size * 2)
            rows = IntArray(body.size)
            val nose = pose.noseReach(themeId, cw, ch)
            body.forEachIndexed { index, cell ->
                val t = SegmentFireworkTiming.start(index, body.lastIndex)
                val p = if (index == 0) pose.head(t, nose).offset else pose.armor(index, t).offset
                centers[index * 2] = (cell.x + CELL_CENTER + p.x) * cw
                centers[index * 2 + 1] = (cell.y + CELL_CENTER + p.y) * ch
                rows[index] = (index + ROW_X_WEIGHT * cell.x + ROW_Y_WEIGHT * cell.y) % ROW_COUNT
            }
        }
        for (i in body.lastIndex downTo 0) {
            val f = SegmentFireworkTiming.frame(elapsedMs, SegmentFireworkTiming.start(i, body.lastIndex))
            if (f < 0) continue
            val row = rows[i]
            val x = centers[2 * i]
            val y = centers[2 * i + 1]
            src.set(f * TILE, row * TILE, (f + 1) * TILE, (row + 1) * TILE)
            dst.set(x - HALF_SPAN * cw, y - HALF_SPAN * ch, x + HALF_SPAN * cw, y + HALF_SPAN * ch)
            canvas.drawBitmap(sheet, src, dst, paint)
        }
    }

    private companion object {
        const val TILE = 96
        const val HALF_SPAN = 1.2f
        const val CELL_CENTER = .5f
        const val ROW_X_WEIGHT = 3
        const val ROW_Y_WEIGHT = 5
        const val ROW_COUNT = 4
    }
}
