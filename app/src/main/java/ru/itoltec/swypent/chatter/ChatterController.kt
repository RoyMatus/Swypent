package ru.itoltec.swypent.chatter

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.random.Random
import ru.itoltec.swypent.GameLanguage
import ru.itoltec.swypent.audio.SnakeVoice
import ru.itoltec.swypent.game.GameState

/** Only a previous voice opt-in enables speech. A text-only preference must stay silent. */
internal class ChatterController(
    private val context: Context,
    private val preferences: SharedPreferences,
    private val clock: () -> Long,
    private val createVoice: () -> SnakeVoice,
    private val runResult: () -> Boolean
) {
    var enabled by mutableStateOf(preferences.getString(MODE_KEY, null) == VOICE)
        private set

    private val network by lazy {
        SnakeNetwork(context.assets.open("chatter/voice.bin").use { it.readBytes() })
    }
    private var voice: SnakeVoice? = null
    private var generator: SnakeChatter? = null
    private var loadedLanguage: GameLanguage? = null

    fun select(value: Boolean, language: GameLanguage) {
        if (value == enabled) return
        enabled = value
        preferences.edit { if (value) putString(MODE_KEY, VOICE) else remove(MODE_KEY) }
        if (value) prepare(language) else release()
    }

    /** Load the local weights outside the movement loop. */
    fun prepare(language: GameLanguage) {
        if (!enabled) return
        silence()
        val code = language.locale.language
        if (loadedLanguage != language) {
            generator = SnakeChatter(network, code, Random(System.nanoTime()), clock, runResult)
            loadedLanguage = language
        }
        val speaker = voice ?: createVoice().also { voice = it }
        speaker.prepare(code)
    }

    fun step(previous: GameState, next: GameState, at: Long) {
        if (!enabled || clock() - at > MAX_STEP_AGE_MS) return
        reactionToStep(previous, next)?.let(::announce)
    }

    fun announce(event: Reaction) {
        val speaker = voice ?: return
        val remark = generator?.react(event) ?: return
        speaker.speak(remark.text, remark.topic.pitch, remark.topic.rate)
    }

    fun silence() {
        voice?.stop()
        generator?.reset()
    }

    fun release() {
        silence()
        voice?.release()
        voice = null
    }

    private companion object {
        const val MODE_KEY = "snake_chatter"
        const val VOICE = "VOICE"
        const val MAX_STEP_AGE_MS = 300L
    }
}
