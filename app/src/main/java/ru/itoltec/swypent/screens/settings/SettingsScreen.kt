package ru.itoltec.swypent.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.MosaicShape
import ru.itoltec.swypent.audio.MAX_VIBRATION_STRENGTH
import ru.itoltec.swypent.chatter.ChatterMode
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.menu.LocalMenuSkin
import ru.itoltec.swypent.menu.MenuAlertDialog
import ru.itoltec.swypent.menu.MenuOutlinedButton
import ru.itoltec.swypent.menu.MenuRadioButton
import ru.itoltec.swypent.menu.MenuSliderThumb
import ru.itoltec.swypent.menu.MenuSliderTrack
import ru.itoltec.swypent.menu.MenuSwitch
import ru.itoltec.swypent.menu.MenuTextButton
import ru.itoltec.swypent.menu.ScreenArtHeader
import ru.itoltec.swypent.menu.SettingsDivider
import ru.itoltec.swypent.menu.ThemedCard
import ru.itoltec.swypent.menu.menuSliderColors
import ru.itoltec.swypent.menu.menuUiPalette
import ru.itoltec.swypent.session.GameViewModel

/** The four panels follow the approved settings reference while keeping real settings. */
@Composable
internal fun SettingsScreen(model: GameViewModel) {
    val palette = menuUiPalette()
    var confirmReset by remember { mutableStateOf(false) }
    val skin = LocalMenuSkin.current
    val gameplay = skin?.control ?: palette.piece(MosaicShape.I)
    val audio = skin?.control ?: palette.piece(MosaicShape.I)
    val appearance = skin?.role("settings") ?: lerp(palette.piece(MosaicShape.T), palette.piece(MosaicShape.Z), .35f)
    Column(Modifier.fillMaxSize().safeDrawingPadding()
        .verticalScroll(rememberScrollState())) {
        ScreenArtHeader(gameString(R.string.settings), gameString(R.string.settings_hint), model.navigation::menu)
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsPanel(gameString(R.string.gameplay), gameString(R.string.gameplay_hint),
                Icons.Outlined.SportsEsports, gameplay) {
                SettingsDivider(gameplay)
                StartingLevelSetting(model)
            }
            SettingsPanel(gameString(R.string.audio), gameString(R.string.audio_hint),
                Icons.AutoMirrored.Outlined.VolumeUp, audio) {
                MusicPicker(model)
                SettingsDivider(audio)
                SettingsToggle(gameString(R.string.effects), gameString(R.string.effects_hint), "sound",
                    model.soundEnabled, model.options::setSound)
                SettingsDivider(audio)
                SettingsToggle(gameString(R.string.vibration), gameString(R.string.vibration_hint), "vibration",
                    model.vibrationEnabled, model.options::setVibration)
                VibrationStrengthSetting(model)
                SettingsDivider(audio)
                ChatterSetting(model)
            }
            SettingsPanel(gameString(R.string.appearance), gameString(R.string.appearance_hint),
                Icons.Outlined.Palette, appearance) {
                RandomThemeSetting(model)
                PalettePicker(model)
            }
            SettingsPanel(gameString(R.string.background), gameString(R.string.background_hint),
                Icons.Outlined.Palette, appearance) {
                BackgroundPicker(model.background)
            }
            SettingsPanel(gameString(R.string.data), gameString(R.string.data_hint),
                Icons.Outlined.DeleteOutline,
                MaterialTheme.colorScheme.error) {
                MenuOutlinedButton(onClick = { confirmReset = true }, role = "destructive",
                    modifier = Modifier.fillMaxWidth()
                    .testTag("resetStatistics")) {
                    Text(gameString(R.string.reset_statistics))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirmReset) ResetStatisticsDialog(model, onDismiss = { confirmReset = false })
}

@Composable
private fun SettingsPanel(title: String, subtitle: String, icon: ImageVector, accent: Color,
    content: @Composable ColumnScope.() -> Unit) {
    val palette = menuUiPalette()
    ThemedCard(accent, Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                Column {
                    Text(title, color = LocalMenuSkin.current?.text ?: accent, fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2)
                    Text(subtitle, color = palette.muted, fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(6.dp))
            SettingsDivider(accent)
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun StartingLevelSetting(model: GameViewModel) {
    val sliderInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val mode = if (model.startingLevel == 1) gameString(R.string.mode_marathon) else gameString(R.string.mode_quick)
        SettingsLabel(gameString(R.string.starting_level, mode, model.startingLevel),
            gameString(R.string.starting_level_hint),
            subtitleMaxLines = Int.MAX_VALUE)
        Slider(value = model.startingLevel.toFloat(),
            interactionSource = sliderInteraction,
            colors = menuSliderColors(),
            thumb = { MenuSliderThumb(interactionSource = sliderInteraction) },
            track = { MenuSliderTrack(it) },
            onValueChange = { model.options.chooseStartingLevel(it.roundToInt()) },
            valueRange = GameRules.MIN_STARTING_LEVEL.toFloat()..GameRules.MAX_STARTING_LEVEL.toFloat(),
            steps = GameRules.MAX_STARTING_LEVEL - GameRules.MIN_STARTING_LEVEL - 1,
            modifier = Modifier.fillMaxWidth().testTag("startingLevel"))
        Text(gameString(R.string.next_level, GameRules.fruitsUntilNextLevel(0, model.startingLevel)),
            color = menuUiPalette().muted, fontSize = 11.sp)
    }
}

@Composable
private fun ChatterSetting(model: GameViewModel) {
    SettingsLabel(gameString(R.string.snake_chatter), gameString(R.string.chatter_hint), Int.MAX_VALUE)
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        ChatterMode.entries.forEach { choice ->
            val label = when (choice) {
                ChatterMode.OFF -> R.string.chatter_off
                ChatterMode.TEXT -> R.string.chatter_text
                ChatterMode.VOICE -> R.string.chatter_voice
            }
            val selected = model.chatter.mode == choice
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("chatter_$choice")
                .selectable(selected, role = Role.RadioButton, onClick = { model.options.chooseChatter(choice) }),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MenuRadioButton(selected, onClick = null)
                Text(gameString(label), color = menuUiPalette().text, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun RandomThemeSetting(model: GameViewModel) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("randomTheme")
        .toggleable(model.randomThemeEnabled, interactionSource = interaction, indication = null,
            role = Role.Switch, onValueChange = model.options::setRandomTheme),
        verticalAlignment = Alignment.CenterVertically) {
        Text(gameString(R.string.random_theme), Modifier.weight(1f), color = menuUiPalette().text,
            fontSize = 14.sp, fontWeight = FontWeight.Medium)
        MenuSwitch(model.randomThemeEnabled, onCheckedChange = null,
            modifier = Modifier.testTag("randomThemeBox"), interactionSource = interaction)
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun VibrationStrengthSetting(model: GameViewModel) {
    val sliderInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        SettingsLabel(gameString(R.string.vibration_strength, model.vibrationStrength),
            gameString(R.string.vibration_strength_hint))
        Slider(value = model.vibrationStrength.toFloat(),
            interactionSource = sliderInteraction,
            colors = menuSliderColors(),
            thumb = { MenuSliderThumb(interactionSource = sliderInteraction) },
            track = { MenuSliderTrack(it) },
            onValueChange = { model.options.setVibrationStrength(it.roundToInt()) },
            valueRange = 0f..MAX_VIBRATION_STRENGTH.toFloat(),
            modifier = Modifier.fillMaxWidth().testTag("vibrationStrength"))
    }
}

@Composable
private fun SettingsToggle(title: String, subtitle: String, tag: String, checked: Boolean,
    onChange: (Boolean) -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("${tag}Row")
        .clickable(interaction, indication = null) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { SettingsLabel(title, subtitle) }
        MenuSwitch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag),
            interactionSource = interaction)
    }
}

@Composable
internal fun SettingsLabel(title: String, subtitle: String, subtitleMaxLines: Int = 2) {
    val palette = menuUiPalette()
    Column(Modifier.fillMaxWidth()) {
        Text(title, color = palette.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(),
            fontWeight = FontWeight.Medium)
        Text(subtitle, color = palette.muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(),
            maxLines = subtitleMaxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ResetStatisticsDialog(model: GameViewModel, onDismiss: () -> Unit) {
    MenuAlertDialog(
        onDismissRequest = { onDismiss() },
        title = { Text(gameString(R.string.confirm_reset)) },
        text =
            { Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(gameString(R.string.reset_warning))
            } },
        confirmButton = {
            MenuTextButton(onClick = { model.statistics.resetStatistics(); onDismiss() },
                role = "destructive",
                modifier = Modifier.testTag("confirmResetStatistics")) {
                Text(gameString(R.string.reset_statistics))
            }
        },
        dismissButton = {
            MenuTextButton(onClick = { onDismiss() }, modifier = Modifier.testTag("cancelResetStatistics")) {
                Text(gameString(R.string.cancel))
            }
        }
    )
}
