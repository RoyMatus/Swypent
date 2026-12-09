package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.screens.records.loadRecordScreenTheme
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

@SdkSuppress(minSdkVersion = 26)
class NewRecordImeTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val results get() = ResultStore(GameStorage.preferences(app))
    private val page get() = compose.onNodeWithTag("recordPage")

    @Test fun keyboardLeavesTheArtworkInPlaceForEveryTheme() {
        val model = showRecord()
        for (palette in GamePalettes.all) {
            compose.runOnIdle { model.options.setPalette(palette.id) }
            val before = artworkHeader()
            val artwork = artworkBounds()
            assertArtworkFillsItsPortraitFrame(palette.id, artwork.width)
            openKeyboard()
            assertEquals("${palette.id}: artwork geometry changed", artwork, artworkBounds())
            assertTrue("${palette.id}: artwork changed with the keyboard open",
                before.sameAs(artworkHeader()))
            dismissKeyboard()
            assertTrue("${palette.id}: artwork changed after dismissing the keyboard",
                before.sameAs(artworkHeader()))
        }
    }

    @Test fun nameAndScoreSurviveKeyboardDismissalOnShortPortrait() {
        val model = showRecord(compact = true)
        val before = artworkBounds()
        val field = openKeyboard()
        assertEquals("Artwork moved when the compact viewport opened the IME", before, artworkBounds())
        assertAboveKeyboard("recordName")
        field.performTextReplacement("Александра")
        dismissKeyboard()
        assertEquals("Artwork moved when the compact viewport dismissed the IME", before, artworkBounds())
        field.assertTextEquals("Александра")
        compose.runOnIdle { assertEquals(38_700L, model.latestResult?.score) }

        openKeyboard().assertTextEquals("Александра").performTextReplacement("Александра Лебедева")
        assertAboveKeyboard("recordName")
        val save = compose.onNodeWithTag("saveRecord")
        page.performScrollToNode(hasTestTag("saveRecord"))
        assertAboveKeyboard("saveRecord")
        save.performTouchInput { click() }
        compose.onNodeWithText("Итоги партии").assertIsDisplayed()
        assertEquals("Александра Лебедева" to 38_700L,
            results.read().first().let { it.name to it.score })
    }

    private fun showRecord(compact: Boolean = false): GameViewModel {
        compose.activityRule.scenario.onActivity {
            it.enableEdgeToEdge()
            @Suppress("DEPRECATION")
            it.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        val model = compose.runOnIdle {
            results.write(listOf(GameResult("previous", 1, "Предыдущий игрок", 31_200,
                eaten = 1, level = 1, durationMillis = 480)))
            val state = GameState(listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)),
                food = Food(Cell(0, 0), Fruit.APPLE), score = 38_700L)
            var time = 0L
            GameViewModel(app, state, { time }, false, animationsEnabled = { false }).also {
                time = state.stepMillis
                it.simulation.advanceFrame(time)
                assertEquals(GameScreen.RECORD, it.screen)
            }
        }
        compose.setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                val size = if (compact) Modifier.size(320.dp, 480.dp) else Modifier.fillMaxSize()
                Box(size.testTag("recordViewport")) { SwypentApp(model) {} }
            }
        }
        waitForKeyboard(visible = false)
        return model
    }

    private fun openKeyboard(): SemanticsNodeInteraction {
        page.performScrollToNode(hasTestTag("recordName"))
        return compose.onNodeWithTag("recordName").also {
            it.performTouchInput { click() }
            waitForKeyboard(visible = true)
        }
    }

    private fun dismissKeyboard() {
        pressBack()
        waitForKeyboard(visible = false)
        page.assertIsDisplayed()
    }

    private fun waitForKeyboard(visible: Boolean) {
        compose.waitUntil(5_000) {
            compose.runOnUiThread { windowInsets()?.isVisible(WindowInsetsCompat.Type.ime()) == visible }
        }
        compose.waitForIdle()
    }

    private fun assertAboveKeyboard(tag: String) {
        val controls = compose.onAllNodesWithTag(tag)
        var geometry = "not measured"
        try {
            // The platform can report the IME before the resized list finishes bringing the control into view.
            compose.waitUntil(5_000) {
                val keyboardTop = compose.runOnIdle {
                    val bottomInset = windowInsets()?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                    (compose.activity.window.decorView.height - bottomInset).takeIf { bottomInset > 0 }
                }
                val control = controls.fetchSemanticsNodes().singleOrNull()
                val bounds = control?.boundsInWindow
                geometry = "bounds=$bounds, IME top=$keyboardTop, control height=${control?.size?.height}"
                control != null && keyboardTop != null && bounds != null &&
                    bounds.bottom <= keyboardTop && bounds.height >= control.size.height - 1
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Control '$tag' must be fully visible above the IME ($geometry)", timeout)
        }
    }

    private fun artworkBounds() = compose.onNodeWithTag("recordPageArtwork")
        .fetchSemanticsNode().boundsInWindow

    private fun assertArtworkFillsItsPortraitFrame(themeId: String, artworkWidth: Float) {
        val viewport = compose.onNodeWithTag("recordViewport").fetchSemanticsNode().size
        val theme = loadRecordScreenTheme(app.resources, themeId)
        val art = app.resources.getDrawable(theme.drawables.newRecord, null)
        val aspectRatio = art.intrinsicWidth.toFloat() / art.intrinsicHeight
        val insets = compose.runOnIdle { safeDrawingInsets() }
        val safeWidth = viewport.width - insets.left - insets.right
        val safeHeight = viewport.height - insets.top - insets.bottom
        val cap = 560 * app.resources.displayMetrics.density
        val expected = minOf(safeWidth.toFloat(), safeHeight * aspectRatio, cap)
        assertEquals("$themeId must fill the safe width when the portrait artwork fits", expected, artworkWidth, 1f)
    }

    private fun artworkHeader(): Bitmap {
        val (top, height) = compose.runOnIdle {
            val top = safeDrawingInsets().top
            val height = (36 * compose.activity.resources.displayMetrics.density).roundToInt()
            top to height
        }
        val bitmap = compose.onNodeWithTag("recordViewport").captureToImage().asAndroidBitmap()
        // The entire strip sits above the live controls. Its side pixels catch newly exposed bars.
        return Bitmap.createBitmap(bitmap, 0, top, bitmap.width, height)
    }

    private fun safeDrawingInsets() = checkNotNull(windowInsets()).getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())

    private fun windowInsets() = ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
}
