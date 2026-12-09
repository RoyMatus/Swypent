package ru.itoltec.swypent

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.width
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.ui.theme.SwypentTheme
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameSession
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.game.decodeSession
import ru.itoltec.swypent.game.encodeSession
import ru.itoltec.swypent.screens.settings.SettingsScreen
import ru.itoltec.swypent.session.GameViewModel

class StartingLevelTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test fun selectionIsAccessibleAtLargeFontAndOnlyAffectsNewGames() {
        val model = GameViewModel(app, null, { 1000L }, false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                SwypentTheme(darkTheme = true, dynamicColor = false) {
                    Box(Modifier.width(320.dp).fillMaxHeight()) { SettingsScreen(model) }
                }
            }
        }
        val slider = compose.onNodeWithTag("startingLevel").performScrollTo().assertIsDisplayed()
        val description = compose.onNodeWithText("Чем выше начальный уровень", substring = true)
        val layouts = mutableListOf<TextLayoutResult>()
        description.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("Starting-level description must wrap without truncation", layouts.single().hasVisualOverflow)
        assertTrue("Description overlaps the slider", description.fetchSemanticsNode().boundsInRoot.bottom <=
            slider.fetchSemanticsNode().boundsInRoot.top)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
        compose.runOnIdle {
            assertEquals(5, model.startingLevel)
            model.newGame()
            assertEquals(5, model.game!!.level)
            assertEquals(0, model.game!!.eaten)
            model.pause()
            model.options.chooseStartingLevel(15)
            model.resume()
            assertEquals(5, model.game!!.startingLevel)
            model.pause()
            val restored = GameViewModel(app, null, { 1000L }, false)
            assertEquals(15, restored.startingLevel)
            assertEquals(5, restored.game!!.level)
            assertEquals(5, restored.game!!.startingLevel)
            restored.newGame()
            assertEquals(15, restored.game!!.level)
            restored.pause()
        }
    }

    @Test fun quickStartMarathonAndLegacyResultsKeepIndependentRecords() {
        val preferences = requireNotNull(GameStorage.testPreferences)
        val store = ResultStore(preferences)
        val legacy = GameResult("legacy", 1, "Игрок", 9000, 10, 2, 1000, rulesVersion = GameRules.PREVIOUS_VERSION)
        val quick = legacy.copy(id = "quick", dateMillis = 2, score = 7000,
            rulesVersion = GameRules.VERSION, startingLevel = 5)
        val marathon = quick.copy(id = "marathon", dateMillis = 3, score = 400, startingLevel = 1)
        store.write(listOf(marathon, quick, legacy))
        val model = GameViewModel(app, null, { 1000L }, false)
        assertEquals(listOf(legacy, quick, marathon), model.recordResults)
        assertEquals(400L, model.statistics.bestFor(GameEngine().newGame(1)))
        assertEquals(7000L, model.statistics.bestFor(GameEngine().newGame(15)))
        assertEquals(9000L, model.legacyRecord)
    }

    @Test fun sessionsRetainStartAndLegacyRules() {
        val state = GameEngine().newGame(startingLevel = 5).copy(eaten = 49)
        val session = GameSession("start-five", state, 100, state.stepMillis, 0)
        val encoded = encodeSession(session)
        assertEquals(session, decodeSession(encoded))
        val legacy = session.copy(state = state.copy(rulesVersion = GameRules.PREVIOUS_VERSION),
            remainingMillis = 300)
        val restored = requireNotNull(decodeSession(encodeSession(legacy)))
        assertEquals(legacy, restored)
        assertEquals(5, restored.state.level)
        assertEquals(399L, restored.state.stepMillis)
        assertEquals(1L, restored.state.fruitsUntilNextLevel)
        assertEquals(null, decodeSession(JSONObject(encoded).put("version", 7).toString()))
        for (invalid in listOf(0, 16)) {
            assertEquals(null, decodeSession(JSONObject(encoded).put("start", invalid).toString()))
        }
    }
}
