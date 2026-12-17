package ru.itoltec.swypent.game

import androidx.annotation.StringRes
import ru.itoltec.swypent.R

/** Historical result metadata only; new games use the single Marathon curve. */
enum class Difficulty(val id: String, @param:StringRes @get:StringRes val title: Int) {
    EASY("easy", R.string.difficulty_easy), MEDIUM("medium", R.string.difficulty_medium),
    HARD("hard", R.string.difficulty_hard);

    companion object {
        fun find(id: String?): Difficulty? = entries.firstOrNull { it.id == id }
    }
}
