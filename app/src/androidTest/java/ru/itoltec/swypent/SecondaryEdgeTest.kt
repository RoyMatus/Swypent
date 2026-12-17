package ru.itoltec.swypent

import android.graphics.Bitmap
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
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
        if (bounds != root) return "artwork $bounds, window $root"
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
        return if (!controls.isEmpty && controls.left >= bars.left && controls.top >= bars.top &&
            controls.right <= root.right - bars.right && controls.bottom <= root.bottom - bars.bottom
        ) null else "unsafe controls $controls, insets $bars"
    }

    private fun captureIfRequested(label: String) {
        if (InstrumentationRegistry.getArguments().getString("captureEdges") != "true") return
        val directory = File(compose.activity.cacheDir, "ticket-108").apply { check(isDirectory || mkdirs()) }
        val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try {
            File(directory, "$label.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }
}
