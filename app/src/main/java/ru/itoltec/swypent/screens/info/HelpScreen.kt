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
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.menu.ScreenArtHeader
import ru.itoltec.swypent.menu.menuUiPalette
import ru.itoltec.swypent.session.GameViewModel

@Composable
internal fun HelpScreen(model: GameViewModel) {
    val palette = menuUiPalette()
    Column(Modifier.fillMaxSize().background(palette.background).navigationBarsPadding()
        .verticalScroll(rememberScrollState())) {
        ScreenArtHeader("Как играть", "Управление одним пальцем", model.navigation::menu)
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HelpGesture("↑ ← ↓ →", "Свайп", "Веди палец в сторону поворота. " +
                "Змейка повернёт на ближайшем шаге. Разворот на 180° запрещён.")
            HelpGesture("●", "Короткий тап", "Сделай один немедленный шаг. Очки начисляются за съеденный фрукт.")
            HelpGesture("→ ━", "Ускорение",
                "Удерживай палец на месте ${GameRules.HOLD_DELAY_MILLIS} мс " +
                "или продолжи свайп в ту же сторону для быстрого ускорения. " +
                "Если задержать палец после свайпа на ${GameRules.HOLD_DELAY_MILLIS} мс, ускорение будет слабее. " +
                "Отпусти палец, чтобы вернуть обычный темп.")
            HelpGesture("✦", "Фрукты",
                "Фрукт удлиняет змейку и приносит ${GameRules.fruitPoints(1)} очков × уровень. " +
                "Каждые ${GameRules.FRUIT_STEP} очков дают коллекционный фрукт.")
            HelpGesture("♜", "Марафон",
                "Змейка растёт в одной партии до столкновения или заполнения поля. " +
                "Стена или тело заканчивают партию.")
            HelpGesture("Ⅱ", "Пауза", "Нажми системную кнопку «Назад», чтобы вернуться в меню. " +
                "Для возврата к партии выбери «Продолжить».")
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
