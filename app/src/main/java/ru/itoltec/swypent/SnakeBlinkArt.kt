package ru.itoltec.swypent

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

internal const val FACE_CYCLE_MS = 5_000L
private const val BLINK_DURATION_MS = 226L
private const val OPEN_EYES_GAP_MS = 60L
internal const val IDLE_FLICK_START_MS = BLINK_DURATION_MS + OPEN_EYES_GAP_MS
private const val SETTINGS_RECHECK_MS = 500L
private const val EYE_TILE_WIDTH = 204
private const val EYE_TILE_HEIGHT = 80

private val blinkStages = listOf(
    32L to 0, 60L to 1, 90L to 2, 136L to 3, 166L to 2, 194L to 1, BLINK_DURATION_MS to 0,
)

/** Samples active play on the platform frame clock. The simulation owns movement and saved time. */
@Composable
internal fun rememberSnakeFaceTime(model: GameViewModel, active: Boolean): State<Long> {
    val result = remember(model, active) { mutableLongStateOf(-1L) }
    if (active && model.autoTick) {
        val view = LocalView.current
        // Wake the same face clock for fruit approaches, even between idle cues.
        val approachingFood = model.approachingFood != null
        DisposableEffect(view, model, approachingFood) {
            val callback = object : Runnable {
                override fun run() {
                    val time = model.snakeFaceTimeMs
                    if (time == null) {
                        result.longValue = -1L
                        view.postDelayed(this, SETTINGS_RECHECK_MS)
                    } else {
                        val wait = if (approachingFood) 0L else delayUntilFaceCue(time)
                        if (wait > 0) {
                            result.longValue = -1L
                            view.postDelayed(this, wait)
                        } else {
                            result.longValue = time
                            view.postOnAnimation(this)
                        }
                    }
                }
            }
            callback.run()
            onDispose {
                view.removeCallbacks(callback)
                result.longValue = -1L
            }
        }
    }
    return result
}

private fun delayUntilFaceCue(time: Long): Long {
    val cycle = time % FACE_CYCLE_MS
    return when {
        time < FACE_CYCLE_MS -> FACE_CYCLE_MS - time
        cycle >= IDLE_FLICK_START_MS + FLICK_DURATION_MS -> FACE_CYCLE_MS - cycle
        else -> 0L
    }
}

internal fun snakeBlinkFrame(playedMs: Long): Int {
    if (playedMs < FACE_CYCLE_MS) return -1
    val phase = playedMs % FACE_CYCLE_MS
    return blinkStages.firstOrNull { (end, _) -> phase < end }?.second ?: -1
}

private fun blinkArt(palette: String): Int = when (palette) {
    "classic" -> R.drawable.snake_lids_classic
    "monokai" -> R.drawable.snake_lids_monokai
    "gruvbox" -> R.drawable.snake_lids_gruvbox
    "vscode" -> R.drawable.snake_lids_vscode
    "dracula" -> R.drawable.snake_lids_dracula
    "nord" -> R.drawable.snake_lids_nord
    "solarized_light" -> R.drawable.snake_lids_solarized_light
    "solarized_dark" -> R.drawable.snake_lids_solarized_dark
    "github_light" -> R.drawable.snake_lids_github_light
    "tokyo_night" -> R.drawable.snake_lids_tokyo_night
    "catppuccin" -> R.drawable.snake_lids_catppuccin
    "synthwave_84" -> R.drawable.snake_lids_synthwave_84
    else -> R.drawable.snake_lids_classic
}

internal class SnakeBlinkArt(resources: Resources, paletteId: String) {
    private val sheet = requireNotNull(BitmapFactory.decodeResource(resources, blinkArt(paletteId)))
    private val source = Rect()
    private val dst = RectF(26f, 72f, 230f, 152f)
    fun draw(canvas: Canvas, paint: Paint, playedMs: Long) {
        val frame = snakeBlinkFrame(playedMs)
        if (frame < 0) return
        source.set(EYE_TILE_WIDTH * frame, 0, EYE_TILE_WIDTH * (frame + 1), EYE_TILE_HEIGHT)
        canvas.drawBitmap(sheet, source, dst, paint)
    }
}
