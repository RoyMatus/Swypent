package ru.itoltec.swypent.audio

import androidx.annotation.RawRes
import ru.itoltec.swypent.R

private const val MAX_EFFECT_VOLUME = .55f
private const val DEFAULT_EFFECT_VOLUME = .45f

/** Prepared, level-matched collision/fruit cues. Unknown themes use Classic. */
internal object ThemeSounds {
    private val pairs = mapOf(
        "classic" to ThemeSoundPair(R.raw.sfx_classic_collision, R.raw.sfx_classic_fruit),
        "monokai" to ThemeSoundPair(R.raw.sfx_monokai_collision, R.raw.sfx_monokai_fruit),
        "gruvbox" to ThemeSoundPair(R.raw.sfx_gruvbox_collision, R.raw.sfx_gruvbox_fruit),
        "vscode" to ThemeSoundPair(R.raw.sfx_vscode_collision, R.raw.sfx_vscode_fruit),
        "dracula" to ThemeSoundPair(R.raw.sfx_dracula_collision, R.raw.sfx_dracula_fruit),
        "nord" to ThemeSoundPair(R.raw.sfx_nord_collision, R.raw.sfx_nord_fruit),
        "solarized_light" to ThemeSoundPair(R.raw.sfx_solarized_light_collision, R.raw.sfx_solarized_light_fruit),
        "solarized_dark" to ThemeSoundPair(R.raw.sfx_solarized_dark_collision, R.raw.sfx_solarized_dark_fruit),
        "github_light" to ThemeSoundPair(R.raw.sfx_github_light_collision, R.raw.sfx_github_light_fruit),
        "tokyo_night" to ThemeSoundPair(R.raw.sfx_tokyo_night_collision, R.raw.sfx_tokyo_night_fruit),
        "catppuccin" to ThemeSoundPair(R.raw.sfx_catppuccin_collision, R.raw.sfx_catppuccin_fruit),
        "synthwave_84" to ThemeSoundPair(R.raw.sfx_synthwave_84_collision, R.raw.sfx_synthwave_84_fruit)
    )

    fun forPalette(id: String): ThemeSoundPair = pairs[id] ?: pairs.getValue("classic")
}

internal data class ThemeSoundPair(@param:RawRes val collision: Int, @param:RawRes val fruit: Int,
    private val collisionVolume: Float = DEFAULT_EFFECT_VOLUME,
    private val fruitVolume: Float = DEFAULT_EFFECT_VOLUME) {
    init {
        require(collisionVolume.isFinite() && collisionVolume > 0f && collisionVolume <= MAX_EFFECT_VOLUME)
        require(fruitVolume.isFinite() && fruitVolume > 0f && fruitVolume <= MAX_EFFECT_VOLUME)
    }

    fun volume(event: FeedbackEvent): Float = when (event) {
        FeedbackEvent.COLLISION -> collisionVolume
        FeedbackEvent.FRUIT -> fruitVolume
    }
}
