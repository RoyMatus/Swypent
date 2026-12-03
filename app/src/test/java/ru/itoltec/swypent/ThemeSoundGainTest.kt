package ru.itoltec.swypent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gain routing and attenuation safety; these checks cannot assess perceived loudness. */
class ThemeSoundGainTest {
    @Test fun eventUsesItsOwnSampleGain() {
        val pair = ThemeSoundPair(R.raw.sfx_classic_collision, R.raw.sfx_classic_fruit, .4f, .2f)
        assertEquals(.4f, pair.volume(FeedbackEvent.COLLISION), 0f)
        assertEquals(.2f, pair.volume(FeedbackEvent.FRUIT), 0f)
    }

    @Test fun classicFruitUsesASofterGainThanCollision() {
        val pair = ThemeSounds.forPalette("classic")
        assertTrue(pair.volume(FeedbackEvent.FRUIT) < pair.volume(FeedbackEvent.COLLISION))
        assertTrue(pair.volume(FeedbackEvent.COLLISION) < .55f)
    }

    @Test fun everyThemeUsesFinitePositiveAttenuationOnly() {
        for (palette in GamePalettes.all) for (event in FeedbackEvent.entries) {
            val volume = ThemeSounds.forPalette(palette.id).volume(event)
            assertTrue("${palette.id}/$event", volume.isFinite() && volume > 0f && volume <= .55f)
        }
    }

    @Test fun unknownPaletteUsesClassicCalibrationForBothEvents() {
        for (event in FeedbackEvent.entries) {
            assertEquals(ThemeSounds.forPalette("classic").volume(event),
                ThemeSounds.forPalette("unknown-palette").volume(event), 0f)
        }
    }

    @Test fun invalidOrAmplifyingCalibrationIsRejected() {
        for (volume in listOf(0f, -.1f, .56f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) {
                ThemeSoundPair(R.raw.sfx_classic_collision, R.raw.sfx_classic_fruit, volume, .2f)
            }
            assertThrows(IllegalArgumentException::class.java) {
                ThemeSoundPair(R.raw.sfx_classic_collision, R.raw.sfx_classic_fruit, .2f, volume)
            }
        }
    }
}
