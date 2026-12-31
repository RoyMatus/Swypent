package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.chatter.ChatterMode
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameViewModel

@SdkSuppress(minSdkVersion = 26)
class ChatterLayoutTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val start = GameState(listOf(Cell(4, 3), Cell(3, 3), Cell(2, 3)), food = Food(Cell(5, 3), Fruit.APPLE))

    @Test fun changingTheModeIsAccessibleAndPersistsAcrossModels() {
        val model = GameViewModel(app, start, { 0L }, false)
        model.navigation.settings()
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp)) then
                DeviceConfigurationOverride.FontScale(2f)) { SwypentApp(model) {} }
        }
        compose.onNodeWithTag("chatter_OFF").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("chatter_TEXT").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("chatter_VOICE").performScrollTo().assertIsDisplayed()
        capture("settings")
        compose.runOnIdle {
            assertEquals(ChatterMode.TEXT, GameViewModel(app, start, { 0L }, false).chatter.mode)
        }
    }

    @Test fun largeTypeLeavesThePlayfieldAndTheScoreClear() = checkLayout(320, 540, 2f)
    @Test fun ordinaryCaptionNeverMovesThePlayfield() = checkLayout(393, 810, 1f)

    @Test fun aConfirmedRecordHasItsOwnCaptionAndAnAccessibleNameField() {
        val model = GameViewModel(app, start, { 0L }, false, animationsEnabled = { false })
        model.options.chooseChatter(ChatterMode.TEXT)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp)) then
                DeviceConfigurationOverride.FontScale(2f)) { SwypentApp(model) {} }
        }
        compose.runOnIdle { repeat(8) { model.input.tap() } }
        val text = compose.runOnIdle { checkNotNull(model.chatter.line).text }
        val page = compose.onNodeWithTag("recordPage")
        page.performScrollToNode(hasTestTag("recordRemark"))
        compose.onNodeWithTag("recordRemark").assertTextEquals(text).assertIsDisplayed()
        capture("record")
        page.performScrollToNode(hasTestTag("recordName"))
        compose.onNodeWithTag("recordName").assertIsDisplayed()
        page.performScrollToNode(hasTestTag("saveRecord"))
        compose.onNodeWithTag("saveRecord").assertIsDisplayed().performClick()
        compose.onNodeWithTag("recordPage").assertDoesNotExist()
    }

    private fun checkLayout(width: Int, height: Int, scale: Float) {
        val model = GameViewModel(app, start, { 0L }, false)
        model.options.chooseChatter(ChatterMode.TEXT)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then
                DeviceConfigurationOverride.FontScale(scale)) { SwypentApp(model) {} }
        }
        val before = bounds("gameArea")
        compose.runOnIdle { model.input.tap() }
        val text = compose.runOnIdle { checkNotNull(model.chatter.line).text }
        compose.onNodeWithTag("chatterCaption").assertTextEquals(text).assertIsDisplayed()
        val caption = bounds("chatterCaption")
        assertTrue(caption.top >= bounds("score").bottom && caption.bottom <= before.top)
        assertEquals(before, bounds("gameArea"))
        capture("field-$width")
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithTag("chatterCaption").assertTextEquals("")
        assertEquals(before, bounds("gameArea"))
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("chatterEvidence") != "true") return
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(app.cacheDir, "chatter-$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }
}
