package ru.itoltec.swypent.screens.info

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.menu.ScreenArtHeader
import ru.itoltec.swypent.menu.menuUiPalette
import ru.itoltec.swypent.session.GameViewModel

@Composable
internal fun HelpScreen(model: GameViewModel) {
    val palette = menuUiPalette()
    Column(Modifier.fillMaxSize().background(palette.background).navigationBarsPadding()
        .verticalScroll(rememberScrollState())) {
        ScreenArtHeader(gameString(R.string.how_to_play), gameString(R.string.help_hint), model.navigation::menu)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HelpGesture("↑ ← ↓ →", gameString(R.string.swipe), gameString(R.string.swipe_hint))
            HelpGesture("●", gameString(R.string.tap), gameString(R.string.tap_hint))
            HelpGesture("→ ━", gameString(R.string.speed_up),
                gameString(R.string.speed_up_hint, GameRules.HOLD_DELAY_MILLIS))
            HelpGesture("✦", gameString(R.string.fruit),
                gameString(R.string.fruit_hint, GameRules.fruitPoints(1), GameRules.FRUIT_STEP))
            HelpGesture("♜", gameString(R.string.mode_marathon), gameString(R.string.marathon_hint))
            HelpGesture("Ⅱ", gameString(R.string.pause), gameString(R.string.pause_hint))
        }
    }
}

@Composable
private fun HelpGesture(symbol: String, title: String, description: String) {
    val colors = menuUiPalette()
    Row(Modifier.fillMaxWidth().background(colors.glass).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(symbol, fontSize = 21.sp, color = colors.text, modifier = Modifier.width(72.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
    }
}
