package ru.itoltec.swypent.chatter

import kotlin.random.Random
import ru.itoltec.swypent.game.BoardGeometry
import ru.itoltec.swypent.game.GameState

private const val CONTENT_PITCH = 1.15f
private const val CONTENT_RATE = .85f
private const val STARTLED_PITCH = 1.55f
private const val STARTLED_RATE = 1.35f
private const val NEUTRAL_PITCH = 1.25f
private const val NEUTRAL_RATE = 1.05f
private const val EXCITED_PITCH = 1.45f
private const val EXCITED_RATE = 1.15f
private const val ANNOYED_PITCH = 1.05f
private const val ANNOYED_RATE = 1.20f
private const val SAD_PITCH = 1.08f
private const val SAD_RATE = .88f

internal enum class Reaction { FRUIT, WALL, TAIL, END }

/** Single events and the pairs for which the snake has a more specific reaction. */
internal enum class Topic(val pitch: Float, val rate: Float) {
    FRUIT(CONTENT_PITCH, CONTENT_RATE),
    WALL(STARTLED_PITCH, STARTLED_RATE),
    TAIL(NEUTRAL_PITCH, NEUTRAL_RATE),
    RECORD(EXCITED_PITCH, EXCITED_RATE),
    LOSS(SAD_PITCH, SAD_RATE),
    FRUIT_WALL(STARTLED_PITCH, STARTLED_RATE),
    WALL_WALL(ANNOYED_PITCH, ANNOYED_RATE),
    FRUIT_FRUIT(CONTENT_PITCH, CONTENT_RATE),
    WALL_FRUIT(NEUTRAL_PITCH, NEUTRAL_RATE)
}

internal data class Remark(val topic: Topic, val text: String)

/** Compare committed steps only. A legal turn at the edge saves the head from leaving the board. */
internal fun reactionToStep(previous: GameState, next: GameState): Reaction? = when {
    next.gameOver -> null
    next.eaten > previous.eaten -> Reaction.FRUIT
    next.body.first() == previous.body.last() -> Reaction.TAIL
    !BoardGeometry.contains(previous.body.first().move(previous.direction)) -> Reaction.WALL
    else -> null
}

/** Keep game history private. Only the tool requested by the network is evaluated. */
internal class SnakeChatter(
    private val network: SnakeNetwork,
    private val language: String,
    private val random: Random,
    private val clock: () -> Long,
    private val runResult: () -> Boolean
) {
    private var previous: Reaction? = null
    private var previousAt = 0L
    private var speakAfter = 0L
    private val recentEndings = ArrayDeque<String>()

    fun react(event: Reaction): Remark? {
        val now = clock()
        val ready = event == Reaction.END || now >= speakAfter
        val topic = if (ready) invokeTool(event, now) else null
        previous = event
        previousAt = now
        if (topic == null) return null
        val line = network.lines(language, topic, random).firstOrNull { ending(it) !in recentEndings }
        return line?.let {
            if (recentEndings.size == HISTORY_SIZE) recentEndings.removeFirst()
            recentEndings.addLast(ending(it))
            speakAfter = now + COOLDOWN_MS
            Remark(topic, it)
        }
    }

    private fun ending(text: String) = text.split(' ').takeLast(ENDING_WORDS).joinToString(" ")

    private fun invokeTool(event: Reaction, now: Long): Topic? = when (network.call(event)) {
        GameTool.RECENT_EVENT -> contextFor(event, recentEvent(now))
        GameTool.RUN_RESULT -> if (event != Reaction.END) null else if (runResult()) Topic.RECORD else Topic.LOSS
        null -> null
    }

    private fun recentEvent(now: Long) = previous.takeIf { now - previousAt <= MEMORY_MS }

    private fun contextFor(event: Reaction, prior: Reaction?): Topic? = when (event) {
        Reaction.WALL -> when (prior) {
            Reaction.FRUIT -> Topic.FRUIT_WALL
            Reaction.WALL -> Topic.WALL_WALL
            else -> Topic.WALL
        }
        Reaction.FRUIT -> when (prior) {
            Reaction.WALL -> Topic.WALL_FRUIT
            Reaction.FRUIT -> Topic.FRUIT_FRUIT
            else -> Topic.FRUIT
        }
        Reaction.TAIL -> Topic.TAIL
        Reaction.END -> null
    }

    /** Keep recent wording across quick restarts to avoid repeating the same farewell. */
    fun reset() {
        previous = null
        speakAfter = 0L
    }

    private companion object {
        const val COOLDOWN_MS = 4_500L
        const val MEMORY_MS = 15_000L
        const val HISTORY_SIZE = 5
        const val ENDING_WORDS = 2
    }
}
