package ru.itoltec.swypent

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel
import java.util.Locale

class LanguageSwitchTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun menuSwitchesImmediatelyAndRestoresWithoutChangingGameOrDeviceLanguage() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val deviceLocale = Locale.getDefault()
        val record = GameResult("prior", 10, "Дима", 450, 8, 2, 3000)
        ResultStore(requireNotNull(GameStorage.testPreferences)).write(listOf(record))
        fun reopen() = GameViewModel(app, null, { 1000L }, false)
        var model by mutableStateOf(reopen())
        model.options.chooseStartingLevel(5)
        model.newGame()
        model.pause()
        val paused = requireNotNull(model.game)
        compose.setContent { key(model) { SwypentApp(model) {} } }

        compose.onNodeWithText("Продолжить").assertIsDisplayed()
        val version = compose.onNodeWithTag("versionCheck").fetchSemanticsNode().boundsInRoot
        val english = compose.onNodeWithText("EN").assertIsDisplayed()
        val bounds = english.fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.left > version.right)
        assertEquals(version.bottom, bounds.bottom, 1f)
        english.performClick()
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.onNodeWithText("Продолжить").assertDoesNotExist()
        compose.onNodeWithText("RU").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(deviceLocale, Locale.getDefault())
            assertEquals(paused, model.game)
            model = reopen()
        }
        compose.onNodeWithText("New game").assertIsDisplayed()
        compose.onNodeWithText("Continue").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(5, model.startingLevel)
            assertEquals(paused, model.game)
            assertEquals(listOf(record), model.results)
        }
        compose.onNodeWithText("RU").performClick()
        compose.onNodeWithText("Новая игра").assertIsDisplayed()
        compose.runOnIdle { model = reopen() }
        compose.onNodeWithText("EN").assertIsDisplayed()
        compose.onNodeWithText("Продолжить").assertIsDisplayed()
    }

    @Test fun englishIsUsedBySecondaryScreensDialogsAndGameplayAccessibility() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val anonymous = GameResult("unnamed", 20, "", 800, 2, 1, 2000)
        val named = anonymous.copy(id = "named", dateMillis = 10, name = "Игрок", score = 400)
        ResultStore(requireNotNull(GameStorage.testPreferences)).write(listOf(anonymous, named))
        val model = GameViewModel(app, null, { 1000L }, false)
        compose.setContent { SwypentApp(model) {} }
        compose.onNodeWithText("EN").performTouchInput { click() }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("GAMEPLAY").assertIsDisplayed()
        compose.onNodeWithTag("resetStatistics").performScrollTo().performClick()
        compose.onNodeWithText("Reset statistics?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Reset statistics?").assertDoesNotExist()
        // The test host forwards focus through the settings listener only while this page is mounted.
        compose.waitUntil(5_000) { compose.runOnUiThread { compose.activity.hasWindowFocus() } }
        compose.onNodeWithTag("settingsBack").performScrollTo().performClick()

        compose.onNodeWithText("How to play").performClick()
        compose.onNodeWithText("Swipe").assertIsDisplayed()
        compose.runOnIdle { model.navigation.back() }
        compose.onNodeWithText("Results").performClick()
        compose.onNodeWithText("ALL RECORDS").assertIsDisplayed()
        compose.onNodeWithText("Player", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Игрок", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle { model.navigation.back() }
        compose.onNodeWithText("Contacts").performClick()
        compose.onNodeWithTag("contactsPage").performScrollToNode(hasTestTag("privacy"))
        compose.onNodeWithText("Privacy").performClick()
        compose.onNodeWithText("Swypent privacy policy").assertIsDisplayed()
        compose.runOnIdle { model.navigation.back() }
        compose.onNodeWithTag("contactsPage").performScrollToNode(hasTestTag("legal"))
        compose.onNodeWithText("Licenses and rights").performClick()
        compose.onNodeWithText("Swypent menu theme").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { model.navigation.menu() }

        compose.onNodeWithText("New game").performClick()
        compose.runOnIdle { assertEquals(GameScreen.PLAYING, model.screen) }
        compose.onNodeWithTag("score").assertContentDescriptionEquals("Score 0")
        val actions = compose.onNodeWithTag("gameArea").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Up", "Down", "Left", "Right", "Step", "Pause"), actions.map { it.label })
    }

    @Test fun languageButtonFitsBesideExitOnCompactPortraitAtLargeFontScale() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val model = GameViewModel(app, null, { 1000L }, false)
        model.options.setPalette("github_light")
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.size(320.dp, 480.dp)) { SwypentApp(model) {} }
            }
        }
        for (code in listOf("EN", "RU")) {
            val language = compose.onNodeWithText(code).assertIsDisplayed()
            val exit = compose.onNodeWithTag("exitGame").fetchSemanticsNode().boundsInRoot
            val bounds = language.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.left >= exit.right || bounds.top >= exit.bottom)
            language.performTouchInput { click() }
        }
        compose.onNodeWithText("Выход").assertIsDisplayed()
    }
}
