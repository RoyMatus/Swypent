package ru.itoltec.swypent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val SECONDS_PER_MINUTE = 60


private val Ice: Color @Composable get() = menuUiPalette().accent
private val Lavender: Color @Composable get() = menuUiPalette().secondary
private val Muted: Color @Composable get() = menuUiPalette().muted

/** Ordinary game over retains its original result details and history cards. */
@Composable
fun ResultsScreen(model: GameViewModel) {
    val latest = model.latestResult
    val records = model.recordResults
    val recordGroups = records.groupBy(GameResult::modeLabel)
    val palette = menuUiPalette()
    Box(Modifier.fillMaxSize().background(palette.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize().testTag("resultsPage"),
            contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ScreenArtHeader("Игра окончена", "Итоги партии") }
            if (latest != null) item {
                AccentPanel(Ice, Modifier.padding(horizontal = 12.dp)) {
                    Text(latest.modeLabel, color = Ice, style = MaterialTheme.typography.labelLarge)
                    Text("${latest.score}", Modifier.fillMaxWidth(), fontSize = 46.sp,
                        fontWeight = FontWeight.Black, color = palette.text, textAlign = TextAlign.Center)
                    Text("очков", Modifier.fillMaxWidth(), color = Muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Metric("Съедено", "${latest.eaten}", Modifier.weight(1f))
                        Metric("Уровень", "${latest.level}", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Metric("Время", formatDuration(latest.durationMillis), Modifier.weight(1f))
                        Metric("Рекорд", "${model.record}", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { FruitCollection(latest) }
                }
            }
            if (model.legacyRecord > 0) item {
                Text("Архивный рекорд: ${groupedRecordScore(model.legacyRecord)} очков",
                    Modifier.padding(horizontal = 12.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (records.isEmpty()) item {
                AccentPanel(Lavender, Modifier.padding(horizontal = 12.dp)) {
                    Text("Здесь появятся ваши новые рекорды.", color = Muted)
                }
            }
            recordGroups.forEach { (mode, entries) ->
                item { Text(mode, Modifier.padding(horizontal = 12.dp), color = palette.text) }
                itemsIndexed(entries, key = { _, result -> result.id }) { index, result ->
                    RecordHistoryCard(result, isBest = index == 0 && result.rulesVersion == GameRules.VERSION)
                }
            }
        }
    }
}

/** A Results card sharing the Settings border and gradient. */
@Composable
private fun AccentPanel(accent: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ThemedCard(accent, modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

/** Labeled metric that wraps a long value within its half of the row. */
@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center)
        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Formats elapsed duration independently of the time zone. */
internal fun formatDuration(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return "%d:%02d".format(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
}

/** Shows the fruit awards using the rules under which the result was saved. */
@Composable
private fun FruitCollection(result: GameResult) {
    recordFruitQuantities(result)?.let { RoundFruitCollection(it) }
}
