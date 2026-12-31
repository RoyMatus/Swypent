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

internal enum class ChatterMode { OFF, TEXT, VOICE }

/** Transient commentary belongs to the current session. Only the player's mode is persisted. */
internal class ChatterController(
    private val context: Context,
    private val preferences: SharedPreferences,
    private val clock: () -> Long,
    private val createVoice: () -> SnakeVoice
) {
    var mode by mutableStateOf(restoreMode())
        private set
    var line by mutableStateOf<Remark?>(null)
        private set

    private var voice: SnakeVoice? = null
    private var generator: SnakeChatter? = null
    private var loadedLanguage: GameLanguage? = null

    private fun restoreMode(): ChatterMode {
        val saved = preferences.getString(MODE_KEY, null)
        return ChatterMode.entries.find { it.name == saved } ?: ChatterMode.OFF
    }

    fun select(selection: ChatterMode, language: GameLanguage) {
        if (selection == mode) return
        mode = selection
        preferences.edit { putString(MODE_KEY, selection.name) }
        if (selection != ChatterMode.VOICE) release()
        prepare(language)
    }

    /** Do file I/O and build the word graphs outside the movement loop. */
    fun prepare(language: GameLanguage) {
        silence()
        if (mode == ChatterMode.OFF) return
        val code = language.locale.language
        if (loadedLanguage != language) {
            val source = context.assets.open("chatter/$code.txt").bufferedReader().use { it.readText() }
            generator = SnakeChatter(SnakeLines.parse(source), Random(System.nanoTime()), clock)
            loadedLanguage = language
        }
        if (mode == ChatterMode.VOICE) {
            val speaker = voice ?: createVoice().also { voice = it }
            speaker.prepare(code)
        }
    }

    fun step(previous: GameState, next: GameState, at: Long) {
        if (mode == ChatterMode.OFF || clock() - at > MAX_STEP_AGE_MS) return
        reactionToStep(previous, next)?.let(::announce)
    }

    fun announce(event: Reaction) {
        if (mode == ChatterMode.OFF) return
        val remark = generator?.react(event) ?: return
        line = remark
        voice?.speak(remark.text, remark.topic.pitch, remark.topic.rate)
    }

    fun silence() {
        line = null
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
        const val MAX_STEP_AGE_MS = 300L
    }
}
