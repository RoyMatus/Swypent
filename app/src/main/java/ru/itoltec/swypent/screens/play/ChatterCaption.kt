package ru.itoltec.swypent.screens.play

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.chatter.Remark

private const val CAPTION_MS = 4_000L

/** Reserve the same space between remarks. A caption cannot move the board under a swipe. */
@Composable
internal fun ChatterCaption(remark: Remark?) {
    var visible by remember(remark) { mutableStateOf(remark != null) }
    LaunchedEffect(remark) {
        if (remark != null) {
            delay(CAPTION_MS)
            visible = false
        }
    }
    val palette = LocalGamePalette.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 4.dp)) {
        val width = maxWidth / LocalDensity.current.fontScale
        val rows = when {
            width < 175.dp -> 4
            width < 240.dp -> 3
            else -> 2
        }
        val panel = if (visible) Modifier.background(palette.background, RoundedCornerShape(10.dp)) else Modifier
        val lineHeight = 18.sp
        val height = with(LocalDensity.current) { lineHeight.toDp() * rows + 4.dp }
        Text(if (visible) remark?.text.orEmpty() else "",
            Modifier.fillMaxWidth().height(height).testTag("chatterCaption").wrapContentHeight()
                .then(panel).padding(horizontal = 6.dp, vertical = 2.dp),
            color = palette.text, fontSize = 14.sp, lineHeight = lineHeight, textAlign = TextAlign.Center,
            maxLines = rows)
    }
}
