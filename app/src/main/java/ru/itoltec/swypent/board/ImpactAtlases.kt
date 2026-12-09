package ru.itoltec.swypent.board

import android.content.res.Resources
import org.json.JSONObject
import ru.itoltec.swypent.R

internal data class ImpactAtlasFrame(val srcX: Int, val srcY: Int, val width: Int, val height: Int)

/** The destination uses board-cell units relative to contact, with +X along the attempted move. */
internal class ImpactAtlasClip(
    val drawableRes: Int,
    val leftCells: Float,
    val topCells: Float,
    val widthCells: Float,
    val heightCells: Float,
    private val intervalMs: Int,
    val durationMs: Int,
    private val frames: List<ImpactAtlasFrame>
) {
    fun sampleIndex(elapsedMs: Long): Int? =
        if (elapsedMs >= 0 && elapsedMs < durationMs) (elapsedMs / intervalMs).toInt() else null

    fun frameAt(elapsedMs: Long): ImpactAtlasFrame? = sampleIndex(elapsedMs)?.let(frames::get)
}

/** Holds immutable metadata only. The renderer loads the active clip's drawable separately. */
internal class ImpactAtlases private constructor(private val clips: Map<String, Map<String, ImpactAtlasClip>>) {
    fun clip(themeId: String, kindId: String): ImpactAtlasClip =
        (clips[themeId] ?: clips.getValue("classic")).getValue(kindId)

    companion object {
        private val resourcePairs = mapOf(
            "classic" to (R.drawable.impact_classic_wall to R.drawable.impact_classic_self),
            "monokai" to (R.drawable.impact_monokai_wall to R.drawable.impact_monokai_self),
            "gruvbox" to (R.drawable.impact_gruvbox_wall to R.drawable.impact_gruvbox_self),
            "vscode" to (R.drawable.impact_vscode_wall to R.drawable.impact_vscode_self),
            "dracula" to (R.drawable.impact_dracula_wall to R.drawable.impact_dracula_self),
            "nord" to (R.drawable.impact_nord_wall to R.drawable.impact_nord_self),
            "solarized_light" to (R.drawable.impact_solarized_light_wall to R.drawable.impact_solarized_light_self),
            "solarized_dark" to (R.drawable.impact_solarized_dark_wall to R.drawable.impact_solarized_dark_self),
            "github_light" to (R.drawable.impact_github_light_wall to R.drawable.impact_github_light_self),
            "tokyo_night" to (R.drawable.impact_tokyo_night_wall to R.drawable.impact_tokyo_night_self),
            "catppuccin" to (R.drawable.impact_catppuccin_wall to R.drawable.impact_catppuccin_self),
            "synthwave_84" to (R.drawable.impact_synthwave_84_wall to R.drawable.impact_synthwave_84_self)
        )
        private var cached: ImpactAtlases? = null

        /** Call outside the draw loop. The bundled manifest is read once per process. */
        @Synchronized
        fun load(resources: Resources): ImpactAtlases = cached ?: resources.assets
            .open("swypent_impact/atlases.json").bufferedReader(Charsets.UTF_8).use {
                read(JSONObject(it.readText()))
            }.also { cached = it }

        private fun read(manifest: JSONObject): ImpactAtlases {
            val atlasEntries = manifest.getJSONArray("clips")
            val pitch = manifest.getInt("pixelsPerCell").toFloat()
            val interval = manifest.getInt("frameIntervalMs")
            val duration = manifest.getInt("durationMs")
            val clips = mutableMapOf<String, MutableMap<String, ImpactAtlasClip>>()
            for (index in 0 until atlasEntries.length()) {
                val entry = atlasEntries.getJSONObject(index)
                val theme = entry.getString("theme")
                val kind = entry.getString("kind")
                val ids = resourcePairs.getValue(theme)
                val drawable = when (kind) {
                    "wall" -> ids.first
                    "self" -> ids.second
                    else -> error("Unknown Swypent impact kind: $kind")
                }
                require(entry.getString("drawable") == "impact_${theme}_$kind")
                val contact = entry.getJSONArray("contactInTilePx")
                val tile = entry.getJSONArray("tileSizePx")
                val samples = entry.getJSONArray("frames")
                val frames = List(samples.length()) { i ->
                    val sample = samples.getJSONObject(i)
                    require(sample.getInt("atMs") == i * interval)
                    val rect = sample.getJSONArray("srcXYWH")
                    ImpactAtlasFrame(rect.getInt(0), rect.getInt(1), rect.getInt(2), rect.getInt(3))
                }
                val clip = ImpactAtlasClip(drawable, -contact.getInt(0) / pitch, -contact.getInt(1) / pitch,
                    tile.getInt(0) / pitch, tile.getInt(1) / pitch, interval, duration, frames)
                require(clips.getOrPut(theme) { mutableMapOf() }.put(kind, clip) == null)
            }
            require(clips.keys == resourcePairs.keys && clips.values.all { it.keys == setOf("wall", "self") })
            return ImpactAtlases(clips)
        }
    }
}
