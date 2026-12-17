package ru.itoltec.swypent.screens.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.session.GameViewModel

private const val SECONDS_PER_MINUTE = 60
private const val HISTORY_SCORE_WIDTH_FRACTION = .42f
private const val TITLE_ART_VERTICAL_INSET = .15f
private const val SCORE_ART_VERTICAL_INSET = .09f

/** Ordinary game over uses the #66 artwork family with its own live score and history cards. */
@Composable
fun ResultsScreen(model: GameViewModel) {
    val theme = rememberRecordScreenTheme()
    val latest = model.latestResult
    val records = model.recordResults
    val groups = remember(records) { records.groupBy(GameResult::modeLabel) }
    RecordPage(theme, theme.drawables.newRecord, "resultsPage") {
        item { ResultsHeading(theme) }
        if (latest != null) item { LatestResultCard(theme, latest, model.record) }
        if (model.legacyRecord > 0) item {
            ResultsLabel(theme, gameString(R.string.record_screen_legacy, resultsScore(model.legacyRecord)),
                Modifier.testTag("legacyGameOverRecord"))
        }
        if (records.isEmpty()) item {
            ResultsLabel(theme, gameString(R.string.record_screen_empty))
        }
        groups.forEach { (mode, entries) ->
            if (groups.size > 1 || latest?.modeLabel != mode) {
                item { ResultsLabel(theme, gameString(mode), Modifier.semantics { heading() }) }
            }
            itemsIndexed(entries, key = { _, result -> result.id }) { index, result ->
                ResultsHistoryCard(theme, result, isBest = index == 0 && result.rulesVersion == GameRules.VERSION)
            }
        }
    }
}

@Composable
private fun ResultsHeading(theme: RecordScreenTheme) {
    val part = RecordPart.TITLE
    val ink = theme.ink(part)
    RecordSurface(theme, part, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).insideResultsArt(TITLE_ART_VERTICAL_INSET),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(gameString(R.string.results_screen_game_over), Modifier.semantics { heading() }, color = ink,
                fontFamily = theme.typography.heading, fontSize = 21.sp, lineHeight = 24.sp,
                textAlign = TextAlign.Center)
            Text(gameString(R.string.results_screen_title), color = ink, fontFamily = theme.typography.body,
                fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LatestResultCard(theme: RecordScreenTheme, result: GameResult, best: Long) {
    val part = RecordPart.SCORE
    val ink = theme.ink(part)
    RecordSurface(theme, part, Modifier.fillMaxWidth().testTag("currentResultCard")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).insideResultsArt(SCORE_ART_VERTICAL_INSET),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(gameString(result.modeLabel), color = ink, fontFamily = theme.typography.heading, fontSize = 12.sp,
                textAlign = TextAlign.Center)
            Text(resultsScore(result.score), Modifier.fillMaxWidth().testTag("currentResultScore"), color = ink,
                fontFamily = theme.typography.score, fontSize = 40.sp, lineHeight = 44.sp,
                textAlign = TextAlign.Center)
            Text(gameString(R.string.results_screen_score_unit), color = ink, fontFamily = theme.typography.body,
                fontSize = 12.sp)
            HorizontalDivider(Modifier.padding(vertical = 5.dp), color = ink.copy(alpha = .35f))
            ResultMetrics(theme, ink, resultMetrics(result) +
                ResultMetric(gameString(R.string.results_screen_best), resultsScore(best), "currentBestScore"),
                Modifier.testTag("currentResultMetrics"))
        }
    }
}

@Composable
private fun ResultsLabel(theme: RecordScreenTheme, label: String, modifier: Modifier = Modifier) {
    val part = RecordPart.ROW
    RecordSurface(theme, part, Modifier.fillMaxWidth()) {
        Text(label, modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = theme.ink(part),
            fontFamily = theme.typography.body, fontSize = 14.sp, lineHeight = 18.sp,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun ResultsHistoryCard(theme: RecordScreenTheme, result: GameResult, isBest: Boolean) {
    val part = if (isBest) RecordPart.ROW_BEST else RecordPart.ROW
    val ink = theme.ink(part)
    val locale = gameResources().configuration.locales[0]
    val date = remember(result.dateMillis, locale) {
        SimpleDateFormat("dd MMM yyyy · HH:mm", locale).format(Date(result.dateMillis))
    }
    RecordSurface(theme, part, Modifier.fillMaxWidth().testTag("resultHistory-${result.id}")) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (isBest) {
                Text(gameString(R.string.results_screen_best_result), Modifier.semantics { heading() },
                    color = ink, fontFamily = theme.typography.heading, fontSize = 12.sp, lineHeight = 14.sp)
            }
            ResultHistoryIdentity(theme, ink, result)
            Text(date, Modifier.testTag("recordDate-${result.id}"), color = ink, fontFamily = theme.typography.body,
                fontSize = 11.sp, lineHeight = 14.sp)
            val details = resultMetrics(result).joinToString(" · ") { "${it.label} ${it.value}" }
            Text(details, color = ink, fontFamily = theme.typography.body, fontSize = 11.sp, lineHeight = 14.sp)
            result.difficulty?.let {
                Text(gameString(it.title), color = ink, fontFamily = theme.typography.body, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ResultHistoryIdentity(theme: RecordScreenTheme, ink: Color, result: GameResult) {
    val score = resultsScore(result.score)
    val scoreStyle = TextStyle(fontFamily = theme.typography.score, fontSize = 20.sp, lineHeight = 24.sp)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scoreWidth = with(density) { measurer.measure(score, style = scoreStyle).size.width.toDp() }
    val name: @Composable (Modifier) -> Unit = {
        Text(result.displayName(), it.testTag("recordName-${result.id}"), color = ink,
            fontFamily = theme.typography.heading, fontSize = 16.sp, lineHeight = 20.sp)
    }
    val scoreText: @Composable () -> Unit = {
        Text(score, Modifier.testTag("recordScore-${result.id}"), color = ink, style = scoreStyle,
            textAlign = TextAlign.End)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (scoreWidth > maxWidth * HISTORY_SCORE_WIDTH_FRACTION) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                name(Modifier.fillMaxWidth())
                scoreText()
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top) {
                name(Modifier.weight(1f))
                scoreText()
            }
        }
    }
}

private data class ResultMetric(val label: String, val value: String, val tag: String? = null)

@Composable
private fun resultMetrics(result: GameResult): List<ResultMetric> = listOf(
    ResultMetric(gameString(R.string.results_screen_eaten), result.eaten.toString()),
    ResultMetric(gameString(R.string.results_screen_level), result.level.toString()),
    ResultMetric(gameString(R.string.results_screen_duration), formatDuration(result.durationMillis)),
)

@Composable
private fun ResultMetrics(
    theme: RecordScreenTheme,
    ink: Color,
    metrics: List<ResultMetric>,
    modifier: Modifier = Modifier,
) {
    val valueStyle = TextStyle(fontFamily = theme.typography.score, fontSize = 14.sp, lineHeight = 17.sp)
    val labelStyle = TextStyle(fontFamily = theme.typography.body, fontSize = 11.sp, lineHeight = 14.sp)
    val gap = 4.dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widest = with(density) {
        metrics.maxOf {
            maxOf(measurer.measure(it.value, style = valueStyle).size.width,
                measurer.measure(it.label, style = labelStyle).size.width)
        }.toDp()
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = if (widest <= (maxWidth - gap * (metrics.size - 1)) / metrics.size) metrics.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            metrics.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { metric ->
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {},
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(metric.value, metric.tag?.let { Modifier.testTag(it) } ?: Modifier,
                                color = ink, style = valueStyle, textAlign = TextAlign.Center)
                            Text(metric.label, color = ink, style = labelStyle, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/** The title and score vectors stretch with the text, including their inset decorative lines. */
private fun Modifier.insideResultsArt(verticalInset: Float): Modifier = layout { measurable, constraints ->
    val innerFraction = 1f - 2 * verticalInset
    val innerMax = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight * innerFraction).roundToInt()
    } else Constraints.Infinity
    val content = measurable.measure(constraints.copy(
        minHeight = (constraints.minHeight * innerFraction).roundToInt(),
        maxHeight = innerMax,
    ))
    val height = constraints.constrainHeight((content.height / innerFraction).roundToInt())
    layout(content.width, height) { content.placeRelative(0, (height - content.height) / 2) }
}

/** Scores can wrap between digit groups on narrow screens or with enlarged type. */
private fun resultsScore(score: Long): String = groupedRecordScore(score).replace('\u202F', ' ')

/** Formats elapsed duration independently of the time zone. */
internal fun formatDuration(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return "%d:%02d".format(Locale.ROOT, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
}
