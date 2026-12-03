// Preserve the authored pose equations and contact branches from the ticket #6 handoff.
@file:Suppress("MagicNumber", "ReturnCount")

package ru.itoltec.swypent

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

internal enum class CollisionImpactKind(val id: String) { WALL("wall"), SELF("self") }

/** Cell units in board coordinates. Positive Y is down. */
internal data class ImpactPoint(val x: Float, val y: Float)
internal data class ImpactHeadPose(val offset: ImpactPoint, val forwardScale: Float, val acrossScale: Float)
internal data class ImpactScalePose(val offset: ImpactPoint, val rgbGain: Float = 1f)

/** Transient presentation data, captured once from a real, just-executed engine step. */
internal class CollisionImpactPose private constructor(
    val kind: CollisionImpactKind,
    val heading: Direction,
    val struckIndex: Int?,
    private val headCell: Cell,
    private val contactForward: Float,
) {
    /** Convert a vector in atlas coordinates (+X toward the obstacle) to board coordinates. */
    fun orient(forward: Float, across: Float) = ImpactPoint(
        heading.dx * forward - heading.dy * across,
        heading.dy * forward + heading.dx * across,
    )

    /** Pivot for the FX sheet. Measured from the board's top-left corner in cells. */
    val anchor: ImpactPoint = ImpactPoint(
        headCell.x + .5f + heading.dx * contactForward,
        headCell.y + .5f + heading.dy * contactForward,
    )

    /** Actual v2 nose reach after uniform visible-ink fitting in a rectangular grid. */
    fun noseReach(themeId: String, cellWidth: Float, cellHeight: Float): Float {
        require(cellWidth > 0f && cellHeight > 0f)
        val (inkWidth, inkHeight) = headInkSizes[themeId] ?: headInkSizes.getValue("classic")
        val vertical = heading.dx == 0
        val forwardPitch = if (vertical) cellHeight else cellWidth
        val acrossPitch = if (vertical) cellWidth else cellHeight
        val scale = minOf(1.5f * forwardPitch / inkHeight, 1.5f * acrossPitch / inkWidth)
        return inkHeight * scale / (2f * forwardPitch)
    }

    /** Center offset relative to the committed head. The failed move is never added. */
    fun head(elapsedMs: Long, noseReach: Float): ImpactHeadPose {
        val t = elapsedMs.coerceAtLeast(0L) / 1000.0
        val wall = kind == CollisionImpactKind.WALL
        val squash = hump(t, if (wall) .185 else .13)
        val recoil = hump(t - .072, if (wall) .36 else .25)
        val forward = 1.0 - (if (wall) .25 else .15) * squash + .055 * recoil
        val across = 1.0 + (if (wall) .13 else .09) * squash - .035 * recoil
        val contactPose = contactForward - noseReach * forward - (if (wall) .31 else .17) * recoil
        val offset = contactPose * (1.0 - smooth((t - .27) / .32))
        val lift = if (wall) 0.0 else -.045 * recoil
        return ImpactHeadPose(orient(offset.toFloat(), lift.toFloat()), forward.toFloat(), across.toFloat())
    }

    /** Head-first body index. Keep the existing part, rotation, texture and draw order. */
    fun armor(index: Int, elapsedMs: Long): ImpactScalePose {
        require(index > 0)
        val t = elapsedMs.coerceAtLeast(0L) / 1000.0
        val target = struckIndex
        if (target == null) {
            if (index > 3) return rest
            val impulse = hump(t - (index - 1) * .043, .24)
            return ImpactScalePose(orient((-.115 * impulse / index).toFloat(), 0f))
        }
        val distance = abs(index - target)
        val u = t - distance * .065
        if (distance > 4 || u <= 0.0 || u >= .52) return rest
        val impulse = sin(PI * u / .115) * exp(-6.9 * u) * minOf(1.0, u / .027) *
            (1.0 - smooth((u - .38) / .14))
        val forward = .28 * .66.pow(distance) * impulse
        val across = .04 * (index - target).compareTo(0) * impulse
        val gain = if (index == target) 1.0 + .26 * hump(u, .25) else 1.0
        return ImpactScalePose(orient(forward.toFloat(), across.toFloat()), gain.toFloat())
    }

    companion object {
        private val rest = ImpactScalePose(ImpactPoint(0f, 0f))

        /** A successful final growth can also set gameOver. Only a rejected move retains the body. */
        fun fromStep(before: GameState, after: GameState): CollisionImpactPose? {
            if (before.gameOver || !after.gameOver || before.body != after.body) return null
            val heading = before.turns.firstOrNull() ?: before.direction
            val head = before.body.first()
            val target = head.move(heading)
            if (!BoardGeometry.contains(target)) {
                return CollisionImpactPose(CollisionImpactKind.WALL, heading, null, head, .5f)
            }
            val index = before.body.indexOf(target)
            if (index < 1) return null
            val near = armorNearEdge(before.body, index, heading)
            return CollisionImpactPose(CollisionImpactKind.SELF, heading, index, head, 1f + near + .025f)
        }

        // Tight alpha >= 8 bounds from the #5 canonical UP heads, in source pixels (width, height).
        private val headInkSizes = mapOf(
            "classic" to (217 to 256), "monokai" to (232 to 256), "gruvbox" to (226 to 256),
            "vscode" to (217 to 256), "dracula" to (256 to 253), "nord" to (232 to 256),
            "solarized_light" to (245 to 256), "solarized_dark" to (237 to 256),
            "github_light" to (225 to 256), "tokyo_night" to (245 to 256),
            "catppuccin" to (233 to 255), "synthwave_84" to (252 to 256),
        )

        // Tight alpha >= 128 bounds shared by all 84 #5 theme/column combinations per row.
        // Order is left, top, right-exclusive, bottom-exclusive on a 192 px tile.
        private val straight = intArrayOf(40, 8, 152, 183)
        private val rearLeft = intArrayOf(9, 8, 145, 149)
        private val rearRight = intArrayOf(47, 8, 183, 149)
        private val tail = intArrayOf(43, 8, 149, 160)

        private fun armorNearEdge(body: List<Cell>, i: Int, incoming: Direction): Float {
            val center = body[i]
            val fx = body[i - 1].x - center.x
            val fy = body[i - 1].y - center.y
            val rear = body.getOrNull(i + 1)
            val bounds = if (rear == null) tail else {
                val side = (rear.x - center.x) * -fy + (rear.y - center.y) * fx
                when { side < 0 -> rearLeft; side > 0 -> rearRight; else -> straight }
            }
            val localX = -fy * incoming.dx + fx * incoming.dy
            val localY = -fx * incoming.dx - fy * incoming.dy
            val signed = when {
                localX > 0 -> bounds[0] - 96
                localX < 0 -> 96 - bounds[2]
                localY > 0 -> bounds[1] - 96
                else -> 96 - bounds[3]
            }
            return signed / 128f
        }

        private fun smooth(t: Double): Double {
            val u = t.coerceIn(0.0, 1.0)
            return u * u * (3 - 2 * u)
        }

        private fun hump(t: Double, duration: Double): Double =
            if (t <= 0.0 || t >= duration) 0.0 else sin(PI * t / duration).pow(2)
    }
}
