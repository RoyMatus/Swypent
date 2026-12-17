package ru.itoltec.swypent.screens.menu

import android.provider.Settings
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import ru.itoltec.swypent.R
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.session.GameViewModel

private const val WORDMARK_BANDS = 8


/** Allows tests to simulate the system's disabled-animation setting without changing device settings. */
internal val LocalLaunchIntroAnimations = staticCompositionLocalOf<Boolean?> { null }

/** Runs frames only while the intro is visible; the model survives Activity recreation. */
@Composable
internal fun LaunchIntroClock(model: GameViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val override = LocalLaunchIntroAnimations.current
    val animate = override ?: remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    LaunchedEffect(model, owner, animate, focused) {
        if (!animate) model.navigation.finishLaunchIntro()
        else if (focused) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            var remainder = 0L
            while (model.launchIntroPending) {
                val now = withFrameNanos { it }
                val elapsed = (now - last).coerceAtLeast(0) + remainder
                model.advanceLaunchIntro(elapsed / GameRules.NANOS_PER_MILLI)
                remainder = elapsed % GameRules.NANOS_PER_MILLI
                last = now
            }
        }
    }
}

/** Consumes skip gestures above the menu while the title and controls animate in place. */
@Composable
internal fun LaunchIntroOverlay(model: GameViewModel, modifier: Modifier = Modifier) {
    val strings = gameResources()
    Spacer(modifier.testTag("launchIntro").semantics {
        contentDescription = strings.getString(R.string.intro_description)
        onClick(strings.getString(R.string.skip_intro)) { model.navigation.finishLaunchIntro(); true }
    }.pointerInput(model) { detectTapGestures { model.navigation.finishLaunchIntro() } })
}

/** Reveals alternating horizontal bands in native wordmark coordinates. */
internal fun DrawScope.drawMenuWordmarkReveal(wordmark: ImageBitmap, progress: Float) {
    val revealWidth = (wordmark.width * progress).toInt()
    if (revealWidth == 0) return
    val bandHeight = wordmark.height / WORDMARK_BANDS
    repeat(WORDMARK_BANDS) { band ->
        val y = band * bandHeight
        val height = if (band == WORDMARK_BANDS - 1) wordmark.height - y else bandHeight
        val x = if (band % 2 == 0) 0 else wordmark.width - revealWidth
        val origin = IntOffset(x, y)
        val slice = IntSize(revealWidth, height)
        drawImage(wordmark, srcOffset = origin, srcSize = slice, dstOffset = origin, dstSize = slice)
    }
}
