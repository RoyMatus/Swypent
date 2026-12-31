package ru.itoltec.swypent.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Speech is optional. The displayed line never waits for a service or a result callback. */
internal interface SnakeVoice {
    fun prepare(language: String)
    fun speak(text: String, pitch: Float, rate: Float)
    fun stop()
    fun release()
}

/** Serializes calls to the external engine off the game thread, including initialization and disposal. */
internal class AndroidSnakeVoice(
    private val worker: ExecutorService,
    private val connect: ((Boolean) -> Unit) -> SpeechEngine
) : SnakeVoice {
    constructor(context: Context) : this(Executors.newSingleThreadExecutor(),
        { initialized -> PlatformSpeech(context.applicationContext, initialized) })

    @Volatile private var current: VoiceSession? = null
    @Volatile private var revision = 0L
    private var released = false

    @Synchronized override fun prepare(language: String) {
        val previous = current
        if (released || (previous?.language == language && previous.ready != false)) return
        val session = VoiceSession(language)
        current = session
        worker.execute {
            previous?.close()
            if (session === current) {
                session.engine = runCatching { connect { initialized(session, it) } }.getOrNull()
                if (session.engine == null) session.ready = false
            }
        }
    }

    // Some engines report failure before the constructor returns. Queue selection behind construction.
    @Synchronized private fun initialized(session: VoiceSession, success: Boolean) {
        if (session === current) worker.execute {
            if (session === current) session.ready = success && session.selectOfflineVoice()
        }
    }

    @Synchronized override fun speak(text: String, pitch: Float, rate: Float) {
        val session = current?.takeIf { it.ready == true } ?: return
        val request = ++revision
        worker.execute {
            if (session === current && request == revision) {
                session.play(text, pitch, rate) { session === current && request == revision }
            }
        }
    }

    @Synchronized override fun stop() {
        val session = current ?: return
        revision++
        worker.execute { session.stop() }
    }

    @Synchronized override fun release() {
        if (released) return
        released = true
        val session = current
        current = null
        worker.execute { session?.close() }
        worker.shutdown()
    }
}

// Android Voice has no gender field. These installed Russian voices were auditioned on device.
// The generic language alias can silently resolve to a male speaker, including after a reconnect.
private val russianVoices = listOf("ru-ru-x-dfc-local", "ru-ru-x-rue-local", "ru-ru-x-ruc-local")

/** Only the worker touches the engine. A null readiness value means initialization is pending. */
private class VoiceSession(val language: String) {
    @Volatile var ready: Boolean? = null
    var engine: SpeechEngine? = null

    private fun Voice.isLocalMatch() = locale.language == language && !isNetworkConnectionRequired &&
        features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == false &&
        (language != "ru" || name in russianVoices)

    fun selectOfflineVoice(): Boolean = runCatching {
        val service = engine ?: return@runCatching false
        val choices = service.voices.filter { it.isLocalMatch() }.sortedWith(
            compareBy<Voice> { russianVoices.indexOf(it.name) }
                .thenByDescending { it.quality }.thenBy { it.latency }.thenByDescending { it.name }
        )
        choices.any { service.select(it) && service.voice?.isLocalMatch() == true }
    }.getOrDefault(false)

    fun play(text: String, pitch: Float, rate: Float, stillCurrent: () -> Boolean) {
        // A service reconnect may have restored a different default voice.
        val played = runCatching {
            val service = engine
            service?.voice?.isLocalMatch() == true && stillCurrent() && service.speak(text, pitch, rate)
        }.getOrDefault(false)
        if (!played && stillCurrent()) ready = false
    }

    fun stop() { runCatching { engine?.stop() } }

    fun close() {
        stop()
        runCatching { engine?.shutdown() }
        engine = null
    }
}

internal interface SpeechEngine {
    val voices: Set<Voice>
    val voice: Voice?
    fun select(candidate: Voice): Boolean
    fun speak(text: String, pitch: Float, rate: Float): Boolean
    fun stop()
    fun shutdown()
}

private class PlatformSpeech(context: Context, initialized: (Boolean) -> Unit) : SpeechEngine {
    private val tts = TextToSpeech(context) { initialized(it == TextToSpeech.SUCCESS) }
    override val voices: Set<Voice> get() = tts.voices.orEmpty()
    override val voice: Voice? get() = tts.voice

    override fun select(candidate: Voice) = tts.setVoice(candidate) == TextToSpeech.SUCCESS

    // Queue acceptance is not playback success. Even late failures leave the original text visible,
    // with no waiting line, replay or alternative synthesis path.
    override fun speak(text: String, pitch: Float, rate: Float): Boolean =
        tts.setPitch(pitch) == TextToSpeech.SUCCESS &&
            tts.setSpeechRate(rate) == TextToSpeech.SUCCESS &&
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "snake") == TextToSpeech.SUCCESS

    override fun stop() { tts.stop() }
    override fun shutdown() { tts.shutdown() }
}
