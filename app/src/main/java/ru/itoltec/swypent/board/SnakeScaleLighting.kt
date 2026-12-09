package ru.itoltec.swypent.board

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal data class ScaleLight(
    val rgb: Int,
    val bearing: Float,
    val width: Float,
    val opacity: Float,
) {
    private val radians = Math.toRadians(bearing.toDouble())
    val boardX = cos(radians).toFloat()
    val boardY = sin(radians).toFloat()
}

internal data class ScaleFacet(
    val rgb: Int,
    val radius: Float,
    val opacity: Float,
    val spacing: Int,
    val useFill: Boolean = false,
)

internal data class SnakeLightingProfile(
    val key: ScaleLight,
    val fill: ScaleLight,
    val facet: ScaleFacet? = null,
)

// Bearings use Android board coordinates, with zero to the right and positive angles downward.
internal val snakeLightingProfiles = mapOf(
    "classic" to SnakeLightingProfile(
        ScaleLight(0xBEDFFF, -135f, .52f, .30f), ScaleLight(0x4B8EDD, 45f, .42f, .10f),
        ScaleFacet(0xBEDFFF, .21f, .28f, 4),
    ),
    "monokai" to SnakeLightingProfile(
        ScaleLight(0xE0EAAC, -140f, .76f, .19f), ScaleLight(0xA7D956, 175f, .62f, .08f),
        ScaleFacet(0xE0EAAC, .17f, .10f, 9),
    ),
    "gruvbox" to SnakeLightingProfile(
        ScaleLight(0xFFD087, 150f, .91f, .23f), ScaleLight(0xD98B45, 50f, .66f, .12f),
    ),
    "vscode" to SnakeLightingProfile(
        ScaleLight(0x79C2F5, -40f, .32f, .29f), ScaleLight(0x53C0A8, 180f, .38f, .12f),
        ScaleFacet(0x53C0A8, .16f, .23f, 5, useFill = true),
    ),
    "dracula" to SnakeLightingProfile(
        ScaleLight(0xBD93F9, -135f, .41f, .32f), ScaleLight(0x50FA7B, 45f, .29f, .15f),
        ScaleFacet(0x50FA7B, .18f, .33f, 7, useFill = true),
    ),
    "nord" to SnakeLightingProfile(
        ScaleLight(0xD9F3FF, -112f, .88f, .22f), ScaleLight(0x81B8D2, 0f, .54f, .08f),
        ScaleFacet(0xD9F3FF, .14f, .19f, 8),
    ),
    "solarized_light" to SnakeLightingProfile(
        ScaleLight(0xFFE7AE, -125f, .97f, .25f), ScaleLight(0x9BC7C0, 57f, .83f, .07f),
    ),
    "solarized_dark" to SnakeLightingProfile(
        ScaleLight(0xD4A56A, 145f, .43f, .28f), ScaleLight(0x44A6A1, -35f, .61f, .14f),
        ScaleFacet(0xD4A56A, .20f, .26f, 5),
    ),
    "github_light" to SnakeLightingProfile(
        ScaleLight(0xF8FCFF, -90f, 1.18f, .13f), ScaleLight(0x9FC6EF, 0f, .91f, .06f),
    ),
    "tokyo_night" to SnakeLightingProfile(
        ScaleLight(0x7DCFFF, -45f, .36f, .30f), ScaleLight(0xBB9AF7, 180f, .44f, .14f),
        ScaleFacet(0x7DCFFF, .19f, .24f, 4),
    ),
    "catppuccin" to SnakeLightingProfile(
        ScaleLight(0xF5C2E7, -128f, .81f, .21f), ScaleLight(0xB4BEFE, 34f, .74f, .12f),
        ScaleFacet(0xB4BEFE, .21f, .20f, 6, useFill = true),
    ),
    "synthwave_84" to SnakeLightingProfile(
        ScaleLight(0x03EDF9, 180f, .26f, .41f), ScaleLight(0xFF7EDB, 0f, .30f, .28f),
        ScaleFacet(0x72F1B8, .20f, .42f, 8),
    ),
)

private const val FIELD_FREQUENCY = .71f
private const val REFLECTION_SWEEP = .58f
private const val REFLECTION_BIAS = .16f
private const val MIN_ORIENTATION_GAIN = .39f
private const val FACET_THRESHOLD = .72f
private const val FACET_COUNT = 17
private const val FACET_STEP = .06f
private const val FACET_HALF_RANGE = .48f
private const val FACET_HASH = -1640531527
private const val FACET_HASH_SHIFT = 8
private const val FACET_DEPTH_SHIFT = 16
private const val SMOOTH_STEP_SCALE = 3f
private const val SWEEP_TRAVEL_MS = 2_800L
private const val SWEEP_PERIOD_MS = 3_600L
private const val SWEEP_MIN_RADIUS = .75f
private const val SWEEP_RADIUS_PER_CELL = .065f

/** A single light band in body-path coordinates, where zero is the head. */
internal class SnakeLightSweep {
    var active = false
        private set
    private var center = Float.NEGATIVE_INFINITY
    private var radius = SWEEP_MIN_RADIUS

    fun prepare(playedMs: Long, tailStation: Float, tileHalfLength: Float) {
        active = playedMs >= 0L
        val phase = playedMs % SWEEP_PERIOD_MS
        if (!active || phase >= SWEEP_TRAVEL_MS) {
            center = Float.NEGATIVE_INFINITY
            return
        }
        radius = SWEEP_MIN_RADIUS + tailStation * SWEEP_RADIUS_PER_CELL
        val progress = phase.toFloat() / SWEEP_TRAVEL_MS
        center = -radius + (tailStation + tileHalfLength + 2f * radius) * progress
    }

    fun reaches(station: Float, tileHalfLength: Float): Boolean = abs(station - center) < radius + tileHalfLength

    fun alphaAt(station: Float): Float = smoothStep(1f - abs(station - center) / radius)
}

/**
 * Draw-time workspace reused across scales. Pose uses continuous board-cell coordinates and the
 * existing canvas rotation. Samples use normalized scale-local coordinates before deformation;
 * draw the sampled colors on the same textured vertices so alpha and mesh edges stay aligned.
 */
internal class SnakeScaleLighting(val profile: SnakeLightingProfile) {
    val key = Reflection(profile.key)
    val fill = Reflection(profile.fill)
    private var facetX = 0f
    private var facetY = 0f
    private var facetGain = 0f

    fun prepare(boardX: Float, boardY: Float, angle: Float, anatomicalIndex: Int, atlasSlot: Int) {
        val radians = Math.toRadians(angle.toDouble())
        val sine = sin(radians).toFloat()
        val cosine = cos(radians).toFloat()
        key.prepare(boardX, boardY, sine, cosine)
        fill.prepare(boardX, boardY, sine, cosine)
        facetGain = 0f
        val facet = profile.facet ?: return
        val hash = (anatomicalIndex * FACET_HASH xor atlasSlot).toUInt()
        if (hash % facet.spacing.toUInt() != 0u) return
        facetX = (hash shr FACET_HASH_SHIFT).facetPosition()
        facetY = (hash shr FACET_DEPTH_SHIFT).facetPosition()
        val light = if (facet.useFill) fill else key
        val intensity = light.response(facetX, facetY)
        facetGain = facet.opacity * smoothStep((intensity - FACET_THRESHOLD) / (1f - FACET_THRESHOLD))
    }

    fun facetAlpha(x: Float, y: Float): Float {
        val facet = profile.facet
        if (facetGain == 0f || facet == null) return 0f
        val dx = x - facetX
        val dy = y - facetY
        val falloff = 1f - (dx * dx + dy * dy) / (facet.radius * facet.radius)
        return facetGain * smoothStep(falloff)
    }

    private fun UInt.facetPosition(): Float = (this % FACET_COUNT.toUInt()).toFloat() * FACET_STEP - FACET_HALF_RANGE

    internal class Reflection(private val light: ScaleLight) {
        private var localX = 0f
        private var localY = 0f
        private var center = 0f
        private var orientation = 0f
        private val inverseWidth = 1f / light.width

        fun prepare(boardX: Float, boardY: Float, sine: Float, cosine: Float) {
            localX = light.boardX * cosine + light.boardY * sine
            localY = light.boardY * cosine - light.boardX * sine
            val worldPosition = boardX * light.boardX + boardY * light.boardY
            center = REFLECTION_BIAS + REFLECTION_SWEEP * sin(worldPosition * FIELD_FREQUENCY)
            // The front-facing bevel catches more light as the scale turns toward the source.
            orientation = MIN_ORIENTATION_GAIN + (1f - MIN_ORIENTATION_GAIN) * ((1f - localY) / 2f)
        }

        fun alpha(x: Float, y: Float): Float = light.opacity * response(x, y)

        fun response(x: Float, y: Float): Float {
            val distance = abs(x * localX + y * localY - center)
            return orientation * smoothStep(1f - distance * inverseWidth)
        }
    }
}

private fun smoothStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (SMOOTH_STEP_SCALE - 2f * t)
}
