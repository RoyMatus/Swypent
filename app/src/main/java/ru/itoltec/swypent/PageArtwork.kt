package ru.itoltec.swypent

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.itoltec.swypent.menu.menuUiPalette

private const val READING_ART_ALPHA = .14f
private const val SYSTEM_ICON_SCRIM_ALPHA = .60f

/** Static secondary artwork. Fade the icon protection into the scene instead of painting bar rectangles. */
@Composable
internal fun PageArtwork(painter: Painter, tag: String, reading: Boolean = false) {
    val light = menuUiPalette().light
    val bars = WindowInsets.systemBars
    val status = if (light) Color.White else Color.Black
    // Android 7 only supports white navigation icons.
    val navigation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) status else Color.Black
    Image(painter, contentDescription = null, contentScale = ContentScale.Crop,
        alpha = if (reading) READING_ART_ALPHA else 1f,
        modifier = Modifier.fillMaxSize().testTag(tag).drawWithCache {
            val top = bars.getTop(this).toFloat()
            val bottom = bars.getBottom(this).toFloat()
            val fade = 24.dp.toPx()
            val statusScrim = Brush.verticalGradient(listOf(status.copy(alpha = SYSTEM_ICON_SCRIM_ALPHA),
                status.copy(alpha = 0f)), startY = top, endY = top + fade)
            val navigationScrim = Brush.verticalGradient(listOf(navigation.copy(alpha = 0f),
                navigation.copy(alpha = SYSTEM_ICON_SCRIM_ALPHA)),
                startY = size.height - bottom - fade, endY = size.height - bottom)
            onDrawWithContent {
                drawContent()
                if (top > 0) drawRect(statusScrim)
                if (bottom > 0) drawRect(navigationScrim)
            }
        })
}
