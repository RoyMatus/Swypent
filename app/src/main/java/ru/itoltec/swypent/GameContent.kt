package ru.itoltec.swypent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.dp

@Composable
internal fun playfieldInsets(): WindowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

private val gameplayScoreTopPadding = 5.dp
internal val gameplayScoreMaxHeight = 27.dp
// Reserve the tallest score pulse for every score width so the board stays fixed.
internal val playfieldTopPadding = gameplayScoreTopPadding + gameplayScoreMaxHeight * SCORE_MAX_SCALE + 4.dp

internal fun Size.boardCellSize(): Size = Size(width / BoardGeometry.WIDTH, height / BoardGeometry.HEIGHT)

@Composable
internal fun GameGridBackground(modifier: Modifier = Modifier) {
    val palette = LocalGamePalette.current
    Canvas(modifier.fillMaxSize().testTag("gridBackground")) {
        val cell = size.boardCellSize()
        for (column in 0..BoardGeometry.WIDTH) {
            val x = column * cell.width
            drawLine(palette.grid, Offset(x, 0f), Offset(x, size.height))
        }
        for (row in 0..BoardGeometry.HEIGHT) {
            val y = row * cell.height
            drawLine(palette.grid, Offset(0f, y), Offset(size.width, y))
        }
    }
}

@Composable
internal fun GameContent(model: GameViewModel, state: GameState) {
    val palette = LocalGamePalette.current
    val resources = LocalContext.current.resources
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
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = playfieldTopPadding).testTag("gameArea")
                .gamePointerInput(model, playing, density.density)
                .semantics {
                    val head = state.body.first()
                    contentDescription = "Игровое поле. Голова: ${head.x + 1}, ${head.y + 1}." +
                        if (food == null) "" else " ${food.fruit.title}: ${food.cell.x + 1}, ${food.cell.y + 1}."
                    if (playing) customActions = listOf(
                        CustomAccessibilityAction("Вверх") { model.input.turn(Direction.UP) },
                        CustomAccessibilityAction("Вниз") { model.input.turn(Direction.DOWN) },
                        CustomAccessibilityAction("Влево") { model.input.turn(Direction.LEFT) },
                        CustomAccessibilityAction("Вправо") { model.input.turn(Direction.RIGHT) },
                        CustomAccessibilityAction("Шаг") { model.input.tap(); true },
                        CustomAccessibilityAction("Пауза") { model.pause(); true }
                    )
                }) {
                GameGridBackground()
                SnakeBoard(state, palette, impact = impact, impactElapsedMs = model.collisionElapsedMs,
                    fruitSprite = fruitSprite,
                    faceTime = { faceClock.value },
                    biteCue = { model.snakeBiteCue },
                    lightingTime = { model.snakeFaceTimeMs ?: -1L },
                    sampleMovement = {
                        // Read frame invalidation inside Canvas draw, not in composition. This never steps the engine.
                        visualFrame.longValue
                        model.sampledMovement
                    }, armorSeed = model.armorTextureSeed)
                if (food != null && fruitSprite != null) {
                    val cell = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()).boardCellSize()
                    BoardFruitArt(food, fruitSprite, cell)
                }
            }
            GameHud(state, Modifier.padding(top = gameplayScoreTopPadding))
        }
    }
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
