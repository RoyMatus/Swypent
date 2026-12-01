package ru.itoltec.swypent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal const val FRUIT_GAP = 4f
private const val FOOD_CELL_FRACTION = .92f
private val FoodBackdrop = Color(0xff171b24)

internal data class GameplayGeometry(val safeTop: Float, val cellHeight: Float)

internal fun gameplayGeometry(height: Float, safeTop: Float): GameplayGeometry =
    GameplayGeometry(safeTop, (height - safeTop).coerceAtLeast(0f) / BoardGeometry.HEIGHT)

@Composable
internal fun GameGridBackground(geometry: GameplayGeometry? = null) {
    val palette = LocalGamePalette.current
    Canvas(Modifier.fillMaxSize().testTag("gridBackground")) {
        for (column in 0..BoardGeometry.WIDTH) {
            val x = column * size.width / BoardGeometry.WIDTH
            drawLine(palette.grid, Offset(x, 0f), Offset(x, size.height))
        }
        val stepY = geometry?.cellHeight ?: size.height / BoardGeometry.HEIGHT
        val top = geometry?.safeTop ?: 0f
        for (row in 0..BoardGeometry.HEIGHT) {
            val y = top + row * stepY
            drawLine(palette.grid, Offset(0f, y), Offset(size.width, y))
        }
    }
}

@Composable
internal fun GameContent(model: GameViewModel, state: GameState) {
    val palette = LocalGamePalette.current
    val playing = model.screen == GameScreen.PLAYING
    val density = LocalDensity.current.density
    Box(Modifier.fillMaxSize().background(palette.glass)) {
        if (model.background.enabled) BackgroundImageLayer(model.background.image, model.background.crop)
        else ThemedFieldBackground(palette)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 2.dp)) {
            GameHud(state, Modifier.padding(vertical = 5.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxSize().testTag("gameArea")
                .gamePointerInput(model, playing, density)
                .semantics {
                    val head = state.body.first()
                    val food = state.food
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
                SnakeBoard(state, palette)
                val cellWidth = maxWidth / BoardGeometry.WIDTH
                val cellHeight = maxHeight / BoardGeometry.HEIGHT
                val fruitSize = minOf(cellWidth, cellHeight) * FOOD_CELL_FRACTION
                state.food?.let { food ->
                    Box(Modifier.offset(
                        x = cellWidth * food.cell.x + (cellWidth - fruitSize) / 2,
                        y = cellHeight * food.cell.y + (cellHeight - fruitSize) / 2
                    ).size(fruitSize).background(FoodBackdrop,
                        androidx.compose.foundation.shape.CircleShape)) {
                        FruitIcon(food.fruit, Modifier.fillMaxSize().padding(1.dp).testTag("food"))
                    }
                }
            }
        }
    }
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
