package ru.itoltec.swypent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.board.MotionFrame
import ru.itoltec.swypent.board.MovementSlice
import ru.itoltec.swypent.board.SnakeArmorOrder
import ru.itoltec.swypent.board.SnakeBoardArtwork
import ru.itoltec.swypent.board.TurnBend
import ru.itoltec.swypent.board.armorLightingDecodeFilter
import ru.itoltec.swypent.board.encodeArmorLightingTile
import ru.itoltec.swypent.board.snakeArtworkFor
import ru.itoltec.swypent.board.snakeRotation
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState

class TurningArmorTest {
    @Test fun bendChangesTheOutlineWithoutLosingTheScale() {
        for (incoming in listOf(Direction.LEFT, Direction.RIGHT)) {
            val (from, to) = frames(incoming)
            for (palette in listOf("synthwave_84", "classic")) {
                val resources = ApplicationProvider.getApplicationContext<Context>().resources
                val art = snakeArtworkFor(palette)
                val renderer = SnakeBoardArtwork(resources, art, palette)
                val atlas = BitmapFactory.decodeResource(resources, art.armor)
                for (progress in listOf(.1f, .5f, .9f)) {
                    val motion = MovementSlice(from, to, progress, 0)
                    val actual = bodyBitmap()
                    renderer.draw(Canvas(actual), Size(12f * PITCH, 20f * PITCH), to.state, null, 0, motion)
                    val expected = bodyBitmap()
                    drawReferenceBody(Canvas(expected), atlas, motion)
                    assertBentMask(palette, incoming, progress, actual, expected)
                }
            }
        }
    }

    @Test fun straightBodyStillDrawsTheOriginalAtlasPixels() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val art = snakeArtworkFor("classic")
        val renderer = SnakeBoardArtwork(resources, art, "classic", lightingEnabled = false)
        val atlas = BitmapFactory.decodeResource(resources, art.armor)
        val before = GameState(List(7) { Cell(5, 11 - it) }, direction = Direction.DOWN)
        val after = before.copy(body = listOf(Cell(5, 12)) + before.body.dropLast(1))
        val motion = MovementSlice(MotionFrame(before), MotionFrame(after), .5f, 0)
        val actual = bodyBitmap()
        renderer.draw(Canvas(actual), Size(12f * PITCH, 20f * PITCH), after, null, 0, motion)
        val expected = bodyBitmap()
        drawReferenceBody(Canvas(expected), atlas, motion)
        assertTrue(actual.sameAs(expected))
    }

    @Test fun meshTintBrightensRgbWithoutChangingTransparentOrTranslucentPixelsAlpha() {
        val source = Bitmap.createBitmap(SYNTHETIC_SIDE, SYNTHETIC_SIDE, Bitmap.Config.ARGB_8888)
        val sourcePaint = Paint().apply { color = Color.argb(128, 60, 90, 120) }
        Canvas(source).drawRect(2f, 0f, SYNTHETIC_SIDE.toFloat(), SYNTHETIC_SIDE.toFloat(), sourcePaint)
        val tile = encodeArmorLightingTile(source, Rect(0, 0, SYNTHETIC_SIDE, SYNTHETIC_SIDE), 0)
        val neutral = drawTintedTile(tile, Color.rgb(128, 128, 128))
        val redLit = drawTintedTile(tile, Color.rgb(160, 128, 128))
        val baseline = neutral.getPixel(5, 5)
        val lit = redLit.getPixel(5, 5)
        assertEquals(0, Color.alpha(redLit.getPixel(0, 5)))
        assertEquals(128, Color.alpha(lit))
        assertEquals(Color.alpha(baseline), Color.alpha(lit))
        assertTrue(abs(Color.red(baseline) - 60) <= 4)
        assertTrue(Color.red(lit) > Color.red(baseline) + 35)
        assertEquals(Color.green(baseline), Color.green(lit))
        assertEquals(Color.blue(baseline), Color.blue(lit))
    }

    @Test fun allThemesKeepTheirBodySilhouetteAndChangeRgbWithLighting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (from, to) = frames(Direction.RIGHT)
        val motion = MovementSlice(from, to, .5f, 0L)
        val evidence = File(context.cacheDir, "ticket-42").apply { check(isDirectory || mkdirs()) }
        val original = bodyBitmap()
        val lit = bodyBitmap()
        for (palette in GamePalettes.all) {
            val art = snakeArtworkFor(palette.id)
            val plainRenderer = SnakeBoardArtwork(context.resources, art, palette.id, lightingEnabled = false)
            val litRenderer = SnakeBoardArtwork(context.resources, art, palette.id)
            val size = Size(12f * PITCH, 20f * PITCH)
            original.eraseColor(Color.TRANSPARENT)
            lit.eraseColor(Color.TRANSPARENT)
            plainRenderer.draw(Canvas(original), size, to.state, null, 0L, motion)
            litRenderer.draw(Canvas(lit), size, to.state, null, 0L, motion)
            saveLightingFrame(evidence, palette.id + "-original", original)
            saveLightingFrame(evidence, palette.id + "-lit", lit)
            assertLitBody(palette.id, original, lit)
        }
    }

    @Test fun samePoseKeepsIdenticalHighlightsAcrossDrawTimes() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val renderer = SnakeBoardArtwork(resources, snakeArtworkFor("synthwave_84"), "synthwave_84")
        val (from, to) = frames(Direction.LEFT)
        val motion = MovementSlice(from, to, .67f, 0L)
        val size = Size(12f * PITCH, 20f * PITCH)
        val before = bodyBitmap()
        val after = bodyBitmap()
        renderer.draw(Canvas(before), size, to.state, null, 0L, motion)
        renderer.draw(Canvas(after), size, to.state, null, 60_000L, motion)
        assertTrue(before.sameAs(after))
    }

    private fun drawTintedTile(tile: Bitmap, tint: Int): Bitmap {
        val side = SYNTHETIC_SIDE.toFloat()
        val result = Bitmap.createBitmap(SYNTHETIC_SIDE, SYNTHETIC_SIDE, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = armorLightingDecodeFilter() }
        Canvas(result).drawBitmapMesh(tile, 1, 1, floatArrayOf(0f, 0f, side, 0f, 0f, side, side, side),
            0, IntArray(4) { tint }, 0, paint)
        return result
    }

    private fun assertLitBody(palette: String, original: Bitmap, lit: Bitmap) {
        val originalRow = IntArray(original.width)
        val litRow = IntArray(lit.width)
        var changedOpaquePixels = 0
        var alphaMismatches = 0
        for (y in 7 * PITCH until original.height) {
            original.getPixels(originalRow, 0, original.width, 0, y, original.width, 1)
            lit.getPixels(litRow, 0, lit.width, 0, y, lit.width, 1)
            for (x in litRow.indices) {
                val old = originalRow[x]
                val new = litRow[x]
                if (abs(Color.alpha(old) - Color.alpha(new)) > 2) alphaMismatches++
                if (Color.alpha(old) >= HALF_OPACITY && hasVisibleTint(old, new)) changedOpaquePixels++
            }
        }
        assertEquals("$palette changed atlas alpha", 0, alphaMismatches)
        assertTrue("$palette has no visible light on the body", changedOpaquePixels > PITCH)
    }

    private fun hasVisibleTint(original: Int, lit: Int): Boolean =
        maxOf(Color.red(lit) - Color.red(original), Color.green(lit) - Color.green(original),
            Color.blue(lit) - Color.blue(original)) > 6

    private fun saveLightingFrame(evidence: File, id: String, frame: Bitmap) {
        File(evidence, "$id.png").outputStream().use {
            check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun assertBentMask(
        palette: String,
        incoming: Direction,
        progress: Float,
        actual: Bitmap,
        rigid: Bitmap,
    ) {
        val x0 = 5 * PITCH
        val y0 = 8 * PITCH
        var outlineDifference = 0
        var actualInk = 0
        var rigidInk = 0
        for (y in y0 until y0 + PITCH) {
            for (x in x0 until x0 + PITCH) {
                val bentOpaque = Color.alpha(actual.getPixel(x, y)) >= HALF_OPACITY
                val rigidOpaque = Color.alpha(rigid.getPixel(x, y)) >= HALF_OPACITY
                if (bentOpaque) actualInk++
                if (rigidOpaque) rigidInk++
                if (bentOpaque != rigidOpaque) outlineDifference++
            }
        }
        assertTrue("$palette $incoming at $progress still draws a rigid outline", outlineDifference > PITCH)
        assertTrue("$palette $incoming at $progress loses the scale at the corner",
            actualInk in rigidInk * 3 / 5..rigidInk * 7 / 5)
    }

    @Test fun scaleFollowsTheTangentWithoutTurningEarly() {
        for (incoming in listOf(Direction.LEFT, Direction.RIGHT)) {
            val (from, to) = frames(incoming)
            fun angle(index: Int, progress: Float): Float {
                val forward = if (index <= CORNER) Direction.DOWN else incoming
                return MovementSlice(from, to, progress, 0).armorAngle(index, forward)
            }
            val halfway = (incoming.snakeRotation + Direction.DOWN.snakeRotation) / 2f
            assertEquals(incoming.snakeRotation, angle(CORNER, .74f), .01f)
            assertEquals(halfway, angle(CORNER, 1f), .01f)
            assertEquals(halfway, angle(CORNER - 1, 0f), .01f)
            assertEquals(Direction.DOWN.snakeRotation, angle(CORNER - 1, .26f), .01f)
        }
    }

    private fun frames(incoming: Direction): Pair<MotionFrame, MotionFrame> {
        val corner = Cell(5, 8)
        val rear = List(3) { Cell(corner.x - (it + 1) * incoming.dx, corner.y) }
        val before = GameState(listOf(Cell(5, 11), Cell(5, 10), Cell(5, 9), corner) + rear,
            direction = Direction.DOWN)
        val after = before.copy(body = listOf(Cell(5, 12)) + before.body.dropLast(1))
        val bend = TurnBend(incoming, Direction.DOWN, .25f, 0, 1, 0f)
        return MotionFrame(before, List(CORNER - 1) { null } + bend) to
            MotionFrame(after, List(CORNER) { null } + bend)
    }

    // The bitmap clips out the head, keeping the bend and the tail at native atlas pitch.
    private fun bodyBitmap() = Bitmap.createBitmap(12 * PITCH, 10 * PITCH, Bitmap.Config.ARGB_8888)

    private fun drawReferenceBody(canvas: Canvas, atlas: Bitmap, motion: MovementSlice) {
        val order = SnakeArmorOrder(0L)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val bounds = RectF(-96f, -96f, 96f, 96f)
        for (index in motion.after.body.lastIndex downTo 1) {
            val tail = index == motion.after.body.lastIndex
            val left = order.slot(index) * 192
            val top = if (tail) 576 else 0
            val cell = motion.after.body[index]
            val ahead = motion.after.body[index - 1]
            val forward = Direction.entries.single { cell.move(it) == ahead }
            val save = canvas.save()
            canvas.translate(motion.centerX(index) * PITCH, motion.centerY(index) * PITCH)
            canvas.rotate(motion.armorAngle(index, forward))
            canvas.drawBitmap(atlas, Rect(left, top, left + 192, top + 192), bounds, paint)
            canvas.restoreToCount(save)
        }
    }

    private companion object {
        const val PITCH = 128
        const val CORNER = 4
        const val HALF_OPACITY = 128
        const val SYNTHETIC_SIDE = 8
    }
}
