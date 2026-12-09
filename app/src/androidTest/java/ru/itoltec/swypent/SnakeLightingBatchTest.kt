package ru.itoltec.swypent

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.filters.SdkSuppress
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.board.MotionFrame
import ru.itoltec.swypent.board.MovementSlice
import ru.itoltec.swypent.board.SnakeBoardArtwork
import ru.itoltec.swypent.board.TurnBend
import ru.itoltec.swypent.board.snakeArtworkFor
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState

/** The independent per-tile path is the reference for texture filtering, tint and draw order. */
@SdkSuppress(minSdkVersion = 29)
class SnakeLightingBatchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var batch by mutableStateOf(false)
    private var palette by mutableStateOf("dracula")
    private var playedMs by mutableLongStateOf(-1L)

    @Test fun straightBentAndTailLightingMatchThePerTileHardwareRenderer() {
        val before = GameState(
            listOf(Cell(5, 11), Cell(5, 10), Cell(5, 9), Cell(5, 8), Cell(4, 8), Cell(3, 8), Cell(2, 8)),
            direction = Direction.DOWN,
        )
        val after = before.copy(body = listOf(Cell(5, 12)) + before.body.dropLast(1))
        val turn = TurnBend(Direction.RIGHT, Direction.DOWN, .25f, 0, 1, 0f)
        val motion = MovementSlice(MotionFrame(before, List(3) { null } + turn),
            MotionFrame(after, List(4) { null } + turn), .57f, 0)
        compose.setContent {
            val resources = LocalContext.current.resources
            val art = remember(palette, batch) {
                SnakeBoardArtwork(resources, snakeArtworkFor(palette), palette, batchLighting = batch)
            }
            Canvas(Modifier.fillMaxSize().testTag("lightingComparison")) {
                drawIntoCanvas {
                    check(it.nativeCanvas.isHardwareAccelerated)
                    it.nativeCanvas.drawColor(Color.BLACK)
                    art.draw(it.nativeCanvas, size, after, null, 0, motion, playedMs)
                }
            }
        }
        val waveTimes = mapOf("dracula" to 850L, "classic" to 1600L, "synthwave_84" to 2400L, "github_light" to 1600L)
        for ((theme, waveTime) in waveTimes) {
            for (time in listOf(-1L, waveTime)) {
                compose.runOnIdle {
                    batch = false
                    palette = theme
                    playedMs = time
                }
                val reference = capture()
                compose.runOnIdle { batch = true }
                val actual = capture()
                assertEquals("$theme at ${time}ms differs by more than 3 RGB levels", 0,
                    countMismatches(reference, actual))
            }
        }
    }

    private fun capture(): Bitmap = compose.onNodeWithTag("lightingComparison").captureToImage().asAndroidBitmap()

    private fun countMismatches(expected: Bitmap, actual: Bitmap): Int {
        val baseline = IntArray(expected.width)
        val comparison = IntArray(expected.width)
        var mismatches = 0
        for (y in 0 until expected.height) {
            expected.getPixels(baseline, 0, baseline.size, 0, y, baseline.size, 1)
            actual.getPixels(comparison, 0, comparison.size, 0, y, comparison.size, 1)
            for (x in baseline.indices) {
                val a = baseline[x]
                val b = comparison[x]
                if (maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)),
                        abs(Color.blue(a) - Color.blue(b))) > 3) mismatches++
            }
        }
        return mismatches
    }
}
