package ru.itoltec.swypent

import android.app.Application
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.SnakeVoice
import ru.itoltec.swypent.chatter.Topic
import ru.itoltec.swypent.chatter.SnakeNetwork
import kotlin.random.Random
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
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

    @Test fun voiceAndLanguageSurviveRecreationWithoutReplayingWords() = onMain {
        val model = game()
        assertFalse(model.chatter.enabled)
        model.options.setChatter(true)
        model.input.tap()
        assertSaid(Topic.FRUIT)
        val remaining = checkNotNull(model.game).stepMillis
        model.pause()
        assertNull(voice.speaking)
        model.options.switchLanguage()
        val restored = game(null)
        assertTrue(restored.chatter.enabled)
        assertEquals(GameLanguage.EN, restored.language)
        restored.resume()
        assertEquals("en", voice.language)
        assertNull(voice.speaking)
        assertEquals(model.game, restored.game)
        assertTrue(restored.input.turn(Direction.DOWN))
        time += remaining
        restored.simulation.advanceFrame()
        assertEquals(Cell(11, 5), restored.game?.body?.first())
        assertTrue(voice.speaking.orEmpty().any { it in 'a'..'z' })
        restored.onBackground()
        assertNull(voice.speaking)
    }

    @Test fun onlyAnExistingVoiceOptInEnablesSpeechAfterUpdate() = onMain {
        val preferences = GameStorage.preferences(app)
        preferences.edit { putString("snake_chatter", "TEXT") }
        val model = game()
        model.input.tap()
        assertFalse(model.chatter.enabled)
        assertNull(voice.language)
        preferences.edit { putString("snake_chatter", "VOICE") }
        assertTrue(game().chatter.enabled)
    }

    @Test fun disablingSpeechStopsItAndRespectsOtherAudioChoices() = onMain {
        val model = game()
        model.options.setSound(false)
        model.options.setVibration(false)
        val music = model.musicSelection
        model.options.setChatter(true)
        model.input.tap()
        assertSaid(Topic.FRUIT)
        model.options.setChatter(false)
        assertNull(voice.speaking)
        assertTrue(voice.released)
        model.input.tap()
        assertEquals(GameScreen.RECORD, model.screen)
        assertEquals(1, voice.lines.size)
        assertFalse(model.soundEnabled)
        assertFalse(model.vibrationEnabled)
        assertEquals(music, model.musicSelection)
    }

    @Test fun aConfirmedRecordGetsOnlyAPositiveLineAfterTheImpact() = onMain {
        val model = game(animated = true)
        model.options.setChatter(true)
        model.input.tap()
        model.input.tap()
        assertEquals(GameScreen.COLLISION, model.screen)
        assertNull(voice.speaking)
        time += 5_000
        model.simulation.advanceFrame()
        assertEquals(GameScreen.RECORD, model.screen)
        assertEquals(2, voice.lines.size)
        assertSaid(Topic.RECORD)
    }

    @Test fun losingWithoutARecordGetsOneSadLineAfterTheImpact() = onMain {
        val model = game(snack.copy(food = null), animated = true)
        model.options.setChatter(true)
        model.input.tap()
        model.input.tap()
        assertEquals(GameScreen.COLLISION, model.screen)
        assertTrue(voice.lines.isEmpty())
        time += 5_000
        model.simulation.advanceFrame()
        model.simulation.advanceFrame()
        assertEquals(GameScreen.GAME_OVER, model.screen)
        assertEquals(1, voice.lines.size)
        assertSaid(Topic.LOSS)
    }

    @Test fun tyingThePreviousBestIsALossEvenDuringTheFruitCooldown() = onMain {
        val first = game()
        first.input.tap()
        first.input.tap()
        assertEquals(GameScreen.RECORD, first.screen)
        val next = game()
        next.options.setChatter(true)
        next.input.tap()
        next.input.tap()
        assertEquals(GameScreen.GAME_OVER, next.screen)
        assertEquals(2, voice.lines.size)
        assertSaid(Topic.LOSS)
    }

    @Test fun backgroundDuringImpactNeverStartsAnEndOfRunLine() = onMain {
        val model = game(snack.copy(food = null), animated = true)
        model.options.setChatter(true)
        model.input.tap()
        model.input.tap()
        model.onBackground()
        model.onForeground()
        time += 5_000
        model.simulation.advanceFrame()
        assertTrue(voice.lines.isEmpty())
    }

    private fun assertSaid(topic: Topic) {
        assertEquals("ru", voice.language)
        val net = SnakeNetwork(app.assets.open("chatter/voice.bin").use { it.readBytes() })
        val lines = net.lines("ru", topic, Random(136)).toSet()
        assertTrue("Expected $topic, got ${voice.speaking}", voice.speaking.orEmpty() in lines)
        assertEquals(topic.pitch to topic.rate, voice.tone)
    }

    private class ProbeVoice : SnakeVoice {
        var language: String? = null
        var speaking: String? = null
        var tone: Pair<Float, Float>? = null
        var released = false
        val lines = mutableListOf<String>()
        override fun prepare(language: String) { this.language = language }
        override fun speak(text: String, pitch: Float, rate: Float) {
            speaking = text
            tone = pitch to rate
            lines += text
        }
        override fun stop() { speaking = null }
        override fun release() { released = true }
    }
}
