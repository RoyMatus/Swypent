package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import java.io.File
import java.io.Writer
import kotlin.math.abs
import kotlin.math.roundToInt
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.background.deleteBackgroundCopy
import ru.itoltec.swypent.board.CollisionImpactKind
import ru.itoltec.swypent.board.CollisionImpactPose
import ru.itoltec.swypent.board.ImpactAtlases
import ru.itoltec.swypent.board.ImpactPoint
import ru.itoltec.swypent.board.SnakeBoard
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.menu.LocalMenuSkyAnimations
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

/** Captures the real losing step with the authored board fixtures and a controlled monotonic clock. */
@SdkSuppress(minSdkVersion = 26)
class ImpactArtworkTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private var now = 1_000L
    private var model by mutableStateOf<GameViewModel?>(null)

    @Test fun allAtlasClipsUseDistinctResourcesAndExactFrameBoundaries() {
        val atlases = ImpactAtlases.load(app.resources)
        val resources = mutableSetOf<Int>()
        for (palette in GamePalettes.all) for (kind in CollisionImpactKind.entries) {
            val label = "impact_${palette.id}_${kind.id}"
            val clip = atlases.clip(palette.id, kind.id)
            assertEquals(label, app.resources.getResourceEntryName(clip.drawableRes))
            assertTrue("$label shares another clip's resource", resources.add(clip.drawableRes))
            assertEquals(label, 840, clip.durationMs)
            val frames = (0L until 840L step 40L).map { checkNotNull(clip.frameAt(it)) }
            assertEquals("$label source rectangles", 21, frames.toSet().size)
            for (elapsed in 0L until 840L) {
                val expectedIndex = (elapsed / 40L).toInt()
                assertEquals("$label sample at $elapsed ms", expectedIndex, clip.sampleIndex(elapsed))
                assertEquals("$label frame at $elapsed ms", frames[expectedIndex], clip.frameAt(elapsed))
            }
            assertNull(label, clip.frameAt(-1L))
            assertNull(label, clip.frameAt(840L))
            assertNull(label, clip.frameAt(841L))
        }
        assertEquals(24, resources.size)
    }

    @Test fun bothImpactsRenderInEveryPalette() {
        val rightward = fixtures().filter { it.heading == Direction.RIGHT }
        assertEquals(CollisionImpactKind.entries.toSet(), rightward.map { it.kind }.toSet())
        assertEquals(12, GamePalettes.all.map { it.id }.toSet().size)
        showApp()
        evidenceFile("all-palettes.jsonl").bufferedWriter().use { metadata ->
            for (palette in GamePalettes.all) for (fixture in rightward) {
                captureImpact(palette.id, fixture, listOf(0L, 80L, 200L, 400L), metadata)
            }
        }
    }

    @Test fun impactsOnRectangularPhotoBoardFollowTheFixtureDirections() {
        val fixtures = fixtures()
        assertEquals(8, fixtures.map { it.kind to it.heading }.toSet().size)
        val file = sourcePhoto()
        val palette = "nord"
        showApp(compact = true)
        try {
            val first = openBoard(palette, fixtures.first().state)
            val before = captureBoard()
            try {
                compose.waitUntil(5_000) { !first.background.busy }
                compose.runOnIdle { first.background.choose(app.contentResolver, Uri.fromFile(file)) }
                compose.waitUntil(5_000) { !first.background.busy && first.background.draft != null }
                compose.runOnIdle { first.background.save() }
                compose.waitUntil(5_000) { !first.background.busy && first.background.image != null }
                compose.runOnIdle { assertTrue(first.background.enabled) }
                val withPhoto = captureBoard()
                try {
                    assertFalse("The photo must appear in real board pixels", withPhoto.sameAs(before))
                } finally {
                    withPhoto.recycle()
                }
            } finally {
                before.recycle()
            }
            evidenceFile("photo-directions.jsonl").bufferedWriter().use { metadata ->
                fixtures.forEach { captureImpact(palette, it, listOf(80L), metadata, photo = true) }
                val corner = Fixture(CollisionImpactKind.WALL, Direction.RIGHT,
                    GameState(listOf(Cell(11, 0), Cell(11, 1), Cell(10, 1)), direction = Direction.UP,
                        turns = listOf(Direction.RIGHT), food = Food(Cell(2, 1), Fruit.APPLE)), Cell(12, 0), null)
                captureImpact(palette, corner, listOf(0L, 80L, 200L, 400L), metadata, photo = true,
                    qualifier = "buffered-corner")
                val rightSelf = fixtures.single { it.kind == CollisionImpactKind.SELF && it.heading == Direction.RIGHT }
                val elbowBody = rightSelf.state.body.dropLast(2) + listOf(Cell(8, 9), Cell(8, 8))
                // The authored rear-left elbow extends 49 source pixels toward the incoming head.
                val elbow = rightSelf.copy(state = rightSelf.state.copy(body = elbowBody),
                    contactForward = 1f - 49f / 128f + .025f)
                captureImpact(palette, elbow, listOf(80L, 200L, 400L), metadata, photo = true, qualifier = "elbow")
            }
        } finally {
            file.delete()
            compose.runOnIdle {
                model?.background?.cancel()
                model?.background?.image?.file?.let(::deleteBackgroundCopy)
            }
        }
    }

    @Test fun wallArtIsClippedByEveryBoardEdge() {
        val fixtures = fixtures().filter { it.kind == CollisionImpactKind.WALL }
        var fixture by mutableStateOf(fixtures.first())
        val contactMillis = 200L
        var elapsedMillis by mutableStateOf(contactMillis)
        val palette = GamePalettes.find("nord")
        val guard = 8
        val width = BoardGeometry.WIDTH * 30
        val height = BoardGeometry.HEIGHT * 40
        compose.setContent {
            val density = LocalDensity.current
            val wall = fixture
            val short = wall.state.copy(body = listOf(wall.state.body.first()))
            val after = GameEngine().step(short)
            val impact = checkNotNull(CollisionImpactPose.fromStep(short, after))
            Box(Modifier.background(Color.Magenta).testTag("impactGuard").padding(with(density) { guard.toDp() })) {
                Box(Modifier.size(with(density) { width.toDp() }, with(density) { height.toDp() })) {
                    SnakeBoard(after, palette, impact = impact, impactElapsedMs = elapsedMillis)
                }
            }
        }
        for (wall in fixtures) for (elapsed in listOf(contactMillis, 280L)) {
            compose.runOnIdle {
                fixture = wall
                elapsedMillis = elapsed
            }
            val image = compose.onNodeWithTag("impactGuard").captureToImage().asAndroidBitmap()
            try {
                assertEquals(width + 2 * guard, image.width)
                assertEquals(height + 2 * guard, image.height)
                val pixels = IntArray(image.width * image.height)
                image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
                val leaked = pixels.indices.any { index ->
                    val x = index % image.width
                    val y = index / image.width
                    (x !in guard until guard + width || y !in guard until guard + height) &&
                        pixels[index] != AndroidColor.MAGENTA
                }
                assertFalse("${wall.heading} leaked art beyond the playable board at $elapsed ms", leaked)
                if (elapsed == contactMillis) assertAuthoredWallPixels(wall, image, guard, width, height)
            } finally {
                image.recycle()
            }
        }
    }

    private fun assertAuthoredWallPixels(wall: Fixture, image: Bitmap, guard: Int, width: Int, height: Int) {
        val clip = ImpactAtlases.load(app.resources).clip("nord", "wall")
        val frame = checkNotNull(clip.frameAt(200L))
        val sheet = checkNotNull(BitmapFactory.decodeResource(app.resources, clip.drawableRes))
        val tile = Bitmap.createBitmap(sheet, frame.srcX, frame.srcY, frame.width, frame.height)
        val expected = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            expected.eraseColor(AndroidColor.MAGENTA)
            val pitchX = width.toFloat() / BoardGeometry.WIDTH
            val pitchY = height.toFloat() / BoardGeometry.HEIGHT
            val head = wall.state.body.first()
            val x = head.x + .5f
            val y = head.y + .5f
            val (dx, dy) = wall.heading.let { it.dx to it.dy }
            val forward = clip.widthCells / frame.width
            val across = clip.heightCells / frame.height
            // Affine map from the independent source tile to the known fixture wall face.
            val map = Matrix().apply {
                setValues(floatArrayOf(
                    dx * forward * pitchX, -dy * across * pitchX,
                    (x + dx * (.5f + clip.leftCells) - dy * clip.topCells) * pitchX,
                    dy * forward * pitchY, dx * across * pitchY,
                    (y + dy * (.5f + clip.leftCells) + dx * clip.topCells) * pitchY,
                    0f, 0f, 1f,
                ))
            }
            Canvas(expected).drawBitmap(tile, map, Paint(Paint.FILTER_BITMAP_FLAG))
            val reference = IntArray(width * height)
            val actual = IntArray(reference.size)
            expected.getPixels(reference, 0, width, 0, 0, width, height)
            image.getPixels(actual, 0, width, guard, guard, width, height)
            val candidates = reference.indices.filter { index ->
                val localX = (index % width + .5f) / pitchX - x
                val localY = (index / width + .5f) / pitchY - y
                // Beyond the head's maximum transverse extent, only the effect can contribute.
                abs(-dy * localX + dx * localY) > .9f && colorDistance(reference[index], AndroidColor.MAGENTA) > 24
            }
            assertTrue("${wall.heading} lacks isolated authored effect pixels", candidates.size > 4)
            val matches = candidates.count { colorDistance(reference[it], actual[it]) <= 16 }
            assertTrue("${wall.heading} matched only $matches of ${candidates.size} source pixels",
                matches * 4 >= candidates.size * 3)
        } finally {
            expected.recycle()
            tile.recycle()
            sheet.recycle()
        }
    }

    private fun colorDistance(a: Int, b: Int): Int = maxOf(
        abs(AndroidColor.red(a) - AndroidColor.red(b)),
        abs(AndroidColor.green(a) - AndroidColor.green(b)),
        abs(AndroidColor.blue(a) - AndroidColor.blue(b)),
    )

    private fun showApp(compact: Boolean = false) {
        compose.setContent {
            val frame = if (compact) Modifier.size(320.dp, 495.dp) else Modifier.fillMaxSize()
            SwypentTheme(darkTheme = true, dynamicColor = false) {
                CompositionLocalProvider(LocalMenuSkyAnimations provides false) {
                    Box(frame) { model?.let { current -> key(current) { SwypentApp(current) {} } } }
                }
            }
        }
    }

    private fun openBoard(palette: String, state: GameState): GameViewModel = compose.runOnIdle {
        now = 1_000L
        GameViewModel(app, state, { now }, autoTick = false, animationsEnabled = { true }).also {
            it.options.setPalette(palette)
            model = it
        }
    }

    private fun captureImpact(
        palette: String,
        fixture: Fixture,
        samples: List<Long>,
        metadata: Writer,
        photo: Boolean = false,
        qualifier: String = "fixture",
    ) {
        val name = listOf(palette, fixture.kind.id, fixture.heading.name.lowercase(),
            if (photo) "photo" else "field", qualifier).joinToString("-")
        val current = openBoard(palette, fixture.state)
        if (photo) compose.waitUntil(5_000) { !current.background.busy && current.background.image != null }
        val baseline = captureBoard()
        try {
            val impact = compose.runOnIdle {
                current.input.tap()
                assertEquals(name, GameScreen.COLLISION, current.screen)
                assertEquals(name, fixture.state.body, current.game?.body)
                assertEquals(name, fixture.state.score, current.game?.score)
                assertEquals(name, 0L, current.collisionElapsedMs)
                checkNotNull(current.collisionImpact).also { assertContact(fixture, it) }
            }
            val field = compose.onNodeWithTag("gameArea")
            assertNull("$name still advertises inputs while frozen",
                field.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions))
            for (elapsed in samples) {
                advance(current, elapsed)
                val image = captureBoard()
                try {
                    if (elapsed == 80L) assertVisibleAtContact(name, baseline, image, impact.anchor)
                    val file = "$name-${elapsed}ms.png"
                    evidenceFile(file).outputStream().use { output ->
                        check(image.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Capture failed: $file" }
                    }
                    val sample = fixture.sampleMetadata(name, file, impact.anchor, elapsed, image, photo)
                    metadata.appendLine(sample.toString())
                } finally {
                    image.recycle()
                }
            }
            advance(current, 839L)
            field.assertIsDisplayed()
            compose.runOnIdle {
                now = 1_840L
                current.simulation.advanceFrame(now)
                assertEquals(name, GameScreen.GAME_OVER, current.screen)
                assertNull(name, current.collisionImpact)
                assertEquals(name, 1, current.results.count { it.id == current.currentResultId })
            }
            field.assertDoesNotExist()
            compose.onNodeWithTag("resultsPage").assertIsDisplayed()
            val completion = JSONObject().put("case", name).put("elapsedMs", 840).put("screen", "GAME_OVER")
            metadata.appendLine(completion.toString())
        } finally {
            baseline.recycle()
        }
    }

    private fun advance(current: GameViewModel, elapsed: Long) = compose.runOnIdle {
        now = 1_000L + elapsed
        current.simulation.advanceFrame(now)
        assertEquals(GameScreen.COLLISION, current.screen)
        assertEquals(elapsed, current.collisionElapsedMs)
    }

    private fun assertContact(fixture: Fixture, impact: CollisionImpactPose) {
        assertEquals(fixture.kind, impact.kind)
        assertEquals(fixture.heading, impact.heading)
        assertEquals(fixture.hitIndex, impact.struckIndex)
        assertEquals(fixture.target, fixture.state.body.first().move(impact.heading))
        val head = fixture.state.body.first()
        assertEquals(head.x + .5f + fixture.heading.dx * fixture.contactForward, impact.anchor.x, .0001f)
        assertEquals(head.y + .5f + fixture.heading.dy * fixture.contactForward, impact.anchor.y, .0001f)
    }

    private fun assertVisibleAtContact(name: String, before: Bitmap, after: Bitmap, anchor: ImpactPoint) {
        assertEquals("$name field width", before.width, after.width)
        assertEquals("$name field height", before.height, after.height)
        val pitchX = after.width.toFloat() / BoardGeometry.WIDTH
        val pitchY = after.height.toFloat() / BoardGeometry.HEIGHT
        val left = ((anchor.x - 1f) * pitchX).roundToInt().coerceAtLeast(0)
        val right = ((anchor.x + 1f) * pitchX).roundToInt().coerceAtMost(after.width)
        val top = ((anchor.y - 1f) * pitchY).roundToInt().coerceAtLeast(0)
        val bottom = ((anchor.y + 1f) * pitchY).roundToInt().coerceAtMost(after.height)
        val width = right - left
        val height = bottom - top
        val withoutImpact = IntArray(width * height)
        val withImpact = IntArray(width * height)
        before.getPixels(withoutImpact, 0, width, left, top, width, height)
        after.getPixels(withImpact, 0, width, left, top, width, height)
        val changes = withoutImpact.indices.count { withoutImpact[it] != withImpact[it] }
        assertTrue("$name changed only $changes pixels around the measured contact", changes > 12)
        // A remote point avoids the snake, effects and the food in each authored fixture.
        val x = (1.5f * pitchX).roundToInt()
        val y = (2.5f * pitchY).roundToInt()
        assertEquals("$name modified a remote field pixel", before.getPixel(x, y), after.getPixel(x, y))
    }

    private fun Fixture.sampleMetadata(
        name: String,
        file: String,
        contact: ImpactPoint,
        elapsed: Long,
        image: Bitmap,
        photo: Boolean,
    ): JSONObject {
        val pitchX = image.width.toFloat() / BoardGeometry.WIDTH
        val pitchY = image.height.toFloat() / BoardGeometry.HEIGHT
        if (photo) assertTrue("$name needs unequal cell pitches", abs(pitchX - pitchY) > 1f)
        return JSONObject().put("case", name).put("file", file).put("elapsedMs", elapsed)
            .put("kind", kind.id).put("direction", heading.name)
            .put("target", JSONArray().put(target.x).put(target.y))
            .put("hitIndex", hitIndex ?: JSONObject.NULL)
            .put("contact", JSONArray().put(contact.x.toDouble()).put(contact.y.toDouble()))
            .put("boardPx", JSONArray().put(image.width).put(image.height))
            .put("pitchPx", JSONArray().put(pitchX.toDouble()).put(pitchY.toDouble())).put("photo", photo)
            .put("device", Build.MODEL).put("sdk", Build.VERSION.SDK_INT)
    }

    private fun captureBoard(): Bitmap = compose.onNodeWithTag("gameArea").captureToImage().asAndroidBitmap()

    private fun evidenceFile(name: String): File = File(File(app.cacheDir, "ticket-6").apply {
        check(isDirectory || mkdirs())
    }, name)

    private fun sourcePhoto(): File {
        val image = Bitmap.createBitmap(240, 400, Bitmap.Config.ARGB_8888)
        image.eraseColor(AndroidColor.rgb(52, 94, 128))
        return File.createTempFile("impact-photo-", ".png", app.cacheDir).also { file ->
            try {
                file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                image.recycle()
            }
        }
    }

    private fun fixtures(): List<Fixture> {
        val source = InstrumentationRegistry.getInstrumentation().context.assets.open("impact/fixtures.json")
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONArray("impacts")
        return List(source.length()) { index ->
            val entry = source.getJSONObject(index)
            val kind = CollisionImpactKind.entries.single { it.id == entry.getString("kind") }
            val direction = Direction.valueOf(entry.getString("direction"))
            val headFirst = entry.getJSONArray("headFirst")
            val body = List(headFirst.length()) { headFirst.getJSONArray(it).toCell() }
            val state = GameState(body, direction = direction, food = Food(Cell(2, 1), Fruit.APPLE))
            val hitIndex = if (entry.isNull("hitIndex")) null else entry.getInt("hitIndex")
            Fixture(kind, direction, state, entry.getJSONArray("attemptedCell").toCell(), hitIndex)
        }
    }

    private fun JSONArray.toCell() = Cell(getInt(0), getInt(1))

    private data class Fixture(
        val kind: CollisionImpactKind,
        val heading: Direction,
        val state: GameState,
        val target: Cell,
        val hitIndex: Int?,
        // The pack's self fixtures strike the 112 px wide part of a perpendicular 128 px-pitch plate.
        val contactForward: Float = if (kind == CollisionImpactKind.WALL) .5f else 1f - 56f / 128f + .025f,
    )
}
