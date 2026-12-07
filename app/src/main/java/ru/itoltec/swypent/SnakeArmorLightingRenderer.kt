package ru.itoltec.swypent

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.atan2
import kotlin.math.roundToInt

private const val STRAIGHT_COLUMNS = 8
private const val STRAIGHT_ROWS = 10
private const val BENT_COLUMNS = 8
private const val NEUTRAL = 128
private const val CHANNEL_MAX = 255
private const val ENCODED_SPAN = CHANNEL_MAX - NEUTRAL
private const val LIGHT_COLOR_SPAN = 64
private const val BENT_U_EXTENT = (ARMOR_ANCHOR - ARMOR_MESH_CROP) / ARMOR_ANCHOR

/** Reuses meshes and encoded tile textures for the active palette. */
internal class SnakeArmorLightingRenderer(private val atlas: Bitmap, profile: SnakeLightingProfile) {
    private val light = SnakeScaleLighting(profile)
    private val straight = LightingMesh(STRAIGHT_COLUMNS, STRAIGHT_ROWS, 1f)
    private val bent = LightingMesh(BENT_COLUMNS, ARMOR_MESH_ROWS, BENT_U_EXTENT)
    private val straightTiles = mutableMapOf<Int, Bitmap>()
    private val bentTiles = mutableMapOf<Int, Bitmap>()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = armorLightingDecodeFilter() }
    private val keyRgb = TintChannels(profile.key.rgb)
    private val fillRgb = TintChannels(profile.fill.rgb)
    private val facetRgb = TintChannels(profile.facet?.rgb ?: 0)

    fun prepare(x: Float, y: Float, angle: Float, index: Int, slot: Int) =
        light.prepare(x, y, angle, index, slot)

    fun drawStraight(canvas: Canvas, source: Rect) = draw(canvas, source, straight, straightTiles, 0)

    fun prepareBent(rows: FloatArray, index: Int, slot: Int) {
        val center = (ARMOR_MESH_ROWS / 2) * ARMOR_MESH_ROW_COORDINATES
        val x0 = rows[center]
        val y0 = rows[center + 1]
        val x1 = rows[center + 2]
        val y1 = rows[center + 3]
        val angle = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
        prepare((x0 + x1) / 2f, (y0 + y1) / 2f, angle, index, slot)
    }

    fun drawBent(canvas: Canvas, source: Rect, rows: FloatArray) {
        bent.interpolateRows(rows)
        draw(canvas, source, bent, bentTiles, ARMOR_MESH_CROP)
    }

    private fun draw(canvas: Canvas, source: Rect, mesh: LightingMesh, tiles: MutableMap<Int, Bitmap>, crop: Int) {
        val tileId = source.top * atlas.width + source.left
        val tile = tiles.getOrPut(tileId) { encodeArmorLightingTile(atlas, source, crop) }
        for (i in mesh.colors.indices) {
            val x = mesh.u[i % (mesh.columns + 1)]
            val y = mesh.v[i / (mesh.columns + 1)]
            val key = light.key.alpha(x, y)
            val fill = light.fill.alpha(x, y)
            val facet = light.facetAlpha(x, y)
            mesh.colors[i] = Color.rgb(
                channel(keyRgb.red * key + fillRgb.red * fill + facetRgb.red * facet),
                channel(keyRgb.green * key + fillRgb.green * fill + facetRgb.green * facet),
                channel(keyRgb.blue * key + fillRgb.blue * fill + facetRgb.blue * facet),
            )
        }
        canvas.drawBitmapMesh(tile, mesh.columns, mesh.rows, mesh.vertices, 0, mesh.colors, 0, paint)
    }

    private fun channel(light: Float): Int = NEUTRAL + (LIGHT_COLOR_SPAN * light).roundToInt()

    private class TintChannels(rgb: Int) {
        val red = Color.red(rgb) / CHANNEL_MAX.toFloat()
        val green = Color.green(rgb) / CHANNEL_MAX.toFloat()
        val blue = Color.blue(rgb) / CHANNEL_MAX.toFloat()
    }

    private class LightingMesh(val columns: Int, val rows: Int, uExtent: Float) {
        val u = FloatArray(columns + 1) { uExtent * (2f * it / columns - 1f) }
        val v = FloatArray(rows + 1) { 2f * it / rows - 1f }
        val colors = IntArray(u.size * v.size)
        val vertices = FloatArray(2 * colors.size) { i ->
            val vertex = i / 2
            ARMOR_ANCHOR * (if (i % 2 == 0) u[vertex % u.size] else v[vertex / u.size])
        }

        fun interpolateRows(edges: FloatArray) {
            var vertex = 0
            for (row in v.indices) {
                val edge = row * ARMOR_MESH_ROW_COORDINATES
                val x0 = edges[edge]
                val y0 = edges[edge + 1]
                val dx = edges[edge + 2] - x0
                val dy = edges[edge + 3] - y0
                for (column in u.indices) {
                    val t = column.toFloat() / columns
                    vertices[vertex++] = x0 + t * dx
                    vertices[vertex++] = y0 + t * dy
                }
            }
        }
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
        val pixel = pixels[i]
        pixels[i] = Color.argb(Color.alpha(pixel), encode(Color.red(pixel)),
            encode(Color.green(pixel)), encode(Color.blue(pixel)))
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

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
