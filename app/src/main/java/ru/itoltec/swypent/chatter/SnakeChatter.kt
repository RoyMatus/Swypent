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

internal enum class Reaction { FRUIT, WALL, TAIL, RECORD }

/** Single events and the pairs for which the snake has a more specific reaction. */
internal enum class Topic(val pitch: Float, val rate: Float) {
    FRUIT(CONTENT_PITCH, CONTENT_RATE),
    WALL(STARTLED_PITCH, STARTLED_RATE),
    TAIL(NEUTRAL_PITCH, NEUTRAL_RATE),
    RECORD(EXCITED_PITCH, EXCITED_RATE),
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

/** A topic is a tiny first-order word graph. The empty token marks both ends of a sentence. */
internal class WordChain(private val samples: List<String>) {
    private val edges = samples.flatMap { sample ->
        (listOf("") + sample.split(' ') + "").zipWithNext()
    }.distinct().groupBy({ it.first }, { it.second })

    // Enumerate the bounded paths so tests can review exactly the same choices as the game.
    fun sentences(): List<String> {
        val choices = mutableListOf<String>()
        fun walk(path: List<String>) {
            for (word in edges.getValue(path.lastOrNull().orEmpty())) {
                if (word.isEmpty()) {
                    val line = path.joinToString(" ")
                    if (line !in samples) choices += line
                } else if (path.size < MAX_WORDS && word !in path) {
                    walk(path + word)
                }
            }
        }
        walk(emptyList())
        return choices
    }

    private companion object {
        const val MAX_WORDS = 12
    }
}

internal class SnakeLines private constructor(private val topics: Map<Topic, List<WordChain>>) {
    fun choose(topic: Topic, recent: Collection<String>, random: Random): String {
        val phrases = topics.getValue(topic).random(random).sentences()
        return phrases.filterNot(recent::contains).random(random)
    }

    companion object {
        fun parse(source: String): SnakeLines {
            val topics = source.lineSequence().filter(String::isNotBlank).map { it.split('|') }
                .groupBy({ Topic.valueOf(it.first()) }, { WordChain(it.drop(1)) })
            return SnakeLines(topics)
        }
    }
}

/** Only recent committed events provide context. Suppressed events never queue a future caption. */
internal class SnakeChatter(
    private val lines: SnakeLines,
    private val random: Random,
    private val clock: () -> Long
) {
    private var previous: Reaction? = null
    private var previousAt = 0L
    private var speakAfter = 0L
    private val history = ArrayDeque<String>()

    fun react(event: Reaction): Remark? {
        val now = clock()
        val context = previous.takeIf { now - previousAt <= MEMORY_MS }
        previous = event
        previousAt = now
        if (event != Reaction.RECORD && now < speakAfter) return null
        val topic = when (event) {
            Reaction.WALL -> when (context) {
                Reaction.FRUIT -> Topic.FRUIT_WALL
                Reaction.WALL -> Topic.WALL_WALL
                else -> Topic.WALL
            }
            Reaction.FRUIT -> when (context) {
                Reaction.WALL -> Topic.WALL_FRUIT
                Reaction.FRUIT -> Topic.FRUIT_FRUIT
                else -> Topic.FRUIT
            }
            Reaction.RECORD -> Topic.RECORD
            Reaction.TAIL -> Topic.TAIL
        }
        val text = lines.choose(topic, history, random)
        if (history.size == HISTORY_SIZE) history.removeFirst()
        history.addLast(text)
        speakAfter = now + COOLDOWN_MS
        return Remark(topic, text)
    }

    fun reset() {
        previous = null
        speakAfter = 0L
        history.clear()
    }

    private companion object {
        const val COOLDOWN_MS = 4_500L
        const val MEMORY_MS = 15_000L
        const val HISTORY_SIZE = 5
    }
}
