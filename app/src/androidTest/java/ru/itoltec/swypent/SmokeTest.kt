package ru.itoltec.swypent

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Basic launch, game, pause and resume path used by focused CI and release regression. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun launchGamePauseAndContinue() {
        // The game deliberately ignores menu actions until its window is active.
        compose.waitUntil(5_000) { compose.runOnIdle { compose.activity.hasWindowFocus() } }
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[GameViewModel::class.java].navigation.finishLaunchIntro()
        }
        compose.onNodeWithTag("newGame").performClick()
        awaitBoard()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("mainMenu").assertIsDisplayed()
        compose.onNodeWithTag("resumeGame").performClick()
        awaitBoard()
    }

    private fun awaitBoard() {
        val board = compose.onNodeWithTag("snakeBoard")
        compose.waitUntil(1_000) { board.isDisplayed() }
        board.assertIsDisplayed()
    }
}
