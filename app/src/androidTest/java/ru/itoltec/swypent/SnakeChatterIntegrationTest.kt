package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.SnakeVoice
import ru.itoltec.swypent.chatter.ChatterMode
import ru.itoltec.swypent.chatter.Topic
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel

class SnakeChatterIntegrationTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val snack = GameState(listOf(Cell(10, 4), Cell(9, 4), Cell(8, 4)),
        food = Food(Cell(11, 4), Fruit.PEAR))
    private var time = 0L
    private val voice = ProbeVoice()
    private fun game(start: GameState? = snack, animated: Boolean = false) =
        GameViewModel(app, start, { time }, false, snakeVoice = { voice }, animationsEnabled = { animated })

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test fun modeAndLanguageSurviveRecreationWithoutReplayingWords() = onMain {
        val model = game()
        assertEquals(ChatterMode.OFF, model.chatter.mode)
        model.options.chooseChatter(ChatterMode.VOICE)
        model.input.tap()
        val caption = checkNotNull(model.chatter.line)
        assertEquals(Topic.FRUIT, caption.topic)
        assertEquals("ru", voice.language)
        assertEquals(caption.text, voice.speaking)
        val remaining = checkNotNull(model.game).stepMillis
        model.pause()
        assertNull(model.chatter.line)
        assertNull(voice.speaking)
        model.options.switchLanguage()
        val restored = game(null)
        assertEquals(ChatterMode.VOICE, restored.chatter.mode)
        assertEquals(GameLanguage.EN, restored.language)
        restored.resume()
        assertEquals("en", voice.language)
        assertNull(voice.speaking)
        assertEquals(model.game, restored.game)
        assertTrue(restored.input.turn(Direction.DOWN))
        time += remaining
        restored.simulation.advanceFrame()
        assertEquals(Cell(11, 5), restored.game?.body?.first())
        assertNotNull(voice.speaking)
        assertTrue(voice.speaking.orEmpty().any { it in 'a'..'z' })
        restored.onBackground()
        assertNull(voice.speaking)
        assertNull(restored.chatter.line)
    }

    @Test fun textOnlyAndOffRespectExistingAudioChoices() = onMain {
        val model = game()
        model.options.setSound(false)
        model.options.setVibration(false)
        val music = model.musicSelection
        model.options.chooseChatter(ChatterMode.TEXT)
        model.input.tap()
        assertNotNull(model.chatter.line)
        assertNull(voice.language)
        assertNull(voice.speaking)
        model.options.chooseChatter(ChatterMode.OFF)
        assertNull(model.chatter.line)
        model.input.tap()
        assertEquals(GameScreen.RECORD, model.screen)
        assertNull(model.chatter.line)
        assertFalse(model.soundEnabled)
        assertFalse(model.vibrationEnabled)
        assertEquals(music, model.musicSelection)
    }

    @Test fun onlyConfirmedRecordSpeaksAfterTheImpactAndMuteIsImmediate() = onMain {
        val model = game(animated = true)
        model.options.chooseChatter(ChatterMode.VOICE)
        model.input.tap()
        model.input.tap()
        assertEquals(GameScreen.COLLISION, model.screen)
        assertNull(model.chatter.line)
        assertNull(voice.speaking)
        time += 5_000
        model.simulation.advanceFrame()
        assertEquals(GameScreen.RECORD, model.screen)
        assertEquals(Topic.RECORD, model.chatter.line?.topic)
        assertEquals(model.chatter.line?.text, voice.speaking)
        model.options.chooseChatter(ChatterMode.OFF)
        assertNull(voice.speaking)
        assertNull(model.chatter.line)
        assertTrue(voice.released)
    }

    @Test fun collisionWithoutARecordDoesNotSpeakAndCannotBeMistakenForAWallTurn() = onMain {
        val model = game(snack.copy(food = null))
        model.options.chooseChatter(ChatterMode.VOICE)
        model.input.tap()
        model.input.tap()
        assertEquals(GameScreen.GAME_OVER, model.screen)
        assertNull(model.chatter.line)
        assertTrue(voice.lines.isEmpty())
    }

    private class ProbeVoice : SnakeVoice {
        var language: String? = null
        var speaking: String? = null
        var released = false
        val lines = mutableListOf<String>()
        override fun prepare(language: String) { this.language = language }
        override fun speak(text: String, pitch: Float, rate: Float) {
            speaking = text
            lines += text
        }
        override fun stop() { speaking = null }
        override fun release() { released = true }
    }
}
