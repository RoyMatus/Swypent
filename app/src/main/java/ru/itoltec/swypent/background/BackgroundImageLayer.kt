package ru.itoltec.swypent.background

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import ru.itoltec.swypent.appearance.LocalGamePalette

private const val BACKGROUND_VEIL_ALPHA = .72f

/** Only a backdrop layer; the grid, pieces and HUD retain their original coordinates/colors. */
@Composable
internal fun BackgroundImageLayer(image: BackgroundImage?, crop: BackgroundCrop) {
    if (image == null) return
    val bitmap = remember(image) { image.bitmap.asImageBitmap() }
    val light = LocalGamePalette.current.light
    Canvas(Modifier.fillMaxSize().testTag("customBackground")) {
        val placement = backgroundPlacement(bitmap.width.toFloat(), bitmap.height.toFloat(),
            size.width, size.height, crop)
        if (placement.width <= 0f || placement.height <= 0f) return@Canvas
        drawImage(bitmap, dstOffset = IntOffset(placement.left.roundToInt(), placement.top.roundToInt()),
            dstSize = IntSize(placement.width.roundToInt(), placement.height.roundToInt()))
        drawRect((if (light) Color.White else Color.Black).copy(alpha = BACKGROUND_VEIL_ALPHA))
    }
}
