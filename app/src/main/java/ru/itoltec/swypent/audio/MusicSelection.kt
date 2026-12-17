package ru.itoltec.swypent.audio

import androidx.annotation.StringRes
import ru.itoltec.swypent.R

/** Stable IDs and names for the seven full tracks. */
enum class Song(val id: String, @param:StringRes @get:StringRes val title: Int, val resource: Int) {
    KALINKA("kalinka", R.string.song_kalinka, R.raw.kalinka),
    KAMARINSKAYA("kamarinskaya", R.string.song_kamarinskaya, R.raw.kamarinskaya),
    BARYNYA("barynya", R.string.song_barynya, R.raw.barynya),
    SVETIT("svetit_mesyat", R.string.song_svetit, R.raw.svetit_mesyat),
    VO_SADU("vo_sadu", R.string.song_vo_sadu,
        R.raw.vo_sadu),
    TREPAK("trepak", R.string.song_trepak, R.raw.trepak),
    SUGAR_PLUM("sugar_plum", R.string.song_sugar_plum, R.raw.sugar_plum)
}

/** Persisted music selection, independent of a temporary player pause. */
sealed class MusicSelection(val id: String, @param:StringRes @get:StringRes val title: Int) {
    /** Disables music playback without affecting game sound effects. */
    data object Off : MusicSelection("off", R.string.off)
    /** Plays all bundled tracks in rounds with randomized order. */
    data object ShuffleAll : MusicSelection("shuffle", R.string.shuffle)
    /** Plays one selected [song] instead of the full shuffled playlist. */
    data class Track(val song: Song) : MusicSelection(song.id, song.title)

    companion object {
        val all: List<MusicSelection> get() = listOf(Off, ShuffleAll) + Song.entries.map(::Track)
        /** Restores the new setting or preserves the meaning of the old on/off flag. */
        fun restore(id: String?, legacyEnabled: Boolean): MusicSelection =
            all.firstOrNull { it.id == id } ?: if (legacyEnabled) ShuffleAll else Off
    }
}
