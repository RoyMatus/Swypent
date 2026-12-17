package ru.itoltec.swypent.board

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.gameString

private const val BOARD_FRUIT_SPAN = 1.16f
private const val FRUIT_MANIFEST = "swypent_fruits/manifest.json"
private const val BOUNDS_LEFT_INDEX = 0
private const val BOUNDS_TOP_INDEX = 1
private const val BOUNDS_RIGHT_INDEX = 2
private const val BOUNDS_BOTTOM_INDEX = 3
private const val PIXEL_CENTER = .5f

/** The source bounds are half-open in pixels at alpha ≥8. */
internal data class BoardFruitSprite(
    @DrawableRes val drawable: Int,
    private val bounds: Rect,
    private val bitePixel: Offset,
    private val sourceSize: Size,
) {
    fun place(cell: Cell, pitch: Size): BoardFruitPlacement {
        val scale = minOf(pitch.width / bounds.width, pitch.height / bounds.height) * BOARD_FRUIT_SPAN
        val center = Offset(pitch.width * (cell.x + .5f), pitch.height * (cell.y + .5f))
        val centeredOrigin = center - bounds.center * scale
        val raster = IntSize((sourceSize.width * scale).roundToInt(), (sourceSize.height * scale).roundToInt())
        val origin = Offset(
            fitAxis(centeredOrigin.x, bounds.left, bounds.right, raster.width / sourceSize.width,
                pitch.width * BoardGeometry.WIDTH),
            fitAxis(centeredOrigin.y, bounds.top, bounds.bottom, raster.height / sourceSize.height,
                pitch.height * BoardGeometry.HEIGHT),
        )
        return BoardFruitPlacement(origin, raster)
    }

    fun bitePoint(cell: Cell, pitch: Size): Offset {
        val placement = place(cell, pitch)
        return placement.origin + Offset(
            bitePixel.x * placement.size.width / sourceSize.width,
            bitePixel.y * placement.size.height / sourceSize.height,
        )
    }
}

private fun fitAxis(centeredOrigin: Float, start: Float, end: Float, scale: Float, boardExtent: Float): Float {
    // Account for bitmap filtering so the first pixel center outside each edge samples transparent padding.
    val firstOrigin = ceil((PIXEL_CENTER - start) * scale - PIXEL_CENTER)
    val lastOrigin = floor(boardExtent.roundToInt() + PIXEL_CENTER - (end + PIXEL_CENTER) * scale)
    return centeredOrigin.roundToInt().toFloat().coerceIn(firstOrigin, lastOrigin)
}

internal data class BoardFruitPlacement(val origin: Offset, val size: IntSize)

internal class BoardFruitSprites private constructor(private val sprites: Map<String, Map<Fruit, BoardFruitSprite>>) {
    operator fun get(paletteId: String, fruit: Fruit): BoardFruitSprite =
        sprites.getValue(GamePalettes.find(paletteId).id).getValue(fruit)

    companion object {
        private var cached: BoardFruitSprites? = null

        @Synchronized
        fun load(resources: Resources): BoardFruitSprites = cached ?: resources.assets.open(FRUIT_MANIFEST)
            .bufferedReader(Charsets.UTF_8).use { read(resources, JSONObject(it.readText())) }
            .also { cached = it }

        private fun read(resources: Resources, manifest: JSONObject): BoardFruitSprites {
            val canvas = manifest.getJSONArray("canvas")
            val sourceSize = Size(canvas.getInt(0).toFloat(), canvas.getInt(1).toFloat())
            val themes = manifest.getJSONObject("themes")
            return BoardFruitSprites(GamePalettes.all.associate { palette ->
                val entries = checkNotNull(themes.optJSONObject(palette.id)?.optJSONObject("sprites")) {
                    "Missing sprites for ${palette.id} in $FRUIT_MANIFEST"
                }
                palette.id to Fruit.entries.associateWith { fruit ->
                    val key = fruit.name.lowercase()
                    val entry = checkNotNull(entries.optJSONObject(key)) {
                        "Missing ${palette.id}/$key in $FRUIT_MANIFEST"
                    }
                    val drawable = fruitDrawables.getValue(palette.id)[fruit.ordinal]
                    readSprite(resources, entry, drawable, sourceSize)
                }
            })
        }

        private fun readSprite(
            resources: Resources, entry: JSONObject, @DrawableRes drawable: Int, sourceSize: Size,
        ): BoardFruitSprite {
            val expectedName = entry.getString("drawable")
            check(resources.getResourceEntryName(drawable) == expectedName) {
                "Resource mapping differs from $FRUIT_MANIFEST for $expectedName"
            }
            val bounds = entry.getJSONArray("visibleBounds")
            val bite = entry.getJSONArray("bitePoint")
            return BoardFruitSprite(
                drawable,
                Rect(
                    bounds.getInt(BOUNDS_LEFT_INDEX).toFloat(), bounds.getInt(BOUNDS_TOP_INDEX).toFloat(),
                    bounds.getInt(BOUNDS_RIGHT_INDEX).toFloat(), bounds.getInt(BOUNDS_BOTTOM_INDEX).toFloat(),
                ),
                Offset(bite.getInt(0).toFloat(), bite.getInt(1).toFloat()),
                sourceSize,
            )
        }
    }
}

/** An overlay in the board's coordinate system. Grid and gameplay input belong to its parent. */
@Composable
internal fun BoardFruitArt(food: Food, sprite: BoardFruitSprite, cellSize: Size) {
    val bitmap = ImageBitmap.imageResource(sprite.drawable)
    val placement = sprite.place(food.cell, cellSize)
    val modifier = with(LocalDensity.current) {
        Modifier.absoluteOffset(placement.origin.x.toDp(), placement.origin.y.toDp())
            .size(placement.size.width.toDp(), placement.size.height.toDp())
            .testTag("food")
    }
    Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = AbsoluteAlignment.TopLeft) {
        Image(bitmap = bitmap, contentDescription = gameString(food.fruit.title), modifier = modifier)
    }
}

// Explicit references preserve these resources when release resource shrinking is enabled.
// Each list follows the stable Fruit.entries order. The manifest owns bounds and bite points.
private val fruitDrawables = mapOf(
    "classic" to listOf(
        R.drawable.board_fruit_classic_cherry,
        R.drawable.board_fruit_classic_banana,
        R.drawable.board_fruit_classic_grapes,
        R.drawable.board_fruit_classic_strawberry,
        R.drawable.board_fruit_classic_apple,
        R.drawable.board_fruit_classic_pear,
        R.drawable.board_fruit_classic_pineapple,
        R.drawable.board_fruit_classic_watermelon,
    ),
    "monokai" to listOf(
        R.drawable.board_fruit_monokai_cherry,
        R.drawable.board_fruit_monokai_banana,
        R.drawable.board_fruit_monokai_grapes,
        R.drawable.board_fruit_monokai_strawberry,
        R.drawable.board_fruit_monokai_apple,
        R.drawable.board_fruit_monokai_pear,
        R.drawable.board_fruit_monokai_pineapple,
        R.drawable.board_fruit_monokai_watermelon,
    ),
    "gruvbox" to listOf(
        R.drawable.board_fruit_gruvbox_cherry,
        R.drawable.board_fruit_gruvbox_banana,
        R.drawable.board_fruit_gruvbox_grapes,
        R.drawable.board_fruit_gruvbox_strawberry,
        R.drawable.board_fruit_gruvbox_apple,
        R.drawable.board_fruit_gruvbox_pear,
        R.drawable.board_fruit_gruvbox_pineapple,
        R.drawable.board_fruit_gruvbox_watermelon,
    ),
    "vscode" to listOf(
        R.drawable.board_fruit_vscode_cherry,
        R.drawable.board_fruit_vscode_banana,
        R.drawable.board_fruit_vscode_grapes,
        R.drawable.board_fruit_vscode_strawberry,
        R.drawable.board_fruit_vscode_apple,
        R.drawable.board_fruit_vscode_pear,
        R.drawable.board_fruit_vscode_pineapple,
        R.drawable.board_fruit_vscode_watermelon,
    ),
    "dracula" to listOf(
        R.drawable.board_fruit_dracula_cherry,
        R.drawable.board_fruit_dracula_banana,
        R.drawable.board_fruit_dracula_grapes,
        R.drawable.board_fruit_dracula_strawberry,
        R.drawable.board_fruit_dracula_apple,
        R.drawable.board_fruit_dracula_pear,
        R.drawable.board_fruit_dracula_pineapple,
        R.drawable.board_fruit_dracula_watermelon,
    ),
    "nord" to listOf(
        R.drawable.board_fruit_nord_cherry,
        R.drawable.board_fruit_nord_banana,
        R.drawable.board_fruit_nord_grapes,
        R.drawable.board_fruit_nord_strawberry,
        R.drawable.board_fruit_nord_apple,
        R.drawable.board_fruit_nord_pear,
        R.drawable.board_fruit_nord_pineapple,
        R.drawable.board_fruit_nord_watermelon,
    ),
    "solarized_light" to listOf(
        R.drawable.board_fruit_solarized_light_cherry,
        R.drawable.board_fruit_solarized_light_banana,
        R.drawable.board_fruit_solarized_light_grapes,
        R.drawable.board_fruit_solarized_light_strawberry,
        R.drawable.board_fruit_solarized_light_apple,
        R.drawable.board_fruit_solarized_light_pear,
        R.drawable.board_fruit_solarized_light_pineapple,
        R.drawable.board_fruit_solarized_light_watermelon,
    ),
    "solarized_dark" to listOf(
        R.drawable.board_fruit_solarized_dark_cherry,
        R.drawable.board_fruit_solarized_dark_banana,
        R.drawable.board_fruit_solarized_dark_grapes,
        R.drawable.board_fruit_solarized_dark_strawberry,
        R.drawable.board_fruit_solarized_dark_apple,
        R.drawable.board_fruit_solarized_dark_pear,
        R.drawable.board_fruit_solarized_dark_pineapple,
        R.drawable.board_fruit_solarized_dark_watermelon,
    ),
    "github_light" to listOf(
        R.drawable.board_fruit_github_light_cherry,
        R.drawable.board_fruit_github_light_banana,
        R.drawable.board_fruit_github_light_grapes,
        R.drawable.board_fruit_github_light_strawberry,
        R.drawable.board_fruit_github_light_apple,
        R.drawable.board_fruit_github_light_pear,
        R.drawable.board_fruit_github_light_pineapple,
        R.drawable.board_fruit_github_light_watermelon,
    ),
    "tokyo_night" to listOf(
        R.drawable.board_fruit_tokyo_night_cherry,
        R.drawable.board_fruit_tokyo_night_banana,
        R.drawable.board_fruit_tokyo_night_grapes,
        R.drawable.board_fruit_tokyo_night_strawberry,
        R.drawable.board_fruit_tokyo_night_apple,
        R.drawable.board_fruit_tokyo_night_pear,
        R.drawable.board_fruit_tokyo_night_pineapple,
        R.drawable.board_fruit_tokyo_night_watermelon,
    ),
    "catppuccin" to listOf(
        R.drawable.board_fruit_catppuccin_cherry,
        R.drawable.board_fruit_catppuccin_banana,
        R.drawable.board_fruit_catppuccin_grapes,
        R.drawable.board_fruit_catppuccin_strawberry,
        R.drawable.board_fruit_catppuccin_apple,
        R.drawable.board_fruit_catppuccin_pear,
        R.drawable.board_fruit_catppuccin_pineapple,
        R.drawable.board_fruit_catppuccin_watermelon,
    ),
    "synthwave_84" to listOf(
        R.drawable.board_fruit_synthwave_84_cherry,
        R.drawable.board_fruit_synthwave_84_banana,
        R.drawable.board_fruit_synthwave_84_grapes,
        R.drawable.board_fruit_synthwave_84_strawberry,
        R.drawable.board_fruit_synthwave_84_apple,
        R.drawable.board_fruit_synthwave_84_pear,
        R.drawable.board_fruit_synthwave_84_pineapple,
        R.drawable.board_fruit_synthwave_84_watermelon,
    ),
)
