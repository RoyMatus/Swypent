package ru.itoltec.swypent.audio

/** Game events that can trigger short sound and vibration effects. */
enum class FeedbackEvent { COLLISION, FRUIT }

/** Boundary between game rules and device effects; replaceable with a recorder in tests. */
interface GameFeedback {
    /** Prepares the selected palette's samples outside the event path, without playing an effect. */
    fun setPalette(id: String) = Unit
    /** Applies the global user intensity to every motor effect, including future effects. */
    fun setVibrationStrength(percent: Int) = Unit
    /** Plays only the sound and vibration enabled by user settings. */
    fun play(event: FeedbackEvent, sound: Boolean, vibration: Boolean)
    /** Starts the segment pops from the elapsed time of a new, sound-enabled impact. */
    fun playCollisionCascade(segmentCount: Int, elapsedMillis: () -> Long) = Unit
    /** Stops segment pops independently of the original contact cue. */
    fun stopCollisionCascade() = Unit
    /** Tests the motor with one pulse when vibration is explicitly enabled. */
    fun previewVibration() = Unit
    /** Stops vibration without muting any permitted sound. */
    fun stopVibration() = Unit
    /** Stops sound effects without cancelling vibration. */
    fun stopSound() = Unit
    /** Stops effects without scheduling a resume. */
    fun stop()
    /** Releases owned device resources when the model is destroyed. */
    fun release()
}

/** No-op implementation for rule and animation tests. */
object SilentFeedback : GameFeedback {
    /** Does not access the device. */
    override fun play(event: FeedbackEvent, sound: Boolean, vibration: Boolean) = Unit
    /** Owns no active effect to stop. */
    override fun stop() = Unit
    /** Owns no resources to release. */
    override fun release() = Unit
}
