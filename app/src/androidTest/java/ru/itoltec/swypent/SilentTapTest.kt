package ru.itoltec.swypent

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.audio.FeedbackEvent
import ru.itoltec.swypent.audio.GameFeedback
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.session.GameViewModel

class SilentTapTest {
    @get:Rule val storage = IsolatedStorageRule()
    @Test fun ordinaryTapMovesWithoutPointsOrFeedback() {
        var calls = 0
        val feedback = object : GameFeedback {
            override fun play(event: FeedbackEvent, sound: Boolean, vibration: Boolean) { calls++ }
            override fun stop() = Unit
            override fun release() = Unit
        }
        val state = GameState(listOf(Cell(4, 8), Cell(3, 8), Cell(2, 8)))
        val app = ApplicationProvider.getApplicationContext<Application>()
        val m = GameViewModel(app, state, { 100L }, false, feedback = feedback)
        m.input.tap()
        assertEquals(Cell(5, 8), m.game!!.body.first())
        assertEquals(0L, m.game!!.score)
        assertEquals(0, calls)
    }
}
