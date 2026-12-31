package ru.itoltec.swypent

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.itoltec.swypent.audio.AndroidSnakeVoice
import ru.itoltec.swypent.audio.SpeechEngine

class AndroidSnakeVoiceTest {
    private val worker = Executors.newSingleThreadExecutor()
    private val engines = mutableListOf<RecordingEngine>()
    private val voice = AndroidSnakeVoice(worker) { callback ->
        RecordingEngine(callback).also(engines::add)
    }
    private val russian = candidate("ru", name = "ru-ru-x-dfc-local")
    private val english = candidate("en")

    @After fun release() {
        voice.release()
        assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS))
    }

    @Test fun missingNetworkAndUninstalledVoicesAreNeverSelected() {
        val options = listOf(emptySet(), setOf(english), setOf(candidate("ru", online = true, name = russian.name)),
            setOf(candidate("ru", missing = true, name = russian.name)))
        for (voices in options) {
            val engine = prepare("ru", voices)
            say("Skipped")
            assertTrue(engine.selections.isEmpty())
            assertTrue(engine.lines.isEmpty())
        }
    }

    @Test fun russianPrefersAVerifiedFeminineVoiceAndNeverSpeaksThroughAMaleDefault() {
        val male = candidate("ru", name = "ru-ru-x-ruf-local")
        val default = candidate("ru", name = "ru-RU-language")
        val alternate = candidate("ru", name = "ru-ru-x-rue-local")
        val other = candidate("ru", name = "ru-ru-x-ruc-local")
        val first = prepare("ru", setOf(male, default, alternate, other, russian))
        assertEquals(listOf(russian), first.selections)
        first.voice = male
        say("После переподключения")
        assertTrue(first.lines.isEmpty())
        val missing = prepare("ru", setOf(male, default, candidate("ru", name = "ru-ru-x-rud-local")))
        say("Только текст")
        assertTrue(missing.selections.isEmpty())
        val second = prepare("ru", setOf(male, alternate, other))
        assertEquals(listOf(alternate), second.selections)
        prepare("en", setOf(english))
        assertEquals(listOf(other), prepare("ru", setOf(other, default)).selections)
    }

    @Test fun playsOnlyNewLinesInThePreparedOfflineVoice() {
        voice.prepare("ru")
        voice.prepare("ru")
        flush()
        val engine = engines.single()
        say("Too early")
        voice.stop()
        val unknown = Voice("unknown", russian.locale, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, null)
        engine.voices = setOf(unknown, candidate("ru", online = true), candidate("ru", missing = true),
            english, russian)
        engine.initialized(true)
        flush()
        assertTrue(engine.lines.isEmpty())
        say("Хрум!")
        assertEquals(listOf(russian), engine.selections)
        assertEquals(listOf("Хрум!"), engine.lines)
        assertEquals(1.25f to 1.05f, engine.tone)
        engine.voice = candidate("ru", online = true)
        say("Stale voice")
        assertEquals(listOf("Хрум!"), engine.lines)
    }

    @Test fun failedInitializationSelectionOrSpeechNeverRetriesAnUtterance() {
        val failed = prepare("ru", setOf(russian), success = false)
        say("Init failure")
        assertTrue(failed.selections.isEmpty())
        val rejected = prepare("ru", setOf(russian), accept = false)
        say("Voice failure")
        assertTrue(rejected.lines.isEmpty())
        val engine = prepare("ru", setOf(russian))
        engine.rejectSpeech = true
        say("Failed once")
        val recovered = prepare("ru", setOf(russian))
        say("Current")
        assertEquals(listOf("Failed once"), engine.lines)
        assertEquals(listOf("Current"), recovered.lines)
    }

    @Test fun stopDropsPendingSpeechAndReleaseIgnoresLateCallbacks() {
        val engine = prepare("en", setOf(english))
        val gate = CountDownLatch(1)
        worker.execute { check(gate.await(10, TimeUnit.SECONDS)) }
        voice.speak("Queued", 1f, 1f)
        voice.stop()
        gate.countDown()
        flush()
        assertTrue(engine.lines.isEmpty())
        assertTrue(engine.stopped)
        voice.prepare("ru")
        flush()
        val pending = engines.last()
        voice.release()
        pending.initialized(true)
        voice.prepare("en")
        assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS))
        assertTrue(engines.all { it.closed })
        assertTrue(pending.selections.isEmpty())
    }

    @Test fun switchingLanguageWhileConnectingIgnoresTheOldCallback() {
        voice.prepare("ru")
        flush()
        val old = engines.single()
        old.voices = setOf(russian)
        val current = prepare("en", setOf(english, russian))
        old.initialized(true)
        say("New record!")
        assertTrue(old.closed)
        assertTrue(old.selections.isEmpty())
        assertEquals(listOf(english), current.selections)
        assertEquals(listOf("New record!"), current.lines)
    }

    private fun prepare(language: String, voices: Set<Voice>, success: Boolean = true,
        accept: Boolean = true): RecordingEngine {
        voice.prepare(language)
        flush()
        return engines.last().apply {
            this.voices = voices
            acceptSelection = accept
            initialized(success)
            flush()
        }
    }

    private fun say(text: String) {
        voice.speak(text, 1.25f, 1.05f)
        flush()
    }

    private fun flush() {
        worker.submit {}.get(10, TimeUnit.SECONDS)
    }

    private fun candidate(language: String, online: Boolean = false, missing: Boolean = false,
        name: String = "$language-$online-$missing") =
        Voice(name, Locale.forLanguageTag(language), Voice.QUALITY_NORMAL,
            Voice.LATENCY_NORMAL, online,
            if (missing) setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) else emptySet())

    private class RecordingEngine(val initialized: (Boolean) -> Unit) : SpeechEngine {
        override var voices = emptySet<Voice>()
        override var voice: Voice? = null
        var acceptSelection = true
        var rejectSpeech = false
        var stopped = false
        var closed = false
        val selections = mutableListOf<Voice>()
        val lines = mutableListOf<String>()
        var tone: Pair<Float, Float>? = null

        override fun select(candidate: Voice): Boolean {
            selections.add(candidate)
            voice = candidate
            return acceptSelection
        }

        override fun speak(text: String, pitch: Float, rate: Float): Boolean {
            lines.add(text)
            tone = pitch to rate
            return !rejectSpeech
        }

        override fun stop() { stopped = true }
        override fun shutdown() { closed = true }
    }
}
