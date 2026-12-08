package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.graphics.toArgb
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
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import kotlin.math.roundToInt

class GameplayOverlayTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val fruit = Food(Cell(5, 0), Fruit.CHERRY)
    private val start = GameState(
        body = listOf(Cell(4, 0), Cell(3, 0), Cell(2, 0)),
        food = fruit,
        score = 88_888L,
    )

    @Test fun boardSpansTheWindowBelowTheStatusBarAndTouchesUnderTheScoreStillPlay() {
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.mainClock.autoAdvance = false
        val model = createModel()
        compose.setContent {
            SwypentTheme(darkTheme = true, dynamicColor = false) { SwypentApp(model) {} }
        }
        compose.mainClock.advanceTimeByFrame()
        val field = bounds("gameArea")
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val insets = compose.runOnIdle {
            checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
        }
        val safeTop = insets.getInsets(WindowInsetsCompat.Type.statusBars() or
            WindowInsetsCompat.Type.displayCutout()).top
        val navHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
        assertTrue("The system status and navigation bars must be visible", safeTop > 0 && navHeight > 0)
        assertEquals("The grid must start directly below the status bar", window.top + safeTop, field.top, 1f)
        assertEquals("The playfield must extend behind the navigation bar", window.bottom, field.bottom, 1f)
        assertEquals(field, bounds("gridBackground"))
        assertEquals(field, bounds("snakeBoard"))
        val score = bounds("score")
        assertEquals(field.center.x, score.center.x, 1f)
        assertTrue("The score covers the first playable row", score.top in
            field.top..(field.top + field.height / BoardGeometry.HEIGHT))
        assertTrue("The fruit under the score remains in the first row", bounds("food").overlaps(score))

        compose.onNodeWithTag("score").performTouchInput { click(Offset(width * .3f, center.y)) }
        compose.mainClock.advanceTimeByFrame()
        val scored = start.score + GameRules.fruitPoints(start.level)
        compose.runOnIdle {
            val current = checkNotNull(model.game)
            assertEquals(fruit.cell, current.body.first())
            assertEquals(start.body.size + 1, current.body.size)
            assertEquals(scored, current.score)
        }
        compose.onNodeWithTag("score").assertContentDescriptionEquals("Очки $scored")
        assertEquals(field, bounds("gameArea"))

        compose.onNodeWithTag("gameArea").performTouchInput {
            click(Offset(center.x, height - navHeight - 1f))
        }
        compose.runOnIdle { assertEquals(Cell(6, 0), model.game?.body?.first()) }
    }

    @Test @SdkSuppress(minSdkVersion = 26)
    fun lightAndDarkScoreDigitsDrawOverFruitAndSnakeOnCompactBoard() {
        val model = createModel()
        var palette by mutableStateOf(GamePalettes.find("classic"))
        var state by mutableStateOf(start)
        val clear = start.copy(food = null, score = 0L)
        val snake = start.copy(food = null, body = listOf(fruit.cell) + start.body)
        compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 2f)
            SwypentTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalGamePalette provides palette, LocalDensity provides density) {
                    Box(Modifier.size(320.dp, 495.dp).testTag("compactWindow")) { GameContent(model, state) }
                }
            }
        }
        val field = bounds("gameArea")
        assertEquals(bounds("compactWindow").bottom, field.bottom, 1f)
        val wideScore = bounds("score")
        assertEquals(field.center.x, wideScore.center.x, 1f)
        assertTrue(wideScore.overlaps(field))
        for (themeId in listOf("classic", "github_light")) {
            compose.runOnIdle {
                palette = GamePalettes.find(themeId)
                state = clear
            }
            val shortScoreLeft = bounds("score").left
            val blank = captureField()
            try {
                for (occupant in listOf(start, snake)) {
                    compose.runOnIdle { state = occupant.copy(score = 0L) }
                    val unobscured = captureField()
                    compose.runOnIdle { state = occupant }
                    val withScore = captureField()
                    try {
                        val sample = Rect(wideScore.left, wideScore.top, shortScoreLeft, wideScore.bottom)
                            .translate(-field.topLeft)
                        assertLayering(themeId, sample, palette.text.toArgb(), blank, unobscured, withScore)
                        assertEquals(field, bounds("gameArea"))
                    } finally {
                        unobscured.recycle()
                        withScore.recycle()
                    }
                }
            } finally {
                blank.recycle()
            }
        }
    }

    private fun createModel(): GameViewModel = compose.runOnIdle {
        val app = ApplicationProvider.getApplicationContext<Application>()
        GameViewModel(app, start, { compose.mainClock.currentTime }, false, animationsEnabled = { false })
    }

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @RequiresApi(26)
    private fun captureField(): Bitmap =
        compose.onNodeWithTag("gameArea").captureToImage().asAndroidBitmap()

    private fun assertLayering(
        themeId: String, sample: Rect, scoreColor: Int, blank: Bitmap, unobscured: Bitmap, withScore: Bitmap,
    ) {
        var visible = false
        var covered = false
        for (y in sample.top.roundToInt() until sample.bottom.roundToInt()) {
            for (x in sample.left.roundToInt() until sample.right.roundToInt()) {
                val occupantPixel = unobscured.getPixel(x, y)
                if (occupantPixel == blank.getPixel(x, y) || occupantPixel == scoreColor) continue
                val renderedPixel = withScore.getPixel(x, y)
                visible = visible || renderedPixel == occupantPixel
                covered = covered || renderedPixel == scoreColor
            }
        }
        assertTrue("$themeId: the opaque score segments must draw above the occupant", covered)
        assertTrue("$themeId: the occupant must remain visible through the score overlay", visible)
    }
}
