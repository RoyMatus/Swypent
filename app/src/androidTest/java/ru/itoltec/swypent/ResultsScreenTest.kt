package ru.itoltec.swypent

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.filters.SdkSuppress
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.screens.records.ResultsScreen
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class ResultsScreenTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val preferences get() = GameStorage.preferences(app)
    private val store get() = ResultStore(preferences)

    @Test fun ordinaryLossShowsLiveMetricsAndSystemBackReturnsToMenu() {
        val best = result("best", 9_600)
        val state = wall(8_400, eaten = 18, startingLevel = 4)
        val model = showGame(state, listOf(best, result("quick", 9_600, startingLevel = 4)))
        finishGame(model)
        compose.onNodeWithText("Игра окончена").assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Итоги партии").assertIsDisplayed()
        compose.onNodeWithTag("currentResultScore").assertIsDisplayed()
        compose.onNode(hasAnyAncestor(hasTestTag("currentResultCard")) and hasText("Быстрый старт"),
            useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("currentResultCard").assertIsDisplayed()
        compose.onNodeWithText("8 400").assertIsDisplayed()
        compose.onNodeWithText("очков").assertIsDisplayed()
        compose.onNodeWithTag("currentResultMetrics").assertIsDisplayed()
        compose.onNodeWithText("18").assertIsDisplayed()
        compose.onNodeWithText(state.level.toString()).assertIsDisplayed()
        compose.onNodeWithText("0:00").assertIsDisplayed()
        compose.onNodeWithTag("currentBestScore", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("9 600")
        compose.runOnIdle {
            assertEquals(GameScreen.GAME_OVER, model.screen)
            assertEquals(R.string.mode_quick, model.latestResult?.modeLabel)
        }
        compose.onNodeWithTag("recordPage").assertDoesNotExist()
        val saved = store.read()
        Espresso.pressBack()
        compose.onNodeWithTag("mainMenu").assertIsDisplayed()
        assertEquals(saved, store.read())
    }

    @Test fun tyingPreviousBestKeepsTheOriginalRecordAndOpensOrdinaryResults() {
        val best = result("best", 9_600)
        val model = showGame(wall(9_600), listOf(best))
        finishGame(model)
        compose.onNodeWithTag("currentResultScore").assertIsDisplayed()
        compose.onNode(hasAnyAncestor(hasTestTag("currentResultCard")) and hasText("Марафон"),
            useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("recordPage").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(GameScreen.GAME_OVER, model.screen)
            assertEquals(listOf(best), model.recordResults)
            assertEquals(2, store.read().size)
        }
    }

    @Test fun newRecordStillOpensNameEntryBeforeOrdinaryResults() {
        val model = showGame(wall(9_600), listOf(result("best", 8_400)))
        finishGame(model)
        compose.onNodeWithTag("recordPage").assertIsDisplayed().performScrollToNode(hasTestTag("recordName"))
        compose.onNodeWithTag("currentResultScore").assertDoesNotExist()
        val name = "Александра Лебедева"
        compose.onNodeWithTag("recordName").performTextReplacement(name)
        compose.onNodeWithTag("recordPage").performScrollToNode(hasTestTag("saveRecord"))
        compose.onNodeWithTag("saveRecord").performClick()
        compose.onNodeWithTag("currentResultScore").assertIsDisplayed()
        val id = compose.runOnIdle { checkNotNull(model.currentResultId) }
        assertEquals(name, store.read().first { it.id == id }.name)
    }

    @Test fun compactLargeTextKeepsLongSavedValuesAndLegacyRecordsReachable() {
        val name = "Александра Константинопольская"
        val best = result("best", Long.MAX_VALUE, name = name, duration = 600_123_000)
        val archived = result("archive", 12_300, rules = 2)
        val model = showGame(wall(0, eaten = 18), listOf(best, archived), compact = true)
        finishGame(model)
        val page = compose.onNodeWithTag("resultsPage")
        page.performScrollToNode(hasTestTag("resultHistory-best"))
        compose.onNodeWithText(name, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("9 223 372 036 854 775 807", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Время 10002:03", substring = true, useUnmergedTree = true).assertIsDisplayed()
        page.performScrollToNode(hasTestTag("resultHistory-archive"))
        compose.onNodeWithText("12 300", useUnmergedTree = true).assertIsDisplayed()
        page.performScrollToNode(hasTestTag("legacyGameOverRecord"))
        compose.onNodeWithText("Архивный рекорд: 12 300 очков").assertIsDisplayed()
    }

    @Test fun noRecentGameStillShowsTheHeadingAndEmptyHistory() {
        val model = compose.runOnIdle { GameViewModel(app, null, { 0L }, false) }
        compose.setContent { ResultsScreen(model) }
        compose.onNodeWithText("Игра окончена").assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Здесь появятся ваши новые рекорды.").assertIsDisplayed()
        compose.onNodeWithTag("currentResultScore").assertDoesNotExist()
        assertEquals(emptyList<GameResult>(), store.read())
    }

    @SdkSuppress(minSdkVersion = 26)
    @Test fun captureOrdinaryResultsThroughTheAppForAllTwelveThemes() {
        val model = showGame(wall(8_400, eaten = 18), listOf(result("best", 9_600, duration = 125_000)))
        finishGame(model)
        val output = File(app.cacheDir, "ordinary-results-100").apply { check(isDirectory || mkdirs()) }
        for (palette in GamePalettes.all) {
            compose.runOnIdle { model.options.setPalette(palette.id) }
            compose.onNodeWithTag("currentResultScore").assertIsDisplayed()
            val card = compose.onNodeWithTag("currentResultCard").fetchSemanticsNode().boundsInRoot
            val metrics = compose.onNodeWithTag("currentResultMetrics").fetchSemanticsNode().boundsInRoot
            assertTrue("Metrics overlap the inner border for ${palette.id}",
                metrics.bottom <= card.top + card.height * .92f)
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            try {
                File(output, "${palette.id}.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun showGame(state: GameState, previous: List<GameResult>, compact: Boolean = false): GameViewModel {
        val model = compose.runOnIdle {
            store.write(previous)
            GameViewModel(app, state, { 0L }, false, animationsEnabled = { false })
        }
        compose.setContent {
            if (compact) {
                val density = Density(LocalDensity.current.density, 1.5f)
                CompositionLocalProvider(LocalDensity provides density) {
                    Box(Modifier.size(320.dp, 480.dp)) { SwypentApp(model) {} }
                }
            } else SwypentApp(model) {}
        }
        return model
    }

    private fun finishGame(model: GameViewModel) {
        compose.onNodeWithTag("gameArea").assertIsDisplayed()
        // Deterministically exercise the same manual movement handler used by a board tap.
        compose.runOnIdle { model.input.tap() }
    }

    private fun wall(score: Long, eaten: Int = 0, startingLevel: Int = 1) =
        GameState(listOf(Cell(11, 5), Cell(10, 5), Cell(9, 5)), food = Food(Cell(0, 0), Fruit.APPLE),
            score = score, eaten = eaten, startingLevel = startingLevel)

    private fun result(
        id: String,
        score: Long,
        name: String = "Игрок",
        duration: Long = 120_000L,
        rules: Int = GameRules.VERSION,
        startingLevel: Int = 1,
    ) = GameResult(id, 1_767_268_800_000L, name, score, eaten = 21, level = 4, durationMillis = duration,
        rulesVersion = rules, startingLevel = startingLevel)
}
