package ru.itoltec.swypent.screens.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ru.itoltec.swypent.menu.menuArtworkResources

@Composable
internal fun rememberMenuWordmark(paletteId: String): ImageBitmap =
    ImageBitmap.imageResource(menuArtworkResources(paletteId).wordmark)

/** Revealed and settled frames share the same scale, bottom edge and row-width destination. */
@Composable
internal fun MenuWordmark(wordmark: ImageBitmap, modifier: Modifier = Modifier, reveal: () -> Float) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(wordmark.width.toFloat() / wordmark.height)
        .testTag("gameLogo").semantics { contentDescription = "SWYPENT" }.then(modifier)) {
        val scale = size.width / wordmark.width
        val bottomAlignedTop = size.height - wordmark.height * scale
        withTransform({
            translate(0f, bottomAlignedTop)
            scale(scale, scale, Offset.Zero)
        }) {
            val progress = reveal()
            if (progress >= 1f) drawImage(wordmark)
            else drawMenuWordmarkReveal(wordmark, progress)
        }
    }
}
