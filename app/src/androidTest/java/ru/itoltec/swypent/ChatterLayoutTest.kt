package ru.itoltec.swypent

import android.app.Application
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.SnakeVoice
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameViewModel

class ChatterLayoutTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val start = GameState(listOf(Cell(4, 3), Cell(3, 3), Cell(2, 3)), food = Food(Cell(5, 3), Fruit.APPLE))
    private val silent = object : SnakeVoice {
        override fun prepare(language: String) = Unit
        override fun speak(text: String, pitch: Float, rate: Float) = Unit
        override fun stop() = Unit
        override fun release() = Unit
    }

    private fun createModel() = GameViewModel(app, start, { 0L }, false,
        snakeVoice = { silent }, animationsEnabled = { false })

    @Test fun oneCheckboxPersistsAcrossModels() {
        val model = createModel()
        model.navigation.settings()
        show(model, 320, 640, 2f)
        val checkbox = compose.onNodeWithTag("chatter").performScrollTo().assertIsOff()
        compose.onNodeWithTag("chatter_TEXT").assertDoesNotExist()
        checkbox.performClick().assertIsOn()
        compose.runOnIdle { assertTrue(createModel().chatter.enabled) }
        checkbox.performClick().assertIsOff()
        compose.runOnIdle { assertFalse(createModel().chatter.enabled) }
    }

    @Test fun largeTypeLeavesThePlayfieldAndTheScoreUnchanged() = checkLayout(320, 540, 2f)
    @Test fun ordinarySpeechNeverMovesThePlayfield() = checkLayout(393, 810, 1f)

    @Test fun theRecordFormHasNoExtraTextAndCanStillBeSaved() {
        val model = createModel()
        model.options.setChatter(true)
        show(model, 320, 640, 2f)
        compose.runOnIdle { repeat(8) { model.input.tap() } }
        val page = compose.onNodeWithTag("recordPage")
        compose.onNodeWithTag("recordRemark").assertDoesNotExist()
        page.performScrollToNode(hasTestTag("recordName"))
        compose.onNodeWithTag("recordName").assertIsDisplayed()
        page.performScrollToNode(hasTestTag("saveRecord"))
        compose.onNodeWithTag("saveRecord").assertIsDisplayed().performClick()
        page.assertDoesNotExist()
    }

    private fun show(model: GameViewModel, width: Int, height: Int, scale: Float) {
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then
                DeviceConfigurationOverride.FontScale(scale)) { SwypentApp(model) {} }
        }
    }

    private fun checkLayout(width: Int, height: Int, scale: Float) {
        val model = createModel()
        show(model, width, height, scale)
        val before = bounds("gameArea")
        val score = bounds("score")
        compose.runOnIdle {
            model.options.setChatter(true)
            model.input.tap()
        }
        compose.onNodeWithTag("chatterCaption").assertDoesNotExist()
        assertEquals(before, bounds("gameArea"))
        assertEquals(score.top, bounds("score").top)
        assertEquals(score.bottom, bounds("score").bottom)
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot
}
