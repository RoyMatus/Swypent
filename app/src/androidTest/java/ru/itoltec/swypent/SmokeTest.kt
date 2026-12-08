package ru.itoltec.swypent

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Basic launch, game, pause and resume path used by focused CI and release regression. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun launchGamePauseAndContinue() {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            ViewModelProvider(compose.activity)[GameViewModel::class.java].navigation.finishLaunchIntro()
        }
        awaitDisplay("newGame")
        activateMenuAction("newGame")
        awaitDisplay("snakeBoard")
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
            val model = ViewModelProvider(compose.activity)[GameViewModel::class.java]
            assertEquals(GameScreen.MENU, model.screen)
        }
        awaitDisplay("mainMenu")
        awaitDisplay("resumeGame")
        activateMenuAction("resumeGame")
        awaitDisplay("snakeBoard")
    }

    private fun activateMenuAction(tag: String) {
        // Wait for the active window and invoke the same menu action without a synthetic tap.
        compose.waitUntil(5_000) { compose.runOnUiThread { compose.activity.hasWindowFocus() } }
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick) { click ->
            assertTrue("The $tag action was rejected", click())
            val model = ViewModelProvider(compose.activity)[GameViewModel::class.java]
            assertEquals(GameScreen.PLAYING, model.screen)
        }
    }

    private fun awaitDisplay(tag: String) {
        val node = compose.onNodeWithTag(tag)
        compose.waitUntil(5_000) {
            compose.mainClock.advanceTimeByFrame()
            node.isDisplayed()
        }
    }
}
