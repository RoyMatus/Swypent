package ru.itoltec.swypent.screens.records

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.session.GameViewModel

private const val RECORD_NAME_MAX_LENGTH = 40
private const val RECORD_SCORE_SINGLE_LINE_LENGTH = 10
private const val RECORD_ROW_STACKED_FONT_SCALE = 1.3f

@Composable
internal fun NewRecordScreen(model: GameViewModel, previousBest: Long) {
    val theme = rememberRecordScreenTheme()
    val result = model.latestResult ?: return
    var name by rememberSaveable(result.id) { mutableStateOf(model.playerName) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    RecordPage(theme, theme.drawables.newRecord, "recordPage", listState) {
        item { RecordHeading(theme, gameString(R.string.record_screen_new)) }
        item { NewRecordScore(theme, result.score, previousBest) }
        model.chatter.line?.let { remark ->
            item(key = "recordRemark") { RecordLabel(theme, remark.text, Modifier.testTag("recordRemark")) }
        }
        item(key = "recordName") { RecordNameField(theme, result.id, name, listState) { name = it } }
        item {
            RecordButton(theme, RecordPart.PRIMARY, gameString(R.string.record_screen_save),
                Modifier.testTag("saveRecord")) {
                focus.clearFocus()
                keyboard?.hide()
                model.statistics.saveRecordName(name)
            }
        }
        item {
            RecordButton(theme, RecordPart.SECONDARY, gameString(R.string.record_screen_play_again),
                Modifier.testTag("playAgainRecord")) {
                focus.clearFocus()
                keyboard?.hide()
                // The run was recorded at game over. Only Save changes its name.
                model.newGame()
            }
        }
    }
}

@Composable
private fun NewRecordScore(theme: RecordScreenTheme, score: Long, previousBest: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        RecordSurface(theme, RecordPart.SCORE, Modifier.fillMaxWidth().heightIn(min = 68.dp)) {
            Text(recordScoreText(score),
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp).testTag("newRecordScore"),
                color = theme.ink(RecordPart.SCORE), fontFamily = theme.typography.score, fontSize = 39.sp,
                textAlign = TextAlign.Center)
        }
        if (previousBest > 0) {
            RecordLabel(theme, gameString(R.string.record_screen_previous, recordScoreText(previousBest)),
                Modifier.testTag("previousRecordScore"))
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun RecordNameField(
    theme: RecordScreenTheme,
    resultId: String,
    name: String,
    listState: LazyListState,
    onChange: (String) -> Unit,
) {
    val label = gameString(R.string.record_screen_name)
    val ink = theme.ink(RecordPart.FIELD)
    val autofill = LocalAutofill.current
    val autofillTree = LocalAutofillTree.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(focused, ime, density, listState) {
        if (focused) {
            // Measure the resized list before scrolling so the field stays above the keyboard.
            snapshotFlow {
                if (ime.getBottom(density) > 0) listState.layoutInfo.viewportSize.height else 0
            }.collectLatest { viewportHeight ->
                if (viewportHeight > 0) bringIntoView.bringIntoView()
            }
        }
    }
    val nameAutofill = remember(resultId) {
        AutofillNode(autofillTypes = listOf(AutofillType.PersonFullName),
            onFill = { onChange(it.take(RECORD_NAME_MAX_LENGTH)) })
    }
    DisposableEffect(autofillTree, nameAutofill) {
        autofillTree += nameAutofill
        onDispose { autofillTree.children.remove(nameAutofill.id) }
    }
    RecordSurface(theme, RecordPart.FIELD, Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = name,
            onValueChange = { onChange(it.take(RECORD_NAME_MAX_LENGTH)) },
            modifier = Modifier.fillMaxWidth().testTag("recordName").semantics { contentDescription = label }
                .bringIntoViewRequester(bringIntoView)
                .onGloballyPositioned { nameAutofill.boundingBox = it.boundsInWindow() }
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) autofill?.requestAutofillForNode(nameAutofill)
                    else autofill?.cancelAutofillForNode(nameAutofill)
                },
            singleLine = true,
            textStyle = TextStyle(fontFamily = theme.typography.body, fontSize = 20.sp),
            placeholder = { Text(label, fontFamily = theme.typography.body, fontSize = 18.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ink, unfocusedTextColor = ink,
                focusedPlaceholderColor = ink, unfocusedPlaceholderColor = ink,
                focusedBorderColor = ink, unfocusedBorderColor = Color.Transparent, cursorColor = ink,
            ),
        )
    }
}

@Composable
internal fun AllRecordsScreen(model: GameViewModel) {
    val theme = rememberRecordScreenTheme()
    val records = model.recordResults
    val groups = remember(records) { records.groupBy(GameResult::modeLabel) }
    val otherResults = remember(records, model.results) {
        val recordIds = records.mapTo(mutableSetOf(), GameResult::id)
        model.results.filterNot { it.id in recordIds }
    }
    RecordPage(theme, theme.drawables.allRecords, "resultsPage") {
        item { RecordHeading(theme, gameString(R.string.record_screen_all)) }
        if (model.legacyRecord > 0) item {
            RecordLabel(theme, gameString(R.string.record_screen_legacy, recordScoreText(model.legacyRecord)))
        }
        if (records.isEmpty()) item { RecordLabel(theme, gameString(R.string.record_screen_empty)) }
        groups.forEach { (category, entries) ->
            item { RecordLabel(theme, gameString(category), Modifier.semantics { heading() }) }
            itemsIndexed(entries, key = { _, result -> result.id }) { index, result ->
                RankedRecordRow(theme, result, rank = index + 1)
            }
        }
        if (otherResults.isNotEmpty()) {
            item {
                RecordLabel(theme, gameString(R.string.record_screen_other_games), Modifier.semantics { heading() })
            }
            itemsIndexed(otherResults, key = { _, result -> result.id }) { _, result ->
                RankedRecordRow(theme, result, rank = null)
            }
        }
        item {
            RecordButton(theme, RecordPart.SECONDARY, gameString(R.string.record_screen_back),
                Modifier.testTag("backFromRecords"), model.navigation::back)
        }
    }
}

@Composable
private fun RecordLabel(theme: RecordScreenTheme, label: String, modifier: Modifier = Modifier) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(label, modifier.background(theme.outerBackground).padding(horizontal = 6.dp, vertical = 2.dp),
            color = theme.visibleInk, fontFamily = theme.typography.body, fontSize = 15.sp,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun RankedRecordRow(theme: RecordScreenTheme, result: GameResult, rank: Int?) {
    val score = recordScoreText(result.score)
    val part = if (rank == 1) RecordPart.ROW_BEST else RecordPart.ROW
    val ink = theme.ink(part)
    val stacked = LocalDensity.current.fontScale >= RECORD_ROW_STACKED_FONT_SCALE ||
        score.length > RECORD_SCORE_SINGLE_LINE_LENGTH
    val nameText: @Composable (Modifier) -> Unit = { modifier ->
        Text(result.displayName(), modifier.testTag("recordName-${result.id}"), color = ink,
            fontFamily = theme.typography.body, fontSize = 16.sp)
    }
    val scoreText: @Composable () -> Unit = {
        Text(score, Modifier.testTag("recordScore-${result.id}"), color = ink, fontFamily = theme.typography.score,
            fontSize = 18.sp, textAlign = TextAlign.End)
    }
    RecordSurface(theme, part, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("recordCard-${result.id}")
        .semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rank != null) {
                Text(rank.toString(), Modifier.testTag("recordRank-${result.id}"), color = ink,
                    fontFamily = theme.typography.score, fontSize = 18.sp)
            }
            if (stacked) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    nameText(Modifier.fillMaxWidth())
                    scoreText()
                }
            } else {
                nameText(Modifier.weight(1f))
                scoreText()
            }
        }
    }
}

@Composable
internal fun GameResult.displayName(): String = name.ifBlank { gameString(R.string.default_player) }

private fun recordScoreText(score: Long): String = groupedRecordScore(score).replace('\u202F', ' ')
