package ru.itoltec.swypent

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.ui.geometry.Size
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurningArmorTest {
    @Test fun bendKeepsTheSameSolidScaleAsTheStraightBody() {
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
                    assertTrue("$palette $incoming at $progress changed the scale silhouette or texture",
                        actual.sameAs(expected))
                }
            }
        }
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
    }
}
