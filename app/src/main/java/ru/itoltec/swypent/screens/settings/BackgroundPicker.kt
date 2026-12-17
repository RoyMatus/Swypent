package ru.itoltec.swypent.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.background.BackgroundImageLayer
import ru.itoltec.swypent.background.BackgroundTransform
import ru.itoltec.swypent.background.CustomBackground
import ru.itoltec.swypent.board.GameGridBackground
import ru.itoltec.swypent.board.playfieldInsets
import ru.itoltec.swypent.board.playfieldTopPadding
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.menu.MenuOutlinedButton
import ru.itoltec.swypent.menu.MenuSwitch
import ru.itoltec.swypent.menu.menuUiPalette

@Composable
internal fun BackgroundPicker(background: CustomBackground) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        background.choose(resolver, it)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("customBackgroundEnabled")
            .toggleable(background.enabled, interactionSource = interaction, indication = null,
                role = Role.Switch, onValueChange = background::changeEnabled),
            verticalAlignment = Alignment.CenterVertically) {
            Text(gameString(R.string.custom_background), Modifier.weight(1f), color = menuUiPalette().text,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
            MenuSwitch(background.enabled, onCheckedChange = null,
                modifier = Modifier.testTag("customBackgroundSwitch"), interactionSource = interaction)
        }
        MenuOutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !background.busy,
            modifier = Modifier.fillMaxWidth().testTag("chooseBackground")) {
            Text(if (background.busy) gameString(R.string.loading) else gameString(R.string.choose_file))
        }
        if (background.failed) Text(gameString(R.string.background_error), Modifier.testTag("backgroundError"))
    }
}

/** Full-window portrait preview uses the exact gameplay geometry, with controls overlaid. */
@Composable
internal fun BackgroundCropPreview(background: CustomBackground) {
    val palette = LocalGamePalette.current
    val density = LocalDensity.current
    val gridInsets = playfieldInsets()
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.background)
        .windowInsetsPadding(gridInsets.only(WindowInsetsSides.Horizontal))
        .testTag("backgroundCropPreview")) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        BackgroundImageLayer(background.draft, background.draftCrop)
        GameGridBackground(Modifier.windowInsetsPadding(gridInsets.only(WindowInsetsSides.Top))
            .padding(top = playfieldTopPadding))
        Box(Modifier.fillMaxSize().testTag("backgroundCropGestures")
            .pointerInput(background, width, height) {
                detectTransformGestures { focus, pan, zoom, _ ->
                    background.transform(width, height, BackgroundTransform(focus.x, focus.y, pan.x, pan.y, zoom))
                }
            })
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.background(palette.background.copy(alpha = .9f)).padding(8.dp)) {
                Text(gameString(R.string.crop_hint), color = palette.text)
                if (background.failed) Text(gameString(R.string.background_error), color = palette.text)
            }
            Row(Modifier.fillMaxWidth().background(palette.background.copy(alpha = .9f)),
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = background::cancel, enabled = !background.busy) {
                    Text(gameString(R.string.cancel))
                }
                TextButton(onClick = background::save, enabled = !background.busy,
                    modifier = Modifier.testTag("saveBackground")) { Text(gameString(R.string.done)) }
            }
        }
    }
}
