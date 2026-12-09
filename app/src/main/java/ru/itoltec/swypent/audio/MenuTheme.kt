package ru.itoltec.swypent.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import ru.itoltec.swypent.R

/** Reads the bundled 48 kHz stereo PCM loop without padding. */
internal object MenuTheme {
    const val SAMPLE_RATE = 48_000
    const val CHANNELS = 2
    private const val WAV_HEADER_BYTES = 44
    private const val PCM_MAX = 32768f

    fun render(context: Context): FloatArray =
        context.resources.openRawResource(R.raw.menu_melody_loop).use { decode(it.readBytes()) }

    internal fun decode(wave: ByteArray): FloatArray {
        require(wave.size >= WAV_HEADER_BYTES)
        val header = ByteBuffer.wrap(wave).order(ByteOrder.LITTLE_ENDIAN)
        val dataSize = wave.size - WAV_HEADER_BYTES
        require(header.int == RIFF && header.int == wave.size - RIFF_HEADER_REMAINDER &&
            header.int == WAVE && header.int == FORMAT_TAG && header.int == PCM_FORMAT_BYTES)
        require(header.short.toInt() == PCM_FORMAT && header.short.toInt() == CHANNELS &&
            header.int == SAMPLE_RATE && header.int == SAMPLE_RATE * FRAME_BYTES &&
            header.short.toInt() == FRAME_BYTES && header.short.toInt() == Short.SIZE_BITS)
        require(header.int == DATA_TAG && header.int == dataSize && dataSize > 0 && dataSize % FRAME_BYTES == 0)
        return FloatArray(dataSize / Short.SIZE_BYTES) { header.short / PCM_MAX }
    }

    private const val RIFF = 0x46464952
    private const val WAVE = 0x45564157
    private const val FORMAT_TAG = 0x20746d66
    private const val DATA_TAG = 0x61746164
    private const val RIFF_HEADER_REMAINDER = 8
    private const val PCM_FORMAT_BYTES = 16
    private const val PCM_FORMAT = 1
    private const val FRAME_BYTES = CHANNELS * Short.SIZE_BYTES
}

/** Prepared menu playback can be handed from its worker to the main-thread music owner. */
internal interface MenuPlayback {
    fun play()
    fun pause()
    fun release()
}

/** Static PCM loop owned by GameMusic; pause/play retain the current loop position. */
internal class MenuThemePlayer private constructor(private val track: AudioTrack) : MenuPlayback {
    override fun play() {
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
    }

    override fun pause() {
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
    }

    override fun release() = track.release()

    companion object {
        fun create(context: Context, attributes: AudioAttributes): MenuThemePlayer {
            val samples = MenuTheme.render(context)
            val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(MenuTheme.SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
            val track = AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * Float.SIZE_BYTES).build()
            var initialized = false
            try {
                check(track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING) == samples.size) {
                    "Unable to initialize the menu music buffer"
                }
                check(track.setLoopPoints(0, samples.size / MenuTheme.CHANNELS, -1) == AudioTrack.SUCCESS)
                val player = MenuThemePlayer(track)
                initialized = true
                return player
            } finally {
                if (!initialized) track.release()
            }
        }
    }
}
