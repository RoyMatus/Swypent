package ru.itoltec.swypent.screens.records

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.itoltec.swypent.PageArtwork
import ru.itoltec.swypent.appearance.LocalGamePalette

@Composable
internal fun rememberRecordScreenTheme(): RecordScreenTheme {
    val resources = LocalContext.current.resources
    val paletteId = LocalGamePalette.current.id
    return remember(resources, paletteId) { loadRecordScreenTheme(resources, paletteId) }
}

/** Crop only the backdrop. Keep the original safe portrait frame for the live controls. */
@Composable
internal fun RecordPage(
    theme: RecordScreenTheme,
    @DrawableRes artwork: Int,
    tag: String,
    listState: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val painter = painterResource(artwork)
    val ratio = painter.intrinsicSize.width / painter.intrinsicSize.height
    Box(Modifier.fillMaxSize()) {
        PageArtwork(painter, "${tag}Artwork")
        RecordControls(theme, ratio, tag, listState, content)
    }
}

@Composable
private fun RecordControls(
    theme: RecordScreenTheme,
    ratio: Float,
    tag: String,
    listState: LazyListState,
    content: LazyListScope.() -> Unit,
) {
    val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(safe),
        contentAlignment = Alignment.TopCenter) {
        val artworkWidth = minOf(maxWidth, maxHeight * ratio, 560.dp)
        val artworkHeight = artworkWidth / ratio
        val contentWidth = maxOf(artworkWidth, minOf(maxWidth, 280.dp))
        val sideInset = (contentWidth * theme.layout.sideInset).coerceIn(12.dp, 40.dp)
        BoxWithConstraints(Modifier.width(contentWidth).fillMaxHeight().imePadding()) {
            val top = minOf(artworkHeight * theme.layout.contentTop, maxHeight * theme.layout.contentTop)
            val artBottomInset = artworkHeight * (1f - theme.layout.artBottom)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(top = top).testTag(tag),
                contentPadding = PaddingValues(start = sideInset, end = sideInset,
                    bottom = maxOf(16.dp, artBottomInset)),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun RecordSurface(
    theme: RecordScreenTheme,
    part: RecordPart,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Image(painterResource(theme.drawables.surface(part)), contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
        content()
    }
}

@Composable
internal fun RecordHeading(theme: RecordScreenTheme, label: String) {
    RecordSurface(theme, RecordPart.TITLE, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).semantics { heading() },
            color = theme.ink(RecordPart.TITLE), fontFamily = theme.typography.heading, fontSize = 23.sp,
            textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RecordButton(
    theme: RecordScreenTheme,
    part: RecordPart,
    label: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    RecordSurface(theme, part, Modifier.fillMaxWidth()) {
        TextButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, color = theme.ink(part), fontFamily = theme.typography.button, fontSize = 20.sp,
                textAlign = TextAlign.Center)
        }
    }
}
