package ru.itoltec.swypent.chatter

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private var record = false
    private var resultCalls = 0
    private val chatter = SnakeChatter(
        SnakeNetwork(File("src/main/assets/chatter/voice.bin").readBytes()), "ru", Random(136), { now }
    ) {
        resultCalls++
        record
    }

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
        assertEquals(0, resultCalls)
        record = true
        assertEquals(Topic.RECORD, chatter.react(Reaction.END)?.topic)
        assertEquals(1, resultCalls)
        chatter.reset()
        assertEquals(Topic.WALL, chatter.react(Reaction.WALL)?.topic)
    }

    @Test fun aLossInterruptsFruitButNeverRepeatsTheLastFarewellOnRestart() {
        assertNotNull(chatter.react(Reaction.FRUIT))
        val first = checkNotNull(chatter.react(Reaction.END))
        assertEquals(Topic.LOSS, first.topic)
        chatter.reset()
        assertNotEquals(first.text, chatter.react(Reaction.END)?.text)
    }

    @Test fun recentPunchlinesDoNotRepeatEvenWithDifferentOpenings() {
        val endings = ArrayDeque<String>()
        repeat(60) {
            val text = checkNotNull(chatter.react(Reaction.TAIL)).text
            val ending = text.split(' ').takeLast(2).joinToString(" ")
            assertFalse(ending in endings)
            if (endings.size == 5) endings.removeFirst()
            endings.addLast(ending)
            now += 5_000
        }
    }
}
