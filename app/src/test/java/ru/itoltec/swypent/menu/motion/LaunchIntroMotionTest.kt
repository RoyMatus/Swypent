package ru.itoltec.swypent.menu.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.audio.HapticPulse

/** Проверяет порядок стадий заставки и точное завершение каждой траектории. */
class LaunchIntroMotionTest {
    /** Полосы заканчивают раньше надписи, а кнопки ждут сборки всех кубиков. */
    @Test fun piecesSettleBeforeButtonsAppear() {
        repeat(40) {
            assertEquals(0f, LaunchIntroMotion.stripeProgress(0, it, 40))
            assertEquals(1f, LaunchIntroMotion.stripeProgress(1100, it, 40))
        }
        repeat(300) {
            assertEquals(0f, LaunchIntroMotion.cubeProgress(449, it))
            assertEquals(1f, LaunchIntroMotion.cubeProgress(2650, it))
        }
        assertEquals(0f, LaunchIntroMotion.buttonsAlpha(2699))
        assertEquals(.5f, LaunchIntroMotion.buttonsAlpha(2850))
        assertEquals(1f, LaunchIntroMotion.buttonsAlpha(3000))
        assertEquals(1f, LaunchIntroMotion.fallProgress(1f))
        assertTrue((0..100).map { LaunchIntroMotion.cubeProgress(1500, it) }.distinct().size > 30)
    }

    @Test fun approachAndWordmarkMeetTheFinalMenuFrame() {
        assertEquals(0f, LaunchIntroMotion.approachProgress(0))
        assertTrue(LaunchIntroMotion.approachProgress(1000) in 0f..1f)
        assertEquals(1f, LaunchIntroMotion.approachProgress(2000))
        assertEquals(0f, LaunchIntroMotion.wordmarkReveal(1549))
        assertEquals(1f, LaunchIntroMotion.wordmarkReveal(2550))
    }

    /** Fruit, manual steps and the settings preview use independent pulses. */
    @Test fun fruitPulseHasShortFallback() {
        assertEquals(128, HapticPulse.Drop.amplitude)
        assertEquals(70L, HapticPulse.Drop.durationFor(true))
        assertEquals(35L, HapticPulse.Drop.durationFor(false))
        assertEquals(HapticPulse(105, 127, 53), HapticPulse.Clear)
        assertEquals(HapticPulse(100, 220), HapticPulse.Preview)
        assertEquals(53L, HapticPulse.Clear.durationFor(false))
        assertEquals(HapticPulse(70, 64, 18), HapticPulse.Drop.softened())
        assertEquals(HapticPulse(105, 64, 27), HapticPulse.Clear.softened())
        assertEquals(HapticPulse(220, 64, 55), HapticPulse.clear(220).softened())
        assertEquals(HapticPulse(100, 110, 50), HapticPulse.Preview.softened())
        assertEquals(HapticPulse(220, 128, 110), HapticPulse(220, 255).softened())
    }
}
