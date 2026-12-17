package ru.itoltec.swypent.screens.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.board.DigitalScore
import ru.itoltec.swypent.board.SCORE_MAX_SCALE
import ru.itoltec.swypent.board.digitalScoreAspect
import ru.itoltec.swypent.board.displayScore
import ru.itoltec.swypent.board.gameplayScoreMaxHeight
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.gameString

private const val SCORE_PULSE_LEG_MILLIS = 110
private const val SCORE_PULSE_PIVOT_X = .5f


/** Current score scale exposed for testing a single pulse with a controlled Compose clock. */
internal val ScorePulseScale = androidx.compose.ui.semantics.SemanticsPropertyKey<Float>("ScorePulseScale")

/** Draws the digital score in the header above the playfield. */
@Composable
internal fun GameHud(state: GameState, modifier: Modifier = Modifier) {
    val displayed = remember(state.score) { displayScore(state.score) }
    val scoreDescription = gameString(R.string.game_score, displayed)
    val scale = rememberScorePulse(state)
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 20.dp),
        contentAlignment = Alignment.TopCenter) {
        val scoreHeight = minOf(gameplayScoreMaxHeight,
            maxWidth / digitalScoreAspect(displayed.length) / SCORE_MAX_SCALE)
        DigitalScore(displayed, scoreHeight, color = LocalGamePalette.current.text,
            modifier = Modifier.graphicsLayer {
                transformOrigin = TransformOrigin(SCORE_PULSE_PIVOT_X, 0f)
                scaleX = scale.value
                scaleY = scale.value
            }.semantics {
                this[ScorePulseScale] = scale.value
                contentDescription = scoreDescription
            }.testTag("score"))
    }
}

@Composable
private fun rememberScorePulse(state: GameState):
    androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val currentEaten by rememberUpdatedState(state.eaten)
    val nearing by rememberUpdatedState(state.fruitsUntilNextLevel == 1L)
    val scale = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        var pulsing = false
        snapshotFlow { currentEaten }.drop(1).collect {
            if (nearing && !pulsing) {
                pulsing = true
                launch {
                    try {
                        scale.animateTo(SCORE_MAX_SCALE, tween(SCORE_PULSE_LEG_MILLIS))
                        scale.animateTo(1f, tween(SCORE_PULSE_LEG_MILLIS))
                    } finally { pulsing = false }
                }
            }
        }
    }
    return scale
}
