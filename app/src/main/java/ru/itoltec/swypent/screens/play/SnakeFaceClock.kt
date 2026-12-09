package ru.itoltec.swypent.screens.play

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import ru.itoltec.swypent.board.FACE_CYCLE_MS
import ru.itoltec.swypent.board.FLICK_DURATION_MS
import ru.itoltec.swypent.board.IDLE_FLICK_START_MS
import ru.itoltec.swypent.session.GameViewModel

private const val SETTINGS_RECHECK_MS = 500L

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
