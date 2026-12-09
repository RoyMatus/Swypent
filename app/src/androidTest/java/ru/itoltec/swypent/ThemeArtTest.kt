package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import java.io.File
import kotlin.math.abs
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.board.BoardFruitArt
import ru.itoltec.swypent.board.BoardFruitSprites
import ru.itoltec.swypent.board.SnakeBoard
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.menu.LocalMenuSkyAnimations
import ru.itoltec.swypent.menu.MenuSkyArtwork
import ru.itoltec.swypent.menu.loadMenuScene
import ru.itoltec.swypent.menu.menuArtworkResources
import ru.itoltec.swypent.session.GameViewModel

/** Checks production Compose screens with fixed game time and an authored head-first fixture. */
@SdkSuppress(minSdkVersion = 26)
class ThemeArtTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val fixture = GameState(
        listOf(Cell(8, 8), Cell(7, 8), Cell(6, 8), Cell(5, 8), Cell(4, 8), Cell(4, 9),
            Cell(4, 10), Cell(5, 10), Cell(6, 10), Cell(7, 10), Cell(8, 10), Cell(8, 11),
            Cell(8, 12), Cell(7, 12), Cell(6, 12), Cell(5, 12), Cell(4, 12), Cell(3, 12), Cell(2, 12)),
        direction = Direction.RIGHT,
        food = Food(Cell(10, 8), Fruit.APPLE)
    )

    @Test fun titleSpansFreshAndResumableRows() {
        val model = model(null)
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, 2f),
                LocalMenuSkyAnimations provides false
            ) {
                Box(Modifier.size(320.dp, 480.dp)) { SwypentApp(model) {} }
            }
        }
        assertTitleSpansActions("compact fresh menu")
        compose.onNodeWithTag("newGame").performClick()
        compose.onNodeWithTag("snakeBoard").assertIsDisplayed()
        compose.runOnIdle { model.pause() }
        assertTitleSpansActions("compact resumable menu", resumable = true)
        compose.onNodeWithTag("resumeGame").performClick()
        compose.onNodeWithTag("snakeBoard").assertIsDisplayed()
    }

    @Test fun everyThemeShowsItsMenuAndFixture() {
        val fresh = model(null)
        val board = model(fixture)
        var current by mutableStateOf(fresh)
        val evidence = evidenceDirectory()
        compose.setContent {
            CompositionLocalProvider(LocalMenuSkyAnimations provides false) {
                SwypentTheme(darkTheme = true, dynamicColor = false) {
                    key(current) { SwypentApp(current) {} }
                }
            }
        }
        val menuSamples = mutableSetOf<Long>()
        val fieldSamples = mutableSetOf<Long>()
        for (palette in GamePalettes.all) {
            val id = palette.id
            compose.runOnIdle { current = fresh; fresh.options.setPalette(id) }
            assertTitleSpansActions("$id fresh menu", themeId = id)
            val menu = capture(evidence, "menu-$id")
            assertTrue("$id menu pixels duplicate a preceding theme", menuSamples.add(menu.sampleSignature()))

            compose.runOnIdle { current = board; board.options.setPalette(id); board.pause() }
            assertTitleSpansActions("$id resumable menu", themeId = id, resumable = true)
            compose.onNodeWithTag("resumeGame").performClick()
            compose.onNodeWithTag("snakeBoard").assertIsDisplayed()
            compose.onNodeWithTag("food").assertIsDisplayed()
            val field = capture(evidence, "field-$id")
            assertTrue("$id field pixels duplicate a preceding theme", fieldSamples.add(field.sampleSignature()))
            val boardCrop = compose.onNodeWithTag("snakeBoard").captureToImage().asAndroidBitmap()
            save(boardCrop, evidence, "board-$id")
            compose.runOnIdle { assertEquals("$id fixture changed", fixture, board.game) }
        }
    }

    @Test fun boardFruitStaysInItsLogicalCellUntilPickedUp() {
        val food = Food(Cell(BoardGeometry.WIDTH - 1, 5), Fruit.BANANA)
        val start = GameState(listOf(Cell(9, 5), Cell(8, 5), Cell(7, 5)), direction = Direction.RIGHT, food = food)
        val model = GameViewModel(app, start, { 1000L }, false, animationsEnabled = { false })
        compose.setContent {
            CompositionLocalProvider(LocalMenuSkyAnimations provides false) { SwypentApp(model) {} }
        }
        val board = compose.onNodeWithTag("gameArea")
        val fruit = compose.onNodeWithTag("food")
        fruit.assertIsDisplayed()
        val step = board.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Шаг" }
        compose.runOnIdle {
            assertTrue(step.action())
            assertEquals(Cell(10, 5), model.game?.body?.first())
            assertEquals(food, model.game?.food)
            assertEquals(start.body.size, model.game?.body?.size)
            model.pause()
        }
        fruit.assertDoesNotExist()
        compose.onNodeWithTag("resumeGame").performClick()
        fruit.assertIsDisplayed()
        compose.runOnIdle { assertEquals(food, model.game?.food) }
        val resumedStep = board.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .single { it.label == "Шаг" }
        compose.runOnIdle {
            assertTrue(resumedStep.action())
            val picked = checkNotNull(model.game)
            assertEquals(food.cell, picked.body.first())
            assertEquals(start.body.size + 1, picked.body.size)
            assertEquals(1, picked.eaten)
            assertEquals(start.score + GameRules.fruitPoints(start.level), picked.score)
            assertTrue(checkNotNull(picked.food).cell !in picked.body)
        }
        fruit.assertIsDisplayed()
        compose.runOnIdle {
            model.input.tap()
            assertTrue(checkNotNull(model.game).gameOver)
        }
        fruit.assertDoesNotExist()
    }

    @Test fun boardFruitIsCenteredInsideTheBoardAndKeepsItsSizeAtTheEdges() {
        val center = Cell(4, 7)
        var cell by mutableStateOf(center)
        var pitchX by mutableStateOf(50)
        var pitchY by mutableStateOf(50)
        var backdrop by mutableStateOf(Color.Black)
        var fruit by mutableStateOf(Fruit.WATERMELON)
        var paletteId by mutableStateOf("classic")
        val sprites = BoardFruitSprites.load(app.resources)
        compose.setContent {
            val density = LocalDensity.current
            val width = with(density) { pitchX.toDp() }
            val height = with(density) { pitchY.toDp() }
            val guard = with(density) { 8.toDp() }
            Box(Modifier.background(backdrop).testTag("fruitGuard").padding(guard)) {
                Box(Modifier.size(width * BoardGeometry.WIDTH, height * BoardGeometry.HEIGHT)) {
                    BoardFruitArt(Food(cell, fruit), sprites[paletteId, fruit],
                        Size(pitchX.toFloat(), pitchY.toFloat()))
                }
            }
        }
        val guard = compose.onNodeWithTag("fruitGuard")
        for (height in listOf(50, 60)) {
            compose.runOnIdle { pitchY = height; backdrop = Color.Black }
            val black = guard.captureToImage().asAndroidBitmap()
            compose.runOnIdle { backdrop = Color.White }
            val white = guard.captureToImage().asAndroidBitmap()
            assertEquals(50 * BoardGeometry.WIDTH + 16, black.width)
            assertEquals(height * BoardGeometry.HEIGHT + 16, black.height)
            val ink = fruitAlphaBounds(black, white)
            // The approved Classic watermelon occupies [12, 31, 244, 224) at alpha >= 8.
            val scale = 1.16f * minOf(50f / 232f, height / 193f)
            assertNear("50×$height watermelon width", 232f * scale, ink.width().toFloat())
            assertNear("50×$height watermelon height", 193f * scale, ink.height().toFloat())
            assertNear("50×$height watermelon center x", 233f, ink.exactCenterX())
            assertNear("50×$height watermelon center y", 8f + 7.5f * height, ink.exactCenterY())
            Log.i("BoardFruitEvidence", "Watermelon at 50×$height px pitch: $ink (8 px guard)")
            black.recycle()
            white.recycle()
        }
        compose.runOnIdle { cell = center; pitchY = 45; backdrop = Color.Black }
        assertFruitFitsAtEdges(guard, center, IntSize(50, 45), "classic-watermelon") { cell = it }
        compose.runOnIdle {
            cell = center
            pitchX = 47
            pitchY = 60
            paletteId = "dracula"
            fruit = Fruit.BANANA
        }
        assertFruitFitsAtEdges(guard, center, IntSize(47, 60), "dracula-banana") { cell = it }
    }

    private fun assertFruitFitsAtEdges(
        guard: SemanticsNodeInteraction, center: Cell, pitch: IntSize, label: String, moveFruit: (Cell) -> Unit,
    ) {
        val lastX = BoardGeometry.WIDTH - 1
        val lastY = BoardGeometry.HEIGHT - 1
        val columns = listOf(0, center.x, lastX)
        val rows = listOf(0, center.y, lastY)
        val baseline = guard.captureToImage().asAndroidBitmap()
        assertEquals(pitch.width * BoardGeometry.WIDTH + 16, baseline.width)
        assertEquals(pitch.height * BoardGeometry.HEIGHT + 16, baseline.height)
        val centeredInk = baseline.inkBounds()
        val field = Rect(8, 8, baseline.width - 8, baseline.height - 8)
        baseline.recycle()
        val evidence = File(app.cacheDir, "ticket-97").apply { check(isDirectory || mkdirs()) }
        for (x in columns) for (y in rows) {
            if (Cell(x, y) == center) continue
            compose.runOnIdle { moveFruit(Cell(x, y)) }
            val image = guard.captureToImage().asAndroidBitmap()
            val ink = image.inkBounds()
            assertTrue("$label at ($x,$y) must stay inside the guard: $ink", field.contains(ink))
            assertEquals("$label at ($x,$y) visible width", centeredInk.width(), ink.width())
            assertEquals("$label at ($x,$y) visible height", centeredInk.height(), ink.height())
            val centeredX = centeredInk.left + (x - center.x) * pitch.width
            val centeredY = centeredInk.top + (y - center.y) * pitch.height
            val left = centeredX.coerceIn(field.left, field.right - ink.width())
            val top = centeredY.coerceIn(field.top, field.bottom - ink.height())
            assertNear("$label at ($x,$y) left", left.toFloat(), ink.left.toFloat())
            assertNear("$label at ($x,$y) top", top.toFloat(), ink.top.toFloat())
            save(image, evidence, "$label-$x-$y")
            image.recycle()
        }
    }

    private fun fruitAlphaBounds(black: Bitmap, white: Bitmap): Rect {
        val darkPixels = IntArray(black.width * black.height)
        val lightPixels = IntArray(darkPixels.size)
        black.getPixels(darkPixels, 0, black.width, 0, 0, black.width, black.height)
        white.getPixels(lightPixels, 0, white.width, 0, 0, white.width, white.height)
        val bounds = Rect()
        for (y in 0 until black.height) for (x in 0 until black.width) {
            val index = y * black.width + x
            val alpha = 255 + AndroidColor.red(darkPixels[index]) - AndroidColor.red(lightPixels[index])
            if (alpha >= 8) bounds.union(x, y, x + 1, y + 1)
        }
        return bounds
    }

    @Test fun authoredMotionChangesExactlyTheAnimatedThemes() {
        val stillThemes = setOf("classic", "vscode", "solarized_dark", "catppuccin")
        var palette by mutableStateOf(GamePalettes.find(null))
        var seconds by mutableStateOf(0.0)
        compose.setContent {
            val density = LocalDensity.current
            val resources = LocalContext.current.resources
            val id = palette.id
            val scene = remember(resources, id) { loadMenuScene(resources, id) }
            Box(Modifier.size(with(density) { 512.toDp() }, with(density) { 1024.toDp() })) {
                MenuSkyArtwork(scene, approach = 1f) { seconds }
            }
        }
        for (theme in GamePalettes.all) {
            compose.runOnIdle { palette = theme; seconds = 0.0 }
            val still = compose.onRoot().captureToImage().asAndroidBitmap()
            compose.runOnIdle { seconds = 7.25 }
            val later = compose.onRoot().captureToImage().asAndroidBitmap()
            assertEquals("${theme.id} motion at 7.25 s", theme.id in stillThemes, still.sameAs(later))
        }
    }

    @Test fun headFillsOneAndAHalfCellsInEveryDirection() {
        val center = Cell(4, 7)
        var state by mutableStateOf(GameState(listOf(center)))
        showGeometryBoard(state = { state })
        for (direction in Direction.entries) {
            compose.runOnIdle { state = GameState(listOf(center), direction = direction) }
            val bounds = snakeInkBounds(60)
            assertNear("$direction head extent", 90f, maxOf(bounds.width(), bounds.height()).toFloat())
            val headingExtent = if (direction.dx == 0) bounds.height() else bounds.width()
            assertNear("$direction head long axis", 90f, headingExtent.toFloat())
            assertNear("$direction head center x", 270f, bounds.exactCenterX())
            assertNear("$direction head center y", 450f, bounds.exactCenterY())
        }
    }

    @Test fun tailTipReachesTheFarEdgeOnSquareAndRectangularGrids() {
        val center = Cell(4, 7)
        var state by mutableStateOf(fixture)
        var pitchY by mutableStateOf(60)
        showGeometryBoard(state = { state }, pitchY = { pitchY })
        for (height in listOf(60, 72)) {
            for (direction in Direction.entries) {
                // The authored fixture points left at x=120. Short snakes isolate the other tips.
                val next = if (direction == Direction.RIGHT && height == 60) fixture
                else GameState(listOf(center.move(direction), center), direction = direction)
                compose.runOnIdle { pitchY = height; state = next }
                val bounds = snakeInkBounds(height)
                val tail = next.body.last()
                val target = when (direction) {
                    Direction.RIGHT -> tail.x * 60 to bounds.left
                    Direction.LEFT -> (tail.x + 1) * 60 to bounds.right
                    Direction.DOWN -> tail.y * height to bounds.top
                    Direction.UP -> (tail.y + 1) * height to bounds.bottom
                }
                assertNear("$direction tail at a 60×$height pitch", target.first.toFloat(), target.second.toFloat())
            }
        }
    }

    @Test fun enlargedHeadClipsAtEveryBoardEdge() {
        val center = Cell(4, 7)
        var state by mutableStateOf(GameState(listOf(center)))
        showGeometryBoard(state = { state })
        for (direction in Direction.entries) {
            val wall = when (direction) {
                Direction.RIGHT -> Cell(BoardGeometry.WIDTH - 1, center.y)
                Direction.DOWN -> Cell(center.x, BoardGeometry.HEIGHT - 1)
                Direction.LEFT -> Cell(0, center.y)
                Direction.UP -> Cell(center.x, 0)
            }
            compose.runOnIdle { state = GameState(listOf(wall), direction = direction) }
            val image = compose.onNodeWithTag("boardGuard").captureToImage().asAndroidBitmap()
            assertEquals(60 * BoardGeometry.WIDTH + 16, image.width)
            assertEquals(60 * BoardGeometry.HEIGHT + 16, image.height)
            val ink = image.inkBounds()
            val edge = when (direction) {
                Direction.RIGHT -> (image.width - 8) to ink.right
                Direction.DOWN -> (image.height - 8) to ink.bottom
                Direction.LEFT -> 8 to ink.left
                Direction.UP -> 8 to ink.top
            }
            assertEquals("$direction head is clipped at the board edge", edge.first, edge.second)
        }
    }

    @Test fun adjacentBendsConnectWithoutJoiningParallelRows() {
        val pitch = 60
        val body = listOf(Cell(8, 8), Cell(7, 8), Cell(6, 8), Cell(5, 8), Cell(5, 9),
            Cell(6, 9), Cell(7, 9), Cell(8, 9), Cell(9, 9))
        val state = GameState(body, direction = Direction.RIGHT)
        showGeometryBoard(state = { state })
        val bitmap = compose.onNodeWithTag("snakeBoard").captureToImage().asAndroidBitmap()
        save(bitmap, evidenceDirectory(), "tight-u-classic")
        for ((start, end) in body.zipWithNext()) {
            val gap = (0..pitch).firstOrNull { distance ->
                val x = start.x * pitch + pitch / 2 + distance * (end.x - start.x)
                val y = start.y * pitch + pitch / 2 + distance * (end.y - start.y)
                !bitmap.getPixel(x, y).hasVisibleInk()
            }
            assertNull("Gap between $start and $end at $gap px from the first center", gap)
        }
        for (column in 6..7) {
            val x = column * pitch + pitch / 2
            assertTrue("Parallel rows touch at column $column",
                (9 * pitch - 1..9 * pitch + 1).none { bitmap.getPixel(x, it).hasVisibleInk() })
        }
    }

    private fun showGeometryBoard(state: () -> GameState, pitchY: () -> Int = { 60 }) {
        val palette = GamePalettes.find("classic")
        compose.setContent {
            val density = LocalDensity.current
            val width = with(density) { (60 * BoardGeometry.WIDTH).toDp() }
            val height = with(density) { (pitchY() * BoardGeometry.HEIGHT).toDp() }
            val guard = with(density) { 8.toDp() }
            Box(Modifier.background(Color.Black).testTag("boardGuard").padding(guard)) {
                Box(Modifier.size(width, height)) { SnakeBoard(state(), palette) }
            }
        }
    }

    private fun model(state: GameState?) = GameViewModel(app, state, { 1000L }, false)

    private fun assertTitleSpansActions(label: String, themeId: String = "classic", resumable: Boolean = false) {
        val logo = compose.onNodeWithTag("gameLogo").fetchSemanticsNode().boundsInRoot
        val newGame = compose.onNodeWithTag("newGame").fetchSemanticsNode().boundsInRoot
        val last = if (resumable) compose.onNodeWithTag("resumeGame").fetchSemanticsNode().boundsInRoot else newGame
        assertNear("$label wordmark left edge", newGame.left, logo.left)
        assertNear("$label wordmark right edge", last.right, logo.right)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(app.resources, menuArtworkResources(themeId).wordmark, options)
        assertNear("$label wordmark proportions", logo.width * options.outHeight / options.outWidth, logo.height)
        assertTrue("$label wordmark overlaps the action row", logo.bottom < newGame.top)
    }

    private fun capture(directory: File, name: String): Bitmap =
        compose.onRoot().captureToImage().asAndroidBitmap().also { save(it, directory, name) }

    private fun evidenceDirectory(): File =
        File(app.cacheDir, "ticket-5").apply { check(isDirectory || mkdirs()) }

    private fun save(bitmap: Bitmap, directory: File, name: String) {
        File(directory, "$name.png").outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Capture failed: $name" }
        }
    }

    private fun Bitmap.sampleSignature(): Long {
        var signature = 0L
        for (y in 1..16) for (x in 1..16) {
            signature = 31 * signature + getPixel(x * width / 17, y * height / 17)
        }
        return signature
    }

    private fun snakeInkBounds(pitchY: Int): Rect {
        val bitmap = compose.onNodeWithTag("snakeBoard").captureToImage().asAndroidBitmap()
        assertEquals(60 * BoardGeometry.WIDTH, bitmap.width)
        assertEquals(pitchY * BoardGeometry.HEIGHT, bitmap.height)
        return bitmap.inkBounds()
    }

    private fun Bitmap.inkBounds(): Rect {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        val bounds = Rect()
        for (y in 0 until height) for (x in 0 until width) {
            if (pixels[y * width + x].hasVisibleInk()) bounds.union(x, y, x + 1, y + 1)
        }
        assertTrue("No snake ink is visible", !bounds.isEmpty)
        return bounds
    }

    private fun Int.hasVisibleInk(): Boolean = this and 0x00fcfcfc != 0

    private fun assertNear(label: String, expected: Float, actual: Float) {
        assertTrue("$label expected $expected ± 1 px, was $actual", abs(expected - actual) <= 1f)
    }
}
