package ru.itoltec.swypent.board

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import kotlin.math.cos
import kotlin.math.sin
import ru.itoltec.swypent.game.BoardGeometry

private const val TEXTURE_PITCH = ARMOR_TILE_SIZE + 2
private const val TEXTURE_ROWS = 4
private const val TRIANGLE_INDICES_PER_QUAD = 6

/** Draws the same textured triangles as drawBitmapMesh, in tail-to-head order, with a single paint. */
internal class SnakeLightingBatch(atlas: Bitmap, maxVerticesPerScale: Int, maxIndicesPerScale: Int) {
    private val slots = atlas.width / ARMOR_TILE_SIZE
    private val vertices = FloatArray(2 * maxVerticesPerScale * (BoardGeometry.CAPACITY - 1))
    private val coordinates = FloatArray(vertices.size)
    private val colors = IntArray(vertices.size / 2)
    private val indices = ShortArray(maxIndicesPerScale * (BoardGeometry.CAPACITY - 1))
    private var vertexCount = 0
    private var indexCount = 0
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = armorLightingDecodeFilter()
        shader = BitmapShader(packedTexture(atlas), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    fun clear() {
        vertexCount = 0
        indexCount = 0
    }

    fun appendStraight(source: Rect, mesh: ScaleLightingMesh, x: Float, y: Float, angle: Float, cell: Size) {
        val radians = Math.toRadians(angle.toDouble())
        val sine = sin(radians).toFloat() / ARMOR_CELL_PITCH
        val cosine = cos(radians).toFloat() / ARMOR_CELL_PITCH
        for (index in mesh.colors.indices) {
            val u = mesh.vertices[2 * index]
            val v = mesh.vertices[2 * index + 1]
            val insert = 2 * (vertexCount + index)
            vertices[insert] = (x + u * cosine - v * sine) * cell.width
            vertices[insert + 1] = (y + u * sine + v * cosine) * cell.height
        }
        appendAttributes(source, mesh, bent = false)
    }

    fun appendBent(source: Rect, mesh: ScaleLightingMesh, positions: FloatArray, cell: Size) {
        for (index in mesh.colors.indices) {
            val insert = 2 * (vertexCount + index)
            vertices[insert] = positions[2 * index] * cell.width
            vertices[insert + 1] = positions[2 * index + 1] * cell.height
        }
        appendAttributes(source, mesh, bent = true)
    }

    private fun appendAttributes(source: Rect, mesh: ScaleLightingMesh, bent: Boolean) {
        val left = (source.left / ARMOR_TILE_SIZE) * TEXTURE_PITCH + 1
        val top = textureRow(source.top, bent) * TEXTURE_PITCH + 1
        val width = if (bent) ARMOR_TILE_SIZE - 2 * ARMOR_MESH_CROP else ARMOR_TILE_SIZE
        var position = 2 * vertexCount
        for (v in mesh.textureV) {
            val y = top + v * ARMOR_TILE_SIZE
            for (u in mesh.textureU) {
                coordinates[position++] = left + u * width
                coordinates[position++] = y
            }
        }
        mesh.colors.copyInto(colors, vertexCount)
        for (index in mesh.indices) indices[indexCount++] = (vertexCount + index).toShort()
        vertexCount += mesh.colors.size
    }

    fun draw(canvas: Canvas) {
        if (vertexCount == 0) return
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, 2 * vertexCount, vertices, 0,
            coordinates, 0, colors, 0, indices, 0, indexCount, paint)
    }

    private fun packedTexture(atlas: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(slots * TEXTURE_PITCH, TEXTURE_ROWS * TEXTURE_PITCH, Bitmap.Config.ARGB_8888)
        val sourceRows = intArrayOf(ArmorShape.STRAIGHT.row, ArmorShape.TAIL.row)
        for (bent in listOf(false, true)) {
            val crop = if (bent) ARMOR_MESH_CROP else 0
            for (shapeRow in sourceRows) {
                for (slot in 0 until slots) {
                    val left = slot * ARMOR_TILE_SIZE
                    val top = shapeRow * ARMOR_TILE_SIZE
                    val source = Rect(left + crop, top, left + ARMOR_TILE_SIZE - crop, top + ARMOR_TILE_SIZE)
                    packTile(atlas, source, result, slot * TEXTURE_PITCH, textureRow(top, bent) * TEXTURE_PITCH)
                }
            }
        }
        return result
    }

    private fun textureRow(sourceTop: Int, bent: Boolean): Int =
        (if (sourceTop == ArmorShape.STRAIGHT.row * ARMOR_TILE_SIZE) 0 else 1) + (if (bent) 2 else 0)

    /** One duplicated texel on all sides makes atlas filtering match the original tile clamp. */
    private fun packTile(atlas: Bitmap, source: Rect, result: Bitmap, left: Int, top: Int) {
        val width = source.width()
        val row = IntArray(width + 2)
        for (y in -1..source.height()) {
            val sourceY = source.top + y.coerceIn(0, source.height() - 1)
            atlas.getPixels(row, 1, row.size, source.left, sourceY, width, 1)
            for (x in 1..width) row[x] = encodeArmorLightingPixel(row[x])
            row[0] = row[1]
            row[row.lastIndex] = row[row.lastIndex - 1]
            result.setPixels(row, 0, row.size, left, top + y + 1, row.size, 1)
        }
    }
}

internal fun scaleMeshIndices(columns: Int, rows: Int): IntArray {
    val stride = columns + 1
    val indices = IntArray(columns * rows * TRIANGLE_INDICES_PER_QUAD)
    var destination = 0
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val top = row * stride + column
            val bottom = top + stride
            indices[destination++] = top
            indices[destination++] = bottom
            indices[destination++] = bottom + 1
            indices[destination++] = top
            indices[destination++] = bottom + 1
            indices[destination++] = top + 1
        }
    }
    return indices
}
