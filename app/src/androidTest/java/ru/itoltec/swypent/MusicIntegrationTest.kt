package ru.itoltec.swypent

import android.app.Application
import android.media.MediaPlayer
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.MenuTheme
import ru.itoltec.swypent.audio.MusicMode
import ru.itoltec.swypent.audio.MusicPlayback
import ru.itoltec.swypent.audio.MusicSelection
import ru.itoltec.swypent.audio.Song
import ru.itoltec.swypent.session.GameViewModel

class MusicIntegrationTest {
    @get:Rule val storage = IsolatedStorageRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test fun gameplayAndMenuPauseAndOffDriveIndependentModes() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val playback = ModeRecorder()
            val model = GameViewModel(app, null, { 0L }, false, musicPlayback = playback)
            model.onForeground()
            assertEquals(MusicMode.MENU, playback.currentMode)
            model.newGame()
            assertEquals(MusicMode.GAME, playback.currentMode)
            model.pause()
            assertEquals(MusicMode.MENU, playback.currentMode)
            model.resume()
            model.options.chooseMusic(MusicSelection.Track(Song.TREPAK))
            assertEquals(MusicSelection.Track(Song.TREPAK), playback.selected)
            assertEquals(MusicMode.GAME, playback.currentMode)
            model.onBackground()
            assertEquals(MusicMode.SILENT, playback.currentMode)
            model.onForeground()
            assertEquals(MusicMode.MENU, playback.currentMode)
            model.options.chooseMusic(MusicSelection.Off)
            model.resume()
            assertEquals(MusicMode.SILENT, playback.currentMode)
        }
    }

    @Test fun packagedAudioContainsSevenPlayableTracksAndSeparateMenuAndFanfare() {
        val samples = MenuTheme.render(app)
        assertTrue(samples.size >= MenuTheme.SAMPLE_RATE * MenuTheme.CHANNELS)
        assertTrue(samples.any { it != 0f })
        assertEquals(7, Song.entries.size)
        for (resource in Song.entries.map(Song::resource) + R.raw.record_fanfare) {
            val player = requireNotNull(MediaPlayer.create(app, resource))
            try { assertTrue(player.duration > 0) } finally { player.release() }
        }
    }

    private class ModeRecorder : MusicPlayback {
        var currentMode = MusicMode.SILENT
            private set
        var selected: MusicSelection = MusicSelection.Off
            private set
        override fun select(selection: MusicSelection) { this.selected = selection }
        override fun setPlaying(enabled: Boolean) { currentMode = if (enabled) MusicMode.GAME else MusicMode.SILENT }
        override fun setMode(next: MusicMode) { currentMode = next }
        override fun release() = Unit
    }
}
