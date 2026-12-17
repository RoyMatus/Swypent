package ru.itoltec.swypent

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class SecondaryEdgeTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun artworkReachesEveryEdgeWhileControlsStaySafe() {
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[GameViewModel::class.java] }
        compose.runOnIdle {
            model.navigation.finishLaunchIntro()
            model.newGame()
            repeat(maxOf(BoardGeometry.WIDTH, BoardGeometry.HEIGHT)) { model.input.tap() }
            if (model.screen == GameScreen.COLLISION) model.navigation.back()
            if (model.screen == GameScreen.RECORD) model.navigation.back()
            check(model.screen == GameScreen.GAME_OVER)
        }
        val failures = mutableListOf<String>()
        val requested = listOf(GameScreen.GAME_OVER, GameScreen.SETTINGS, GameScreen.HELP, GameScreen.CONTACTS)
        val pages = requested + listOf(GameScreen.LEGAL, GameScreen.PRIVACY, GameScreen.RESULTS)
        for (page in pages) {
            compose.runOnIdle {
                when (page) {
                    GameScreen.SETTINGS -> model.navigation.settings()
                    GameScreen.HELP -> model.navigation.help()
                    GameScreen.CONTACTS -> model.navigation.contacts()
                    GameScreen.LEGAL -> model.navigation.legal()
                    GameScreen.PRIVACY -> model.navigation.privacy()
                    GameScreen.RESULTS -> model.navigation.showResults()
                    else -> check(model.screen == page)
                }
            }
            for (palette in GamePalettes.all) {
                compose.runOnIdle { model.options.setPalette(palette.id) }
                compose.waitForIdle()
                val label = "$page-${palette.id}"
                if (page in requested) captureIfRequested(label)
                checkBounds(page)?.let { failures += "$label $it" }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun checkBounds(page: GameScreen): String? {
        val root = compose.onRoot().fetchSemanticsNode().boundsInWindow
        val window = compose.runOnIdle { compose.activity.window.decorView.run { width to height } }
        if (root.width != window.first.toFloat() || root.height != window.second.toFloat()) {
            return "root $root, window $window"
        }
        val art = when (page) {
            GameScreen.GAME_OVER, GameScreen.RESULTS -> "resultsPageArtwork"
            else -> "secondaryArtwork"
        }
        val bounds = compose.onAllNodes(hasTestTag(art)).fetchSemanticsNodes().singleOrNull()?.boundsInWindow
        return if (bounds == root) checkControls(page, root) else "artwork $bounds, window $root"
    }

    private fun checkControls(page: GameScreen, root: Rect): String? {
        val target = when (page) {
            GameScreen.GAME_OVER, GameScreen.RESULTS -> "resultsPage"
            GameScreen.LEGAL -> "legalPage"
            GameScreen.PRIVACY -> "privacyPage"
            GameScreen.CONTACTS -> "contactsPage"
            else -> "settingsBack"
        }
        val controls = compose.onNodeWithTag(target).fetchSemanticsNode().boundsInWindow
        val bars = compose.runOnIdle {
            checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        }
        val horizontal = controls.left >= bars.left && controls.right <= root.right - bars.right
        val vertical = controls.top >= bars.top && controls.bottom <= root.bottom - bars.bottom
        return if (!controls.isEmpty && horizontal && vertical) null else "unsafe controls $controls, insets $bars"
    }

    private fun captureIfRequested(label: String) {
        if (InstrumentationRegistry.getArguments().getString("captureEdges") != "true") return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) error("Screenshot export needs PixelCopy on API 26+")
        captureEdges(label)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun captureEdges(label: String) {
        val directory = File(compose.activity.cacheDir, "ticket-108").apply { check(isDirectory || mkdirs()) }
        // Compose waits for a new frame and reads the app window with PixelCopy. The display
        // compositor can still show the preceding page, so check the interior before saving bars.
        val expected = compose.onRoot().captureToImage().asAndroidBitmap()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            compose.waitUntil(5_000) {
                val frame = automation.takeScreenshot() ?: return@waitUntil false
                try {
                    if (!frame.matchesWindow(expected)) return@waitUntil false
                    File(directory, "$label.png").outputStream().use {
                        check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                    true
                } finally {
                    frame.recycle()
                }
            }
        } finally {
            expected.recycle()
        }
    }

    private fun Bitmap.matchesWindow(expected: Bitmap): Boolean {
        if (width != expected.width || height != expected.height) return false
        // Sample away from system icons. Allow minor color conversion and animated controls.
        var matches = 0
        for (row in 1..10) for (column in 1..10) {
            val x = width * column / 11
            val y = height * row / 11
            val actual = getPixel(x, y)
            val reference = expected.getPixel(x, y)
            if (abs(Color.red(actual) - Color.red(reference)) <= 4 &&
                abs(Color.green(actual) - Color.green(reference)) <= 4 &&
                abs(Color.blue(actual) - Color.blue(reference)) <= 4
            ) matches++
        }
        return matches >= 90
    }
}
