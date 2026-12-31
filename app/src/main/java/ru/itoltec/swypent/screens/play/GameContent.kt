package ru.itoltec.swypent.screens.play

import android.content.res.Resources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.appearance.ThemedFieldBackground
import ru.itoltec.swypent.background.BackgroundImageLayer
import ru.itoltec.swypent.board.BoardFruitArt
import ru.itoltec.swypent.board.BoardFruitSprites
import ru.itoltec.swypent.board.GameGridBackground
import ru.itoltec.swypent.board.SnakeBoard
import ru.itoltec.swypent.board.boardCellSize
import ru.itoltec.swypent.board.gameplayScoreTopPadding
import ru.itoltec.swypent.board.playfieldInsets
import ru.itoltec.swypent.board.playfieldTopPadding
import ru.itoltec.swypent.chatter.ChatterMode
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

@Composable
internal fun GameContent(model: GameViewModel, state: GameState) {
    val palette = LocalGamePalette.current
    val resources = LocalContext.current.resources
    val strings = gameResources()
    val fruitSprites = remember(resources) { BoardFruitSprites.load(resources) }
    val food = state.food
    val fruitSprite = food?.let { fruitSprites[palette.id, it.fruit] }
    val playing = model.screen == GameScreen.PLAYING
    val density = LocalDensity.current
    val impact = model.collisionImpact
    val faceClock = rememberSnakeFaceTime(model, playing && impact == null)
    val visualFrame = rememberMovementFrame(model, playing)
    if (model.autoTick && impact != null) {
        LaunchedEffect(model, impact) {
            while (model.collisionImpact === impact) {
                withFrameNanos { model.simulation.advanceFrame() }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(palette.glass)) {
        if (model.background.enabled) BackgroundImageLayer(model.background.image, model.background.crop)
        else ThemedFieldBackground(palette)
        Box(Modifier.fillMaxSize().windowInsetsPadding(playfieldInsets())) {
            Column(Modifier.fillMaxSize().padding(top = playfieldTopPadding)) {
                if (model.chatter.mode != ChatterMode.OFF) ChatterCaption(model.chatter.line)
                BoxWithConstraints(Modifier.fillMaxSize().testTag("gameArea")
                    .gamePointerInput(model, playing, density.density)
                    .boardSemantics(model, state, playing, strings)) {
                    GameGridBackground()
                    SnakeBoard(state, palette, impact = impact, impactElapsedMs = model.collisionElapsedMs,
                        fruitSprite = fruitSprite,
                        faceTime = { faceClock.value },
                        biteCue = { model.snakeBiteCue },
                        lightingTime = { model.snakeFaceTimeMs ?: -1L },
                        sampleMovement = {
                            // Invalidate only the draw pass. The simulation owns movement.
                            visualFrame.longValue
                            model.sampledMovement
                        }, armorSeed = model.armorTextureSeed)
                    if (food != null && fruitSprite != null) {
                        val cell = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()).boardCellSize()
                        BoardFruitArt(food, fruitSprite, cell)
                    }
                }
            }
            GameHud(state, Modifier.padding(top = gameplayScoreTopPadding))
        }
    }
}

private fun Modifier.boardSemantics(model: GameViewModel, state: GameState, playing: Boolean,
    strings: Resources): Modifier =
    semantics {
        val food = state.food
        val head = state.body.first()
        contentDescription = strings.getString(R.string.game_board, head.x + 1, head.y + 1) +
            if (food == null) "" else " ${strings.getString(food.fruit.title)}: " +
                "${food.cell.x + 1}, ${food.cell.y + 1}."
        if (playing) customActions = listOf(
            CustomAccessibilityAction(strings.getString(R.string.up)) {
                model.input.turn(Direction.UP)
            },
            CustomAccessibilityAction(strings.getString(R.string.down)) {
                model.input.turn(Direction.DOWN)
            },
            CustomAccessibilityAction(strings.getString(R.string.left)) {
                model.input.turn(Direction.LEFT)
            },
            CustomAccessibilityAction(strings.getString(R.string.right)) {
                model.input.turn(Direction.RIGHT)
            },
            CustomAccessibilityAction(strings.getString(R.string.step)) { model.input.tap(); true },
            CustomAccessibilityAction(strings.getString(R.string.pause)) { model.pause(); true }
        )
    }

@Composable
private fun rememberMovementFrame(model: GameViewModel, playing: Boolean): LongState {
    val frame = remember(model) { mutableLongStateOf(0L) }
    if (model.autoTick && playing) {
        val view = LocalView.current
        DisposableEffect(view, model, model.movementGeneration) {
            fun needsFrame() = model.sampledMovement != null || model.snakeFaceTimeMs != null
            // The sampler uses the Android movement clock. Invalidate Canvas on actual display frames.
            val callback = object : Runnable {
                override fun run() {
                    frame.longValue++
                    if (needsFrame()) view.postOnAnimation(this)
                }
            }
            if (needsFrame()) view.postOnAnimation(callback)
            onDispose { view.removeCallbacks(callback) }
        }
    }
    return frame
}

private fun Modifier.gamePointerInput(model: GameViewModel, playing: Boolean, density: Float): Modifier =
    pointerInput(model, playing, density) {
        if (!playing) return@pointerInput
        try {
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false)
                val id = first.id
                model.input.pointerDown(first.position.x / density, first.position.y / density, first.uptimeMillis)
                first.consume()
                var canceled = false
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.isConsumed || (it.id != id && it.pressed) }) {
                        canceled = true
                        model.input.cancelGesture()
                    }
                    val change = event.changes.firstOrNull { it.id == id }
                    if (!canceled && change != null) {
                        if (change.pressed) model.input.pointerMove(change.position.x / density,
                            change.position.y / density, change.uptimeMillis)
                        else model.input.pointerUp(change.position.x / density, change.position.y / density,
                            change.uptimeMillis)
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        } finally {
            model.input.cancelGesture()
        }
    }
