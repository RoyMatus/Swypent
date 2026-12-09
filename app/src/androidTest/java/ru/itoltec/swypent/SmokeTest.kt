package ru.itoltec.swypent

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

/** Basic launch, game, pause and resume path used by focused CI and release regression. */
@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val modelFixture: ExternalResource = object : ExternalResource() {
        private val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        private val install = ActivityLifecycleCallback { activity, stage ->
            if (activity is MainActivity && stage == Stage.PRE_ON_CREATE) {
                // Populate the Activity's own store before its lazy game model is created.
                val factory = viewModelFactory {
                    initializer {
                        GameViewModel(activity.application, initialState = null, clock = { 0L },
                            autoTick = false, showLaunchIntro = true)
                    }
                }
                ViewModelProvider(activity.viewModelStore, factory)[GameViewModel::class.java]
            }
        }

        override fun before() { monitor.addLifecycleCallback(install) }
        override fun after() { monitor.removeLifecycleCallback(install) }
    }
    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun launchGamePauseAndContinue() {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread {
            val model = gameModel()
            assertFalse("Smoke requires the Activity's controlled game model", model.autoTick)
            model.navigation.finishLaunchIntro()
        }
        awaitDisplay("newGame")
        activateMenuAction("newGame")
        awaitDisplay("snakeBoard")
        compose.runOnUiThread {
            val model = gameModel()
            assertEquals(GameScreen.PLAYING, model.screen)
            compose.activity.onBackPressedDispatcher.onBackPressed()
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
            assertEquals(GameScreen.PLAYING, gameModel().screen)
        }
    }

    private fun gameModel() = ViewModelProvider(compose.activity)[GameViewModel::class.java]

    private fun awaitDisplay(tag: String) {
        val node = compose.onNodeWithTag(tag)
        compose.waitUntil(5_000) {
            compose.mainClock.advanceTimeByFrame()
            node.isDisplayed()
        }
    }
}
