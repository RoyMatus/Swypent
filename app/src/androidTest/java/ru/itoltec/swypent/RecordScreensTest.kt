package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SdkSuppress
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.screens.records.AllRecordsScreen
import ru.itoltec.swypent.screens.records.NewRecordScreen
import ru.itoltec.swypent.screens.records.RecordPart
import ru.itoltec.swypent.screens.records.loadRecordScreenTheme
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class RecordScreensTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val results get() = ResultStore(GameStorage.preferences(app))
    private var time = 0L

    @Test fun everyThemeMapsToItsOwnApprovedArtAndSurfaces() {
        val manifest = app.assets.open("swypent_records/manifest.json").bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("themes") }
        val mappedIds = mutableSetOf<Int>()
        for (palette in GamePalettes.all) {
            val theme = loadRecordScreenTheme(app.resources, palette.id)
            val item = manifest.getJSONObject(palette.id)
            assertEquals(palette.id, theme.id)
            assertResource(item.getJSONObject("art").getString("newRecord"), theme.drawables.newRecord)
            assertResource(item.getJSONObject("art").getString("allRecords"), theme.drawables.allRecords)
            mappedIds += theme.drawables.newRecord
            mappedIds += theme.drawables.allRecords
            val chrome = item.getJSONObject("chrome")
            RecordPart.entries.forEach { part ->
                assertResource(chrome.getString(part.manifestName), theme.drawables.surface(part))
            }
        }
        assertEquals(24, mappedIds.size)
        assertEquals("classic", loadRecordScreenTheme(app.resources, "legacy-theme").id)
    }

    @Test fun livePreviousBestAndCyrillicNameCanBeSavedFromACompactRecordScreen() {
        val model = compose.runOnIdle { finishRecord() }
        showCompact(model)
        val page = compose.onNodeWithTag("recordPage")
        page.performScrollToNode(hasTestTag("previousRecordScore"))
        compose.onNodeWithText("Было 31 200").assertIsDisplayed()
        compose.onNodeWithText("Было 38 700").assertDoesNotExist()
        page.performScrollToNode(hasTestTag("recordName"))
        compose.onNodeWithTag("recordName").performClick().performTextReplacement("Александра Лебедева")
        page.performScrollToNode(hasTestTag("saveRecord"))
        compose.onNodeWithTag("saveRecord").performClick()
        compose.onNodeWithText("Итоги партии").assertIsDisplayed()
        assertEquals(listOf("Александра Лебедева", "Предыдущий игрок"), results.read().map(GameResult::name))
    }

    @Test fun playAgainKeepsTheCommittedResultAndBeginsAFreshRun() {
        val model = compose.runOnIdle { finishRecord() }
        showCompact(model)
        val page = compose.onNodeWithTag("recordPage")
        page.performScrollToNode(hasTestTag("recordName"))
        compose.onNodeWithTag("recordName").performTextReplacement("Черновик")
        val previous = results.read()
        page.performScrollToNode(hasTestTag("playAgainRecord"))
        compose.onNodeWithTag("playAgainRecord").performClick()
        compose.onNodeWithTag("snakeBoard").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0L, model.game?.score) }
        assertEquals(previous, results.read())
    }

    @Test fun emptyRecordsReturnsToTheMenuWithoutCreatingAResult() {
        val model = compose.runOnIdle {
            GameViewModel(app, null, { time }, false).also { it.navigation.showResults() }
        }
        showCompact(model)
        compose.onNodeWithText("Здесь появятся ваши новые рекорды.").assertIsDisplayed()
        compose.onNodeWithTag("resultsPage").performScrollToNode(hasTestTag("backFromRecords"))
        compose.onNodeWithTag("backFromRecords").performClick()
        compose.onNodeWithTag("mainMenu").assertIsDisplayed()
        assertEquals(emptyList<GameResult>(), results.read())
    }

    @Test fun longHistoryShowsLargeScoresAndThreeDigitRanksAtLargeFontScale() {
        val model = compose.runOnIdle {
            results.write((1..105).map { number ->
                val score = if (number == 105) Long.MAX_VALUE else number.toLong() * 400
                result("record-$number", number.toLong(), score, "Игрок $number с длинным именем")
            })
            GameViewModel(app, null, { time }, false).also { it.navigation.showResults() }
        }
        showCompact(model)
        val page = compose.onNodeWithTag("resultsPage")
        page.performScrollToKey("record-105")
        compose.onNodeWithText("9 223 372 036 854 775 807", useUnmergedTree = true).assertIsDisplayed()
        page.performScrollToKey("record-1")
        compose.onNodeWithText("105", useUnmergedTree = true).assertIsDisplayed()
        page.performScrollToNode(hasTestTag("backFromRecords"))
        compose.onNodeWithTag("backFromRecords").performClick()
        compose.onNodeWithTag("mainMenu").assertIsDisplayed()
        assertEquals(105, results.read().size)
    }

    @SdkSuppress(minSdkVersion = 26)
    @Test fun captureBothRecordScreensAcrossTheTwelveThemes() {
        val model = compose.runOnIdle { finishRecord() }
        val output = File(app.cacheDir, "record-screens-66").apply { check(isDirectory || mkdirs()) }
        var allRecords by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalGamePalette provides GamePalettes.find(model.paletteId)) {
                key(allRecords) {
                    if (allRecords) AllRecordsScreen(model)
                    else NewRecordScreen(model, model.previousRecordScore)
                }
            }
        }
        for (theme in GamePalettes.all) {
            compose.runOnIdle { model.options.setPalette(theme.id); allRecords = false }
            compose.onNodeWithText("38 700").assertIsDisplayed()
            capture(File(output, "${theme.id}-new-record.png"))
            compose.runOnIdle { allRecords = true }
            compose.onNodeWithText("38 700", useUnmergedTree = true).assertIsDisplayed()
            capture(File(output, "${theme.id}-all-records.png"))
        }
    }

    private fun assertResource(file: String, id: Int) {
        assertEquals(file.substringBeforeLast('.'), app.resources.getResourceEntryName(id))
    }

    private fun showCompact(model: GameViewModel) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                Box(Modifier.size(320.dp, 480.dp)) { SwypentApp(model) {} }
            }
        }
    }

    private fun finishRecord(): GameViewModel {
        results.write(listOf(result("previous", 1, 31_200, "Предыдущий игрок")))
        val state = GameState(listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)),
            food = Food(Cell(0, 0), Fruit.APPLE), score = 38_700L)
        val model = GameViewModel(app, state, { time }, false, animationsEnabled = { false })
        time = state.stepMillis
        model.simulation.advanceFrame(time)
        assertEquals(GameScreen.RECORD, model.screen)
        return model
    }

    private fun result(id: String, date: Long, score: Long, name: String) =
        GameResult(id, date, name, score, eaten = 1, level = 1, durationMillis = 480)

    @androidx.annotation.RequiresApi(26)
    private fun capture(file: File) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
