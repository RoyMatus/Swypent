package ru.itoltec.swypent.chatter

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ru.itoltec.swypent.game.Cell
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.Fruit
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameState

class SnakeChatterTest {
    private var now = 0L
    private val engine = GameEngine(Random(136))
    private val edge = GameState(listOf(Cell(11, 3), Cell(10, 3), Cell(9, 3)))
    private val chatter = SnakeChatter(SnakeLines.parse(SAMPLES), Random(136)) { now }

    @Test fun onlyTurningAwayFromAnImminentWallCountsAsAnEscape() {
        val turn = edge.copy(turns = listOf(Direction.DOWN))
        assertEquals(Reaction.WALL, reactionToStep(turn, engine.step(turn)))
        assertNull(reactionToStep(edge, engine.step(edge)))
        val parallel = engine.step(turn)
        assertNull(reactionToStep(parallel, engine.step(parallel)))
    }

    @Test fun aVacatedTailIsSafeButBodyContactIsNotAPass() {
        val loop = GameState(listOf(Cell(1, 1), Cell(1, 2), Cell(2, 2), Cell(2, 1)),
            direction = Direction.UP, turns = listOf(Direction.RIGHT))
        assertEquals(Reaction.TAIL, reactionToStep(loop, engine.step(loop)))
        val blocked = loop.copy(body = loop.body + Cell(3, 1))
        assertNull(reactionToStep(blocked, engine.step(blocked)))
    }

    @Test fun growthTakesPrecedenceAndNeverAnnouncesARecord() {
        val turn = edge.copy(turns = listOf(Direction.DOWN), food = Food(Cell(11, 4), Fruit.PEAR))
        assertEquals(Reaction.FRUIT, reactionToStep(turn, engine.step(turn)))
    }

    @Test fun wallRemembersThePreviousEventWithoutRepeatingOldContext() {
        assertNotNull(chatter.react(Reaction.FRUIT))
        now += 5_000
        assertEquals(Topic.FRUIT_WALL, chatter.react(Reaction.WALL)?.topic)
        now += 5_000
        assertEquals(Topic.WALL_WALL, chatter.react(Reaction.WALL)?.topic)
        now += 60_000
        assertEquals(Topic.WALL, chatter.react(Reaction.WALL)?.topic)
    }

    @Test fun rapidEventsNeverQueueAndAConfirmedRecordCanInterrupt() {
        assertNotNull(chatter.react(Reaction.FRUIT))
        now += 20
        assertNull(chatter.react(Reaction.WALL))
        assertEquals(Topic.RECORD, chatter.react(Reaction.RECORD)?.topic)
        chatter.reset()
        assertEquals(Topic.WALL, chatter.react(Reaction.WALL)?.topic)
    }

    @Test fun generatesNovelLinesWithoutImmediateRepeats() {
        var last: String? = null
        repeat(30) {
            val text = checkNotNull(chatter.react(Reaction.TAIL)).text
            assertNotEquals(last, text)
            assertNotNull(text.takeUnless { it in SAMPLES })
            last = text
            now += 5_000
        }
    }

    private companion object {
        val SAMPLES = Topic.entries.joinToString("\n") {
            "${it.name}|Well hello tail!|Oh hello friend!|Why hello there!|So hello stranger!"
        }
    }
}
