package ru.itoltec.swypent.screens.records

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import org.json.JSONObject
import ru.itoltec.swypent.R

internal enum class RecordPart(val manifestName: String) {
    TITLE("title"), SCORE("score"), FIELD("field"), PRIMARY("primary"), SECONDARY("secondary"),
    ROW("row"), ROW_BEST("rowBest")
}

internal data class RecordLayout(val contentTop: Float, val artBottom: Float, val sideInset: Float)

internal data class RecordTypography(val heading: FontFamily, val score: FontFamily, val button: FontFamily,
    val body: FontFamily)

internal data class RecordDrawables(@DrawableRes val newRecord: Int, @DrawableRes val allRecords: Int,
    private val chrome: List<Int>) {
    @DrawableRes fun surface(part: RecordPart): Int = chrome[part.ordinal]
}

internal data class RecordScreenTheme(
    val id: String,
    val drawables: RecordDrawables,
    val layout: RecordLayout,
    val typography: RecordTypography,
    val outerBackground: Color,
    val visibleInk: Color,
    private val inks: Map<RecordPart, Color>,
) {
    fun ink(part: RecordPart): Color = inks.getValue(part)
}

private const val RECORD_MANIFEST = "swypent_records/manifest.json"

internal fun loadRecordScreenTheme(resources: Resources, paletteId: String): RecordScreenTheme {
    val manifest = resources.assets.open(RECORD_MANIFEST).bufferedReader().use { JSONObject(it.readText()) }
    val themes = manifest.getJSONObject("themes")
    val id = if (themes.has(paletteId)) paletteId else manifest.getString("classicId")
    val theme = themes.getJSONObject(id)
    val layout = theme.getJSONObject("layout")
    val fonts = theme.getJSONObject("font")
    val colors = theme.getJSONObject("colors")
    return RecordScreenTheme(
        id = id,
        drawables = recordDrawables.getValue(id),
        layout = RecordLayout(layout.getDouble("contentTop").toFloat(), layout.getDouble("artBottom").toFloat(),
            layout.getDouble("sideInset").toFloat()),
        typography = RecordTypography(recordFont(fonts.getString("heading")), recordFont(fonts.getString("score")),
            recordFont(fonts.getString("button")), recordFont(fonts.getString("body"))),
        outerBackground = theme.readColor("outerBackground"),
        visibleInk = theme.readColor("visibleInk"),
        inks = RecordPart.entries.associateWith { colors.getJSONObject(it.manifestName).readColor("ink") },
    )
}

private fun JSONObject.readColor(key: String) = Color(android.graphics.Color.parseColor(getString(key)))

private fun recordFont(name: String): FontFamily = FontFamily(Font(when (name) {
    "record_mono_bold" -> R.font.record_mono_bold
    "record_sans_bold" -> R.font.record_sans_bold
    "record_sans_condensed" -> R.font.record_sans_condensed
    "record_sans_heavy_italic" -> R.font.record_sans_heavy_italic
    "record_sans_italic" -> R.font.record_sans_italic
    "record_sans_regular" -> R.font.record_sans_regular
    "record_serif_display" -> R.font.record_serif_display
    "record_serif_italic" -> R.font.record_serif_italic
    else -> error("Unknown record-screen font: $name")
}))

// IDs are explicit so both record images and their vector surfaces survive release resource shrinking.
private val recordDrawables = mapOf(
    "classic" to RecordDrawables(
        R.drawable.record_classic_new_record,
        R.drawable.record_classic_all_records,
        listOf(
            R.drawable.record_classic_title,
            R.drawable.record_classic_score,
            R.drawable.record_classic_field,
            R.drawable.record_classic_primary,
            R.drawable.record_classic_secondary,
            R.drawable.record_classic_row,
            R.drawable.record_classic_row_best,
        ),
    ),
    "monokai" to RecordDrawables(
        R.drawable.record_monokai_new_record,
        R.drawable.record_monokai_all_records,
        listOf(
            R.drawable.record_monokai_title,
            R.drawable.record_monokai_score,
            R.drawable.record_monokai_field,
            R.drawable.record_monokai_primary,
            R.drawable.record_monokai_secondary,
            R.drawable.record_monokai_row,
            R.drawable.record_monokai_row_best,
        ),
    ),
    "gruvbox" to RecordDrawables(
        R.drawable.record_gruvbox_new_record,
        R.drawable.record_gruvbox_all_records,
        listOf(
            R.drawable.record_gruvbox_title,
            R.drawable.record_gruvbox_score,
            R.drawable.record_gruvbox_field,
            R.drawable.record_gruvbox_primary,
            R.drawable.record_gruvbox_secondary,
            R.drawable.record_gruvbox_row,
            R.drawable.record_gruvbox_row_best,
        ),
    ),
    "vscode" to RecordDrawables(
        R.drawable.record_vscode_new_record,
        R.drawable.record_vscode_all_records,
        listOf(
            R.drawable.record_vscode_title,
            R.drawable.record_vscode_score,
            R.drawable.record_vscode_field,
            R.drawable.record_vscode_primary,
            R.drawable.record_vscode_secondary,
            R.drawable.record_vscode_row,
            R.drawable.record_vscode_row_best,
        ),
    ),
    "dracula" to RecordDrawables(
        R.drawable.record_dracula_new_record,
        R.drawable.record_dracula_all_records,
        listOf(
            R.drawable.record_dracula_title,
            R.drawable.record_dracula_score,
            R.drawable.record_dracula_field,
            R.drawable.record_dracula_primary,
            R.drawable.record_dracula_secondary,
            R.drawable.record_dracula_row,
            R.drawable.record_dracula_row_best,
        ),
    ),
    "nord" to RecordDrawables(
        R.drawable.record_nord_new_record,
        R.drawable.record_nord_all_records,
        listOf(
            R.drawable.record_nord_title,
            R.drawable.record_nord_score,
            R.drawable.record_nord_field,
            R.drawable.record_nord_primary,
            R.drawable.record_nord_secondary,
            R.drawable.record_nord_row,
            R.drawable.record_nord_row_best,
        ),
    ),
    "solarized_light" to RecordDrawables(
        R.drawable.record_solarized_light_new_record,
        R.drawable.record_solarized_light_all_records,
        listOf(
            R.drawable.record_solarized_light_title,
            R.drawable.record_solarized_light_score,
            R.drawable.record_solarized_light_field,
            R.drawable.record_solarized_light_primary,
            R.drawable.record_solarized_light_secondary,
            R.drawable.record_solarized_light_row,
            R.drawable.record_solarized_light_row_best,
        ),
    ),
    "solarized_dark" to RecordDrawables(
        R.drawable.record_solarized_dark_new_record,
        R.drawable.record_solarized_dark_all_records,
        listOf(
            R.drawable.record_solarized_dark_title,
            R.drawable.record_solarized_dark_score,
            R.drawable.record_solarized_dark_field,
            R.drawable.record_solarized_dark_primary,
            R.drawable.record_solarized_dark_secondary,
            R.drawable.record_solarized_dark_row,
            R.drawable.record_solarized_dark_row_best,
        ),
    ),
    "github_light" to RecordDrawables(
        R.drawable.record_github_light_new_record,
        R.drawable.record_github_light_all_records,
        listOf(
            R.drawable.record_github_light_title,
            R.drawable.record_github_light_score,
            R.drawable.record_github_light_field,
            R.drawable.record_github_light_primary,
            R.drawable.record_github_light_secondary,
            R.drawable.record_github_light_row,
            R.drawable.record_github_light_row_best,
        ),
    ),
    "tokyo_night" to RecordDrawables(
        R.drawable.record_tokyo_night_new_record,
        R.drawable.record_tokyo_night_all_records,
        listOf(
            R.drawable.record_tokyo_night_title,
            R.drawable.record_tokyo_night_score,
            R.drawable.record_tokyo_night_field,
            R.drawable.record_tokyo_night_primary,
            R.drawable.record_tokyo_night_secondary,
            R.drawable.record_tokyo_night_row,
            R.drawable.record_tokyo_night_row_best,
        ),
    ),
    "catppuccin" to RecordDrawables(
        R.drawable.record_catppuccin_new_record,
        R.drawable.record_catppuccin_all_records,
        listOf(
            R.drawable.record_catppuccin_title,
            R.drawable.record_catppuccin_score,
            R.drawable.record_catppuccin_field,
            R.drawable.record_catppuccin_primary,
            R.drawable.record_catppuccin_secondary,
            R.drawable.record_catppuccin_row,
            R.drawable.record_catppuccin_row_best,
        ),
    ),
    "synthwave_84" to RecordDrawables(
        R.drawable.record_synthwave_84_new_record,
        R.drawable.record_synthwave_84_all_records,
        listOf(
            R.drawable.record_synthwave_84_title,
            R.drawable.record_synthwave_84_score,
            R.drawable.record_synthwave_84_field,
            R.drawable.record_synthwave_84_primary,
            R.drawable.record_synthwave_84_secondary,
            R.drawable.record_synthwave_84_row,
            R.drawable.record_synthwave_84_row_best,
        ),
    ),
)
