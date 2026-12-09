package ru.itoltec.swypent.board

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.appearance.GamePalettes

class SnakeScaleLightingTest {
    @Test fun profilesCoverEveryPaletteAndDistinguishMatteFromNeon() {
        assertEquals(GamePalettes.all.map { it.id }.toSet(), snakeLightingProfiles.keys)
        val matte = snakeLightingProfiles.getValue("github_light")
        val neon = snakeLightingProfiles.getValue("synthwave_84")
        assertTrue(matte.key.width > neon.key.width)
        assertTrue(matte.key.opacity < neon.key.opacity)
        assertEquals(null, matte.facet)
        assertEquals(0x72F1B8, neon.facet?.rgb)
        assertTrue(neon.key.boardX < 0f && neon.fill.boardX > 0f)
    }

    @Test fun movingThroughFixedLightShiftsTheBandAcrossTheScale() {
        val lighting = lighting("classic")
        lighting.prepare(0f, 0f, 0f, 1, 0)
        assertTrue(lighting.key.alpha(-.23f, 0f) > lighting.key.alpha(.5f, 0f))
        lighting.prepare(4f, 0f, 0f, 1, 0)
        assertTrue(lighting.key.alpha(.5f, 0f) > lighting.key.alpha(-.23f, 0f))
    }

    @Test fun oppositeFacetsRespondDifferentlyAndSmallTurnsStayContinuous() {
        val lighting = lighting("synthwave_84")
        lighting.prepare(3f, 0f, -90f, 1, 0)
        val keyFacing = lighting.key.alpha(0f, .34f)
        val fillAway = lighting.fill.alpha(0f, .65f)
        lighting.prepare(3f, 0f, -89f, 1, 0)
        assertTrue(abs(keyFacing - lighting.key.alpha(0f, .34f)) < .01f)
        lighting.prepare(3f, 0f, 90f, 1, 0)
        assertTrue(keyFacing > lighting.key.alpha(0f, -.34f))
        assertTrue(fillAway < lighting.fill.alpha(0f, -.65f))
    }

    @Test fun glintsAreSparseAndRestoreExactlyAtTheSamePose() {
        val lighting = lighting("synthwave_84")
        val highlights = (1..48).map { index ->
            lighting.prepare(2f, 5f, -90f, index, 2)
            samples(lighting::facetAlpha)
        }
        val lit = highlights.indexOfFirst { sample -> sample.any { it > 0f } }
        assertTrue(lit >= 0)
        assertTrue(highlights.count { sample -> sample.any { it > 0f } } < highlights.size / 3)
        lighting.prepare(9f, 1f, 0f, 20, 1)
        lighting.prepare(2f, 5f, -90f, lit + 1, 2)
        assertArrayEquals(highlights[lit], samples(lighting::facetAlpha), 0f)
    }

    private fun lighting(id: String) = SnakeScaleLighting(snakeLightingProfiles.getValue(id))

    private fun samples(alpha: (Float, Float) -> Float) = FloatArray(121) { index ->
        alpha((index % 11 - 5) / 10f, (index / 11 - 5) / 10f)
    }
}
