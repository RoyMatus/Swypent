package ru.itoltec.swypent.screens.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.gameString

private const val UNEARNED_FRUIT_OPACITY = .22f

/** Complete fruit set with cumulative quantities; unearned silhouettes are dimmed. */
@Composable
internal fun RoundFruitCollection(counts: List<Long>, iconSize: Dp = 28.dp) {
    Row(Modifier.testTag("fruitCollection"), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Fruit.entries.forEachIndexed { index, fruit ->
            val count = counts.getOrElse(index) { 0L }
            RoundFruit(fruit, count, iconSize, LocalGamePalette.current.text)
        }
    }
}

@Composable
private fun RoundFruit(fruit: Fruit, count: Long, iconSize: Dp, quantityColor: Color) {
    val label = gameString(fruit.title)
    val description = if (count == 0L) gameString(R.string.fruit_unearned, label)
        else gameString(R.string.fruit_earned, label, count)
    Row(Modifier.clearAndSetSemantics {
        contentDescription = description
    }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        if (count > 1) Text("$count ×", fontSize = 10.sp, color = quantityColor)
        FruitIcon(fruit, Modifier.size(iconSize).alpha(if (count > 0) 1f else UNEARNED_FRUIT_OPACITY))
    }
}
