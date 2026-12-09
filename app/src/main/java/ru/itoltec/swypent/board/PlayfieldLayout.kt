package ru.itoltec.swypent.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.game.BoardGeometry

@Composable
internal fun playfieldInsets(): WindowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

internal val gameplayScoreTopPadding = 5.dp
internal val gameplayScoreMaxHeight = 27.dp
// Reserve the tallest score pulse for every score width so the board stays fixed.
internal val playfieldTopPadding = gameplayScoreTopPadding + gameplayScoreMaxHeight * SCORE_MAX_SCALE + 4.dp

internal fun Size.boardCellSize(): Size = Size(width / BoardGeometry.WIDTH, height / BoardGeometry.HEIGHT)

@Composable
internal fun GameGridBackground(modifier: Modifier = Modifier) {
    val palette = LocalGamePalette.current
    Canvas(modifier.fillMaxSize().testTag("gridBackground")) {
        val cell = size.boardCellSize()
        for (column in 0..BoardGeometry.WIDTH) {
            val x = column * cell.width
            drawLine(palette.grid, Offset(x, 0f), Offset(x, size.height))
        }
        for (row in 0..BoardGeometry.HEIGHT) {
            val y = row * cell.height
            drawLine(palette.grid, Offset(0f, y), Offset(size.width, y))
        }
    }
}
