package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** Compares real board renders with the approved cutouts composited over the same empty field. */
@SdkSuppress(minSdkVersion = 26)
class BoardFruitArtTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val target = Cell(8, 8)
    private val fixture = GameState(listOf(Cell(4, 12), Cell(3, 12), Cell(2, 12)))
    private var state by mutableStateOf(fixture)
    private var palette by mutableStateOf(GamePalettes.all.first())
    private var reference by mutableStateOf<ReferenceRaster?>(null)

    @Test fun approvedCutoutsRenderOnEveryTheme() {
        showBoard()
        val sources = Fruit.entries.associateWith(::approvedSource)
        try {
            for (theme in GamePalettes.all) {
                compose.runOnIdle {
                    palette = theme
                    state = fixture
                }
                val empty = captureEmptyBoard()
                try {
                    for ((fruit, source) in sources) {
                        assertPickup("${theme.id}-${fruit.name.lowercase()}", fruit, source, empty)
                    }
                } finally {
                    empty.recycle()
                }
            }
        } finally {
            sources.values.forEach(Bitmap::recycle)
        }
    }

    @Test fun fruitCollectionDoesNotMoveTheBoard() {
        showBoard()
        assertBoardStableAcrossFruitAwards()
    }

    @Test fun fruitCollectionDoesNotMoveTheCompactBoardAtLargeFontScale() {
        showBoard(compact = true)
        assertBoardStableAcrossFruitAwards()
    }

    @Test fun centeredScoreKeepsCompactBoardFixedAcrossDigitChangeAndFruitAward() {
        val engine = GameEngine(kotlin.random.Random(47))
        val quickStart = engine.newGame(5)
        showBoard(compact = true)
        val score = compose.onNodeWithTag("score")
        val board = compose.onNodeWithTag("snakeBoard", useUnmergedTree = true)
        compose.runOnIdle { state = quickStart.copy(score = 999L) }
        assertEquals(5, quickStart.level)
        score.assertContentDescriptionEquals("Очки 999")
        compose.onNodeWithTag("fruitsEaten", useUnmergedTree = true).assertDoesNotExist()
        val boardBounds = board.fetchSemanticsNode().boundsInRoot
        assertEquals(boardBounds.center.x, score.fetchSemanticsNode().boundsInRoot.center.x, 1f)

        val headNext = quickStart.body.first().move(quickStart.direction)
        compose.runOnIdle {
            state = state.copy(score = 1_000L)
        }
        score.assertContentDescriptionEquals("Очки 1000")
        assertEquals(boardBounds, board.fetchSemanticsNode().boundsInRoot)
        assertEquals(boardBounds.center.x, score.fetchSemanticsNode().boundsInRoot.center.x, 1f)

        compose.runOnIdle {
            state = quickStart.copy(score = 79_999L, food = Food(headNext, Fruit.CHERRY))
        }
        compose.runOnIdle { state = engine.step(state) }
        score.assertContentDescriptionEquals("Очки 81999")
        assertEquals(boardBounds, board.fetchSemanticsNode().boundsInRoot)
        assertEquals(boardBounds.center.x, score.fetchSemanticsNode().boundsInRoot.center.x, 1f)

        compose.runOnIdle { state = state.copy(score = Long.MAX_VALUE) }
        score.assertContentDescriptionEquals("Очки ${Long.MAX_VALUE}")
        val scoreBounds = score.fetchSemanticsNode().boundsInRoot
        assertEquals(boardBounds, board.fetchSemanticsNode().boundsInRoot)
        assertEquals(boardBounds.center.x, scoreBounds.center.x, 1f)
        assertTrue(scoreBounds.left >= boardBounds.left && scoreBounds.right <= boardBounds.right)
    }

    private fun assertBoardStableAcrossFruitAwards() {
        val board = compose.onNodeWithTag("snakeBoard", useUnmergedTree = true)
        val initialBounds = board.fetchSemanticsNode().boundsInRoot
        assertTrue(initialBounds.width > 0 && initialBounds.height > 0)
        // The removed grid used three columns, adding rows at awards one, four, and seven.
        for (awards in listOf(1, 3, 4, 6, 7)) {
            compose.runOnIdle {
                state = fixture.copy(score = awards.toLong() * GameRules.FRUIT_STEP)
            }
            assertEquals(
                "Board bounds after $awards fruit awards",
                initialBounds,
                board.fetchSemanticsNode().boundsInRoot,
            )
        }
        compose.onAllNodesWithTag("earnedFruits", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun cherryGapsRevealTheUserPhotoAndGrid() {
        val model = showBoard(compact = true)
        val source = checkerboardPhoto()
        try {
            compose.waitUntil(5_000) { !model.background.busy }
            compose.runOnIdle { model.background.choose(app.contentResolver, Uri.fromFile(source)) }
            compose.waitUntil(5_000) { !model.background.busy }
            compose.runOnIdle { model.background.save() }
            compose.waitUntil(5_000) { !model.background.busy && model.background.image != null }
            compose.runOnIdle { assertTrue("The saved custom photo is enabled", model.background.enabled) }
            val empty = captureEmptyBoard()
            val cherry = approvedSource(Fruit.CHERRY)
            try {
                assertPickup("user-photo-cherry", Fruit.CHERRY, cherry, empty)
            } finally {
                cherry.recycle()
                empty.recycle()
            }
        } finally {
            source.delete()
            compose.runOnIdle {
                model.background.cancel()
                model.background.image?.file?.let(::deleteBackgroundCopy)
            }
        }
    }

    private fun showBoard(compact: Boolean = false): GameViewModel {
        val model = GameViewModel(app, fixture, { 1000L }, false)
        if (compact) compose.activityRule.scenario.onActivity { it.enableEdgeToEdge() }
        compose.setContent {
            val density = LocalDensity.current
            val testDensity = if (compact) Density(density.density, fontScale = 2f) else density
            val frame = if (compact) Modifier.size(320.dp, 495.dp) else Modifier.fillMaxSize()
            SwypentTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalGamePalette provides palette, LocalDensity provides testDensity) {
                    Box(frame, contentAlignment = AbsoluteAlignment.TopLeft) {
                        GameContent(model, state)
                        reference?.let { ReferenceImage(it) }
                    }
                }
            }
        }
        return model
    }

    private fun assertPickup(label: String, fruit: Fruit, source: Bitmap, empty: Bitmap) {
        compose.runOnIdle { state = fixture.copy(food = Food(target, fruit)) }
        compose.onAllNodesWithTag("food", useUnmergedTree = true).assertCountEquals(1)
        val board = captureBoard()
        val expectedDraw = spriteRect(empty, source)
        val measuredDraw = measuredSpriteRect()
        assertBounds(label, expectedDraw, measuredDraw)
        val crop = Rect(expectedDraw).apply { inset(-4, -4) }
        val actual = Bitmap.createBitmap(board, crop.left, crop.top, crop.width(), crop.height())
        try {
            // Compare artwork at the measured raster rectangle after independently verifying placement.
            measuredDraw.offset(-crop.left, -crop.top)
            saveCapture(actual, label)
            if (fruit == Fruit.CHERRY) assertCherryGap(label, actual, empty, measuredDraw, crop)
            val expected = captureReference(ReferenceRaster(empty, source, crop, measuredDraw))
            try {
                assertPixels(label, actual, expected)
            } finally {
                expected.recycle()
            }
            compose.onNodeWithTag("food", useUnmergedTree = true).assertContentDescriptionEquals(fruit.title)
        } finally {
            actual.recycle()
            board.recycle()
        }
    }

    private data class ReferenceRaster(val empty: Bitmap, val source: Bitmap, val crop: Rect, val draw: Rect)

    private fun captureReference(raster: ReferenceRaster): Bitmap {
        compose.runOnIdle { reference = raster }
        try {
            return compose.onNodeWithTag("fruitRasterReference").captureToImage().asAndroidBitmap()
        } finally {
            compose.runOnIdle { reference = null }
            compose.waitForIdle()
        }
    }

    /** Draws the approved source without using BoardFruitArt, through the same screen rasterizer. */
    @Composable
    private fun ReferenceImage(raster: ReferenceRaster) = with(LocalDensity.current) {
        val crop = raster.crop
        val draw = raster.draw
        Box(Modifier.size(crop.width().toDp(), crop.height().toDp()).testTag("fruitRasterReference"),
            contentAlignment = AbsoluteAlignment.TopLeft) {
            Canvas(Modifier.fillMaxSize()) {
                val cropSize = IntSize(crop.width(), crop.height())
                drawImage(raster.empty.asImageBitmap(), srcOffset = IntOffset(crop.left, crop.top),
                    srcSize = cropSize, dstSize = cropSize)
            }
            Image(raster.source.asImageBitmap(), contentDescription = null,
                modifier = Modifier.absoluteOffset(draw.left.toDp(), draw.top.toDp())
                    .size(draw.width().toDp(), draw.height().toDp()))
        }
    }

    private fun measuredSpriteRect(): Rect {
        val field = compose.onNodeWithTag("gameArea").fetchSemanticsNode().boundsInRoot
        val image = compose.onNodeWithTag("food", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(
            (image.left - field.left).roundToInt(),
            (image.top - field.top).roundToInt(),
            (image.right - field.left).roundToInt(),
            (image.bottom - field.top).roundToInt()
        )
    }

    private fun assertBounds(label: String, expected: Rect, measured: Rect) {
        assertTrue(
            "$label: expected image bounds $expected (±1 px), measured $measured",
            abs(expected.left - measured.left) <= 1 && abs(expected.top - measured.top) <= 1 &&
                abs(expected.width() - measured.width()) <= 1 && abs(expected.height() - measured.height()) <= 1
        )
    }

    private fun assertCherryGap(label: String, actual: Bitmap, empty: Bitmap, draw: Rect, crop: Rect) {
        // This source point is inside the fully transparent opening between the cherry stems.
        val x = draw.left + 119 * draw.width() / 256
        val y = draw.top + 100 * draw.height() / 256
        assertEquals("$label: the cherry stem gap at crop pixel ($x, $y)",
            empty.getPixel(x + crop.left, y + crop.top), actual.getPixel(x, y))
    }

    private fun spriteRect(board: Bitmap, source: Bitmap): Rect {
        val bounds = Rect()
        val pixels = source.pixels()
        for (y in 0 until source.height) for (x in 0 until source.width) {
            if (Color.alpha(pixels[y * source.width + x]) >= 8) bounds.union(x, y, x + 1, y + 1)
        }
        val pitchX = board.width.toFloat() / BoardGeometry.WIDTH
        val pitchY = board.height.toFloat() / BoardGeometry.HEIGHT
        val scale = 1.16f * minOf(pitchX / bounds.width(), pitchY / bounds.height())
        val left = (pitchX * (target.x + .5f) - scale * bounds.exactCenterX()).roundToInt()
        val top = (pitchY * (target.y + .5f) - scale * bounds.exactCenterY()).roundToInt()
        return Rect(left, top, left + (scale * source.width).roundToInt(), top + (scale * source.height).roundToInt())
    }

    private fun assertPixels(label: String, actual: Bitmap, expected: Bitmap) {
        val actualPixels = actual.pixels()
        val expectedPixels = expected.pixels()
        assertEquals("$label: reference width", actual.width, expected.width)
        assertEquals("$label: reference height", actual.height, expected.height)
        val differences = IntArray(actualPixels.size) { colorDistance(actualPixels[it], expectedPixels[it]) }
        val mismatches = differences.count { it > 4 }
        val largerDifferences = differences.count { it > 16 }
        val allowedMismatches = actualPixels.size * 3 / 100
        if (mismatches <= allowedMismatches && largerDifferences == 0) return
        saveCapture(expected, "$label-expected")
        val majorDifferences = differences.count { it > 32 }
        fail(
            "$label: $mismatches of ${actualPixels.size} pixels differ by >4 (allowed $allowedMismatches), " +
                "$largerDifferences differ by >16 (allowed 0) and $majorDifferences by >32 " +
                "(max ${differences.max()}); " +
                "see cache/ticket-10/$label.png and $label-expected.png"
        )
    }

    private fun colorDistance(a: Int, b: Int): Int = maxOf(
        abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)),
        abs(Color.blue(a) - Color.blue(b))
    )

    private fun Bitmap.pixels(): IntArray = IntArray(width * height).also {
        getPixels(it, 0, width, 0, 0, width, height)
    }

    private fun captureBoard(): Bitmap =
        compose.onNodeWithTag("gameArea").captureToImage().asAndroidBitmap()

    private fun captureEmptyBoard(): Bitmap {
        compose.onAllNodesWithTag("food", useUnmergedTree = true).assertCountEquals(0)
        return captureBoard()
    }

    private fun saveCapture(bitmap: Bitmap, name: String) {
        val directory = File(app.cacheDir, "ticket-10").apply { check(isDirectory || mkdirs()) }
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Capture failed: $name" }
        }
    }

    private fun checkerboardPhoto(): File {
        val bitmap = Bitmap.createBitmap(240, 400, Bitmap.Config.ARGB_8888)
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val color = if ((x / 8 + y / 8) % 2 == 0) Color.rgb(251, 193, 110) else Color.rgb(22, 38, 74)
            bitmap.setPixel(x, y, color)
        }
        return File.createTempFile("fruit-photo-", ".png", app.cacheDir).also { file ->
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            bitmap.recycle()
        }
    }

    private fun approvedSource(fruit: Fruit): Bitmap {
        val id = when (fruit) {
            Fruit.CHERRY -> R.drawable.board_fruit_cherry
            Fruit.BANANA -> R.drawable.board_fruit_banana
            Fruit.GRAPES -> R.drawable.board_fruit_grapes
            Fruit.STRAWBERRY -> R.drawable.board_fruit_strawberry
            Fruit.APPLE -> R.drawable.board_fruit_apple
            Fruit.PEAR -> R.drawable.board_fruit_pear
            Fruit.PINEAPPLE -> R.drawable.board_fruit_pineapple
            Fruit.WATERMELON -> R.drawable.board_fruit_watermelon
        }
        return requireNotNull(BitmapFactory.decodeResource(app.resources, id))
    }
}
