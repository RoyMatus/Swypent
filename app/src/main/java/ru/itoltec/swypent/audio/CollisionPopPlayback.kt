package ru.itoltec.swypent.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/** Owns the one-shot segment pops independently of the initial contact sound. */
internal class CollisionPopPlayback(private val attributes: AudioAttributes) {
    private var activeTrack: AudioTrack? = null
    private var cachedWaveform: Pair<Int, ShortArray>? = null
    private var released = false

    /**
     * Call once when the live impact starts, on the same thread that owns the collision.
     * elapsedMillis reads the collision clock again after the PCM has reached AudioTrack.
     */
    fun play(segmentCount: Int, elapsedMillis: () -> Long) {
        if (released) return
        stop()
        val samples = waveform(segmentCount)
        try {
            val track = createTrack(samples.size)
            activeTrack = track
            if (!startAtElapsedPosition(track, samples, elapsedMillis)) stop()
        } catch (failure: IllegalStateException) {
            playbackFailed(failure)
        } catch (failure: UnsupportedOperationException) {
            playbackFailed(failure)
        }
    }

    fun stop() {
        activeTrack?.release()
        activeTrack = null
    }

    fun release() {
        released = true
        stop()
        cachedWaveform = null
    }

    private fun waveform(segmentCount: Int): ShortArray {
        val cached = cachedWaveform
        if (cached?.first == segmentCount) return cached.second
        val samples = SegmentPopWaveform.build(segmentCount)
        cachedWaveform = segmentCount to samples
        return samples
    }

    private fun createTrack(sampleCount: Int): AudioTrack {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setSampleRate(SegmentPopWaveform.SAMPLE_RATE)
            .build()
        return AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sampleCount * Short.SIZE_BYTES)
            .build()
    }

    private fun startAtElapsedPosition(track: AudioTrack, samples: ShortArray, elapsedMillis: () -> Long): Boolean {
        val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
        check(written == samples.size) { "Collision PCM write returned $written for ${samples.size} samples" }
        val elapsed = elapsedMillis().coerceAtLeast(0L)
        val durationMillis = samples.size * MILLIS_PER_SECOND / SegmentPopWaveform.SAMPLE_RATE
        if (elapsed >= durationMillis) return false

        val frame = (elapsed * SegmentPopWaveform.SAMPLE_RATE / MILLIS_PER_SECOND).toInt()
        check(frame == 0 || track.setPlaybackHeadPosition(frame) == AudioTrack.SUCCESS) {
            "Cannot align collision PCM to frame $frame"
        }
        track.play()
        return true
    }

    private fun playbackFailed(failure: RuntimeException) {
        stop()
        Log.w(TAG, "Cannot play the collision segment pops", failure)
    }

    private companion object {
        const val TAG = "CollisionPopPlayback"
        const val MILLIS_PER_SECOND = 1000L
    }
}
