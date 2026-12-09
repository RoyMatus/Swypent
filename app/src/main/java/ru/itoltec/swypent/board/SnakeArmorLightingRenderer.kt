package ru.itoltec.swypent.board

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.atan2

private const val STRAIGHT_COLUMNS = 8
private const val STRAIGHT_ROWS = 10
private const val BENT_COLUMNS = 1
private const val NEUTRAL = 128
private const val CHANNEL_MAX = 255
private const val ENCODED_SPAN = CHANNEL_MAX - NEUTRAL
private const val LIGHT_COLOR_SPAN = 64
private const val ROUND_TO_NEAREST = .5f
private const val BENT_U_EXTENT = (ARMOR_ANCHOR - ARMOR_MESH_CROP) / ARMOR_ANCHOR
private const val TILE_HALF_LENGTH = ARMOR_ANCHOR / ARMOR_CELL_PITCH
private const val SWEEP_KEY_BASE = .09f
private const val SWEEP_KEY_GAIN = 1.35f
private const val SWEEP_FILL_GAIN = .65f
private const val SWEEP_EDGE_FALLOFF = .35f
private const val SWEEP_MIN_WIDTH = .30f
private val neutralLight = Color.rgb(NEUTRAL, NEUTRAL, NEUTRAL)

/** Reuses meshes and encoded tile textures for the active palette. */
internal class SnakeArmorLightingRenderer(private val atlas: Bitmap, profile: SnakeLightingProfile) {
    private val light = SnakeScaleLighting(profile)
    private val sweep = SnakeLightSweep()
    private var sweepOrigin = 0f
    private var sweepStation = 0f
    private val sweepKey = SWEEP_KEY_BASE + profile.key.opacity * SWEEP_KEY_GAIN
    private val sweepFill = profile.fill.opacity * SWEEP_FILL_GAIN
    private val sweepEdgeFalloff = SWEEP_EDGE_FALLOFF / (SWEEP_MIN_WIDTH + profile.key.width)
    private val straight = ScaleLightingMesh(STRAIGHT_COLUMNS, STRAIGHT_ROWS, 1f)
    private val bent = ScaleLightingMesh(BENT_COLUMNS, ARMOR_MESH_ROWS, BENT_U_EXTENT)
    private val straightTiles = mutableMapOf<Int, Bitmap>()
    private val bentTiles = mutableMapOf<Int, Bitmap>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = armorLightingDecodeFilter() }
    private val keyRgb = TintChannels(profile.key.rgb)
    private val fillRgb = TintChannels(profile.fill.rgb)
    private val facetRgb = TintChannels(profile.facet?.rgb ?: 0)

    private val straightVisibleMeshes = arrayOfNulls<ScaleLightingMesh>(atlas.width / ARMOR_TILE_SIZE * 2)
    private val batch by lazy {
        SnakeLightingBatch(atlas, maxOf(straight.colors.size, bent.colors.size),
            maxOf(straight.indices.size, bent.indices.size))
    }

    fun begin(canvas: Canvas, allowBatch: Boolean, playedMs: Long, motion: MovementSlice?, lastIndex: Int): Boolean {
        sweepOrigin = motion?.armorStation(0) ?: 0f
        val tailStation = motion?.armorStation(lastIndex) ?: lastIndex.toFloat()
        sweep.prepare(playedMs, tailStation - sweepOrigin, TILE_HALF_LENGTH)
        return (allowBatch && canvas.isHardwareAccelerated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q).also {
            if (it) batch.clear()
        }
    }

    fun drawBatch(canvas: Canvas) = batch.draw(canvas)

    fun appendStraight(source: Rect, x: Float, y: Float, angle: Float, cell: Size) {
        val row = if (source.top == 0) 0 else atlas.width / ARMOR_TILE_SIZE
        val id = row + source.left / ARMOR_TILE_SIZE
        val visible = straightVisibleMeshes[id] ?: straight.withoutTransparentBorder(atlas, source).also {
            straightVisibleMeshes[id] = it
        }
        shade(visible, false)
        batch.appendStraight(source, visible, x, y, angle, cell)
    }

    fun appendBent(source: Rect, positions: FloatArray, cell: Size) {
        shade(bent, true)
        batch.appendBent(source, bent, positions, cell)
    }

    fun prepare(x: Float, y: Float, angle: Float, index: Int, slot: Int, station: Float) {
        if (sweep.active) sweepStation = station - sweepOrigin
        else light.prepare(x, y, angle, index, slot)
    }

    fun drawStraight(canvas: Canvas, source: Rect) = draw(canvas, source, straight, straightTiles, 0)

    fun prepareBent(rows: FloatArray, index: Int, slot: Int, station: Float) {
        if (sweep.active) {
            sweepStation = station - sweepOrigin
            return
        }
        val center = (ARMOR_MESH_ROWS / 2) * ARMOR_MESH_ROW_COORDINATES
        val x0 = rows[center]
        val y0 = rows[center + 1]
        val x1 = rows[center + 2]
        val y1 = rows[center + 3]
        val angle = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
        prepare((x0 + x1) / 2f, (y0 + y1) / 2f, angle, index, slot, station)
    }

    fun drawBent(canvas: Canvas, source: Rect, rows: FloatArray) {
        // Keep the original diagonals. Extra columns on a non-parallel strip would change the
        // piecewise texture mapping of the corner and move partially transparent edge pixels.
        rows.copyInto(bent.vertices)
        draw(canvas, source, bent, bentTiles, ARMOR_MESH_CROP)
    }

    private fun draw(canvas: Canvas, source: Rect, mesh: ScaleLightingMesh, tiles: MutableMap<Int, Bitmap>, crop: Int) {
        val tileId = source.top * atlas.width + source.left
        val tile = tiles.getOrPut(tileId) { encodeArmorLightingTile(atlas, source, crop) }
        shade(mesh, crop != 0)
        canvas.drawBitmapMesh(tile, mesh.columns, mesh.rows, mesh.vertices, 0, mesh.colors, 0, paint)
    }

    private fun shade(mesh: ScaleLightingMesh, bent: Boolean) {
        val sweeping = sweep.active
        if (sweeping && !sweep.reaches(sweepStation, TILE_HALF_LENGTH)) {
            mesh.colors.fill(neutralLight)
            return
        }
        val across = if (bent) .5f else 1f
        var index = 0
        for (y in mesh.v) {
            val band = if (sweeping) sweep.alphaAt(sweepStation + y * TILE_HALF_LENGTH) else 0f
            for (u in mesh.u) {
                // Bent rows only have two vertices. Sample inside the bevel at each edge.
                val x = u * across
                val key = if (sweeping) band * sweepKey * (1f - abs(x) * sweepEdgeFalloff) else light.key.alpha(x, y)
                val fill = if (sweeping) band * sweepFill else light.fill.alpha(x, y)
                val facet = if (sweeping) 0f else light.facetAlpha(x, y)
                mesh.colors[index++] = Color.rgb(
                    channel(keyRgb.red * key + fillRgb.red * fill + facetRgb.red * facet),
                    channel(keyRgb.green * key + fillRgb.green * fill + facetRgb.green * facet),
                    channel(keyRgb.blue * key + fillRgb.blue * fill + facetRgb.blue * facet),
                )
            }
        }
    }

    private fun channel(light: Float): Int = NEUTRAL + (LIGHT_COLOR_SPAN * light + ROUND_TO_NEAREST).toInt()

    private class TintChannels(rgb: Int) {
        val red = Color.red(rgb) / CHANNEL_MAX.toFloat()
        val green = Color.green(rgb) / CHANNEL_MAX.toFloat()
        val blue = Color.blue(rgb) / CHANNEL_MAX.toFloat()
    }
}

internal class ScaleLightingMesh(
    val u: FloatArray,
    val v: FloatArray,
    val textureU: FloatArray,
    val textureV: FloatArray,
) {
    constructor(columns: Int, rows: Int, uExtent: Float) : this(
        FloatArray(columns + 1) { uExtent * (2f * it / columns - 1f) },
        FloatArray(rows + 1) { 2f * it / rows - 1f },
        FloatArray(columns + 1) { it.toFloat() / columns },
        FloatArray(rows + 1) { it.toFloat() / rows },
    )

    val columns = u.lastIndex
    val rows = v.lastIndex
    val colors = IntArray(u.size * v.size)
    val indices = scaleMeshIndices(columns, rows)
    val vertices = FloatArray(2 * colors.size) { i ->
        val vertex = i / 2
        ARMOR_ANCHOR * (if (i % 2 == 0) u[vertex % u.size] else v[vertex / u.size])
    }

    /** Keep the original triangles, omitting entire transparent rows and columns. */
    fun withoutTransparentBorder(atlas: Bitmap, source: Rect): ScaleLightingMesh {
        val width = source.width()
        val height = source.height()
        val pixels = IntArray(width * height)
        atlas.getPixels(pixels, 0, width, source.left, source.top, width, height)
        var left = width
        var top = height
        var right = 0
        var bottom = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (Color.alpha(pixels[y * width + x]) == 0) continue
                left = minOf(left, x)
                top = minOf(top, y)
                right = maxOf(right, x + 1)
                bottom = maxOf(bottom, y + 1)
            }
        }
        if (right <= left || bottom <= top) return this
        // Bilinear sampling can touch one neighboring texel beyond the nontransparent pixels.
        val firstColumn = ((left - 1).coerceAtLeast(0) * columns) / width
        val lastColumn = ((right + 1) * columns + width - 1).div(width).coerceAtMost(columns)
        val firstRow = ((top - 1).coerceAtLeast(0) * rows) / height
        val lastRow = ((bottom + 1) * rows + height - 1).div(height).coerceAtMost(rows)
        return ScaleLightingMesh(u.copyOfRange(firstColumn, lastColumn + 1), v.copyOfRange(firstRow, lastRow + 1),
            textureU.copyOfRange(firstColumn, lastColumn + 1), textureV.copyOfRange(firstRow, lastRow + 1))
    }
}

/**
 * Reserve modulation headroom in RGB only. A single bitmap mesh multiplies the cached texture
 * by opaque vertex colors, then the paint decodes the product. Alpha remains the filtered atlas
 * alpha, even on a bright edge, because it is neither encoded nor modulated.
 */
internal fun encodeArmorLightingTile(atlas: Bitmap, source: Rect, crop: Int): Bitmap {
    val width = source.width() - 2 * crop
    val height = source.height()
    val pixels = IntArray(width * height)
    atlas.getPixels(pixels, 0, width, source.left + crop, source.top, width, height)
    for (i in pixels.indices) {
        pixels[i] = encodeArmorLightingPixel(pixels[i])
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

internal fun encodeArmorLightingPixel(pixel: Int): Int =
    Color.argb(Color.alpha(pixel), encode(Color.red(pixel)), encode(Color.green(pixel)), encode(Color.blue(pixel)))

private fun encode(channel: Int): Int = NEUTRAL + (channel * ENCODED_SPAN + CHANNEL_MAX / 2) / CHANNEL_MAX

internal fun armorLightingDecodeFilter(): ColorMatrixColorFilter {
    val gain = (CHANNEL_MAX * CHANNEL_MAX).toFloat() / (NEUTRAL * ENCODED_SPAN)
    val offset = -(NEUTRAL * CHANNEL_MAX).toFloat() / ENCODED_SPAN
    return ColorMatrixColorFilter(floatArrayOf(
        gain, 0f, 0f, 0f, offset,
        0f, gain, 0f, 0f, offset,
        0f, 0f, gain, 0f, offset,
        0f, 0f, 0f, 1f, 0f,
    ))
}
