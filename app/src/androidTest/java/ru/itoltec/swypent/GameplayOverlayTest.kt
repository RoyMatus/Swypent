package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import java.io.File
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.screens.play.GameContent
import ru.itoltec.swypent.session.GameViewModel

class GameplayOverlayTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val fruit = Food(Cell(5, 0), Fruit.CHERRY)
    private val start = GameState(
        body = listOf(Cell(4, 0), Cell(3, 0), Cell(2, 0)),
        food = fruit,
        score = 88_888L,
    )

    @Test fun boardStartsBelowTheDigitsAndKeepsTheBottomEdgeAndGestures() {
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        val model = createModel()
        compose.setContent {
            SwypentTheme(darkTheme = true, dynamicColor = false) { SwypentApp(model) {} }
        }
        captureEvidence("full-window")

        val field = bounds("gameArea")
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val insets = compose.runOnIdle {
            checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
        }
        val safe = insets.getInsets(WindowInsetsCompat.Type.statusBars() or
            WindowInsetsCompat.Type.displayCutout())
        val navHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        assertTrue("The system status and navigation bars must be visible", safe.top > 0 && navHeight > 0)
        assertEquals(window.left + safe.left, field.left, 1f)
        assertEquals(window.right - safe.right, field.right, 1f)
        assertBoardBounds(window, window.top + safe.top)
        val firstRow = Rect(field.left, field.top, field.right, field.top + field.height / BoardGeometry.HEIGHT)
        assertTrue("The fruit must sit in the first playable row", firstRow.contains(bounds("food").center))

        compose.onNodeWithTag("score").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(start, model.game) }

        val board = compose.onNodeWithTag("gameArea")
        board.performTouchInput { click(Offset(center.x, firstRow.height / 2f)) }
        val scored = start.score + GameRules.fruitPoints(start.level)
        compose.runOnIdle {
            val current = checkNotNull(model.game)
            assertEquals(fruit.cell, current.body.first())
            assertEquals(start.body.size + 1, current.body.size)
            assertEquals(scored, current.score)
        }
        compose.onNodeWithTag("score").assertContentDescriptionEquals("Очки $scored")
        assertEquals(field, bounds("gameArea"))

        board.performTouchInput {
            click(Offset(center.x, height - navHeight - 1f))
        }
        compose.runOnIdle { assertEquals(Cell(6, 0), model.game?.body?.first()) }

        board.performTouchInput {
            down(center)
            moveTo(Offset(center.x, height * .25f), 40)
            up()
        }
        compose.runOnIdle { assertEquals(listOf(Direction.UP), model.game?.turns) }
        board.performTouchInput { click(center) }
        compose.runOnIdle {
            assertTrue("Moving up from row zero must hit the wall", model.game?.gameOver == true)
            assertEquals(Cell(6, 0), model.game?.body?.first())
        }
    }

    @Test fun aLongScoreKeepsTheSameFieldBoundsOnCompactPortraitAtLargeFontScale() {
        val model = createModel()
        var state by mutableStateOf(start)
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 2f)
            SwypentTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalDensity provides density) {
                    Box(Modifier.size(320.dp, 495.dp).testTag("compactWindow")) { GameContent(model, state) }
                }
            }
        }
        captureEvidence("compact")
        val window = bounds("compactWindow")
        val safeTop = compose.runOnIdle {
            val insets = checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
            insets.getInsets(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()).top
        }
        assertBoardBounds(window, window.top + safeTop)
        val initialField = bounds("gameArea")
        val initialScore = bounds("score")

        compose.runOnIdle { state = start.copy(score = Long.MAX_VALUE) }
        compose.onNodeWithTag("score").assertContentDescriptionEquals("Очки ${Long.MAX_VALUE}")
        val longScore = bounds("score")
        assertEquals(initialScore.top, longScore.top, 1f)
        assertEquals(initialScore.center.x, longScore.center.x, 1f)
        assertTrue("All digits must fit above the playable area",
            longScore.left >= initialField.left && longScore.right <= initialField.right &&
                longScore.bottom < initialField.top)
        assertEquals(initialField, bounds("gameArea"))
    }

    private fun assertBoardBounds(window: Rect, safeTop: Float) {
        val field = bounds("gameArea")
        val score = bounds("score")
        val density = compose.activity.resources.displayMetrics.density
        assertEquals("The score keeps its existing top inset", safeTop + 5f * density, score.top, 1f)
        assertEquals(field.center.x, score.center.x, 1f)
        assertTrue("The grid must start just below the digits",
            (field.top - score.bottom) / density in 2f..12f)
        assertEquals("The board must extend behind the navigation bar", window.bottom, field.bottom, 1f)
        assertEquals(field, bounds("gridBackground"))
        assertEquals(field, bounds("snakeBoard"))
        assertTrue("Food must not intrude into the score area", bounds("food").top >= field.top)
    }

    private fun createModel(): GameViewModel = compose.runOnIdle {
        val app = ApplicationProvider.getApplicationContext<Application>()
        GameViewModel(app, start, { compose.mainClock.currentTime }, false, animationsEnabled = { false })
    }

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun captureEvidence(viewport: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val label = InstrumentationRegistry.getArguments().getString("playfieldEvidence") ?: return
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(app.cacheDir, "playfield-$viewport-$label.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }
}
