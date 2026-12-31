package ru.itoltec.swypent.chatter

import java.nio.ByteBuffer
import java.util.zip.InflaterInputStream
import kotlin.math.tanh
import kotlin.random.Random

/** These are the only callable operations. No arbitrary names or arguments reach the game. */
internal enum class GameTool { RECENT_EVENT, RUN_RESULT }

/**
 * Word-level recurrent network. The first output requests a tool. After its result arrives
 * the model chooses a style, then predicts one token at a time until the end token.
 * The file contains vocabulary and quantized parameters only. See tools/chatter/train.py.
 */
internal class SnakeNetwork(bytes: ByteArray) {
    private val width: Int
    private val styles: Int
    private val threshold: Float
    private val words: List<String>
    private val seeds: Array<FloatArray>
    private val vectors: Array<FloatArray>
    private val recurrent: Array<FloatArray>
    private val projection: Array<FloatArray>

    init {
        val data = ByteBuffer.wrap(bytes)
        require(data.int == MAGIC)
        width = data.short.toInt()
        val wordCount = data.short.toInt()
        styles = data.short.toInt()
        threshold = data.float
        val vocabulary = ByteArray(data.short.toInt())
        data.get(vocabulary)
        words = InflaterInputStream(vocabulary.inputStream()).bufferedReader().use { it.readLines() }
        require(words.size == wordCount)
        seeds = data.matrix(firstStyleSeed + styles)
        vectors = data.matrix(firstWord + wordCount)
        recurrent = data.matrix(width)
        projection = data.matrix(width)
        require(!data.hasRemaining())
    }

    private val firstStyleSeed get() = Reaction.entries.size + LANGUAGES * Topic.entries.size
    private val firstWord get() = FIRST_STYLE + styles

    private fun ByteBuffer.matrix(rows: Int): Array<FloatArray> {
        val scale = float
        var buffer = 0
        var available = 0
        return Array(rows) {
            FloatArray(width) {
                if (available < BITS) {
                    buffer = (buffer shl Byte.SIZE_BITS) or get().toUByte().toInt()
                    available += Byte.SIZE_BITS
                }
                available -= BITS
                val value = (buffer ushr available) and MASK
                (value - ZERO) * scale
            }
        }
    }

    fun call(event: Reaction): GameTool? {
        val token = predict(initial(event.ordinal)).singleOrNull() ?: return null
        return GameTool.entries.getOrNull(token)
    }

    /** Lazy randomized traversal lets us skip a recent line without retrying an unbounded sampler. */
    fun lines(language: String, topic: Topic, random: Random): Sequence<String> = sequence {
        val offset = if (language == "ru") 0 else Topic.entries.size
        val cue = Reaction.entries.size + offset + topic.ordinal
        for (style in predict(initial(cue)).shuffled(random)) {
            if (style !in FIRST_STYLE until firstWord) continue
            val seed = firstStyleSeed + style - FIRST_STYLE
            decode(seed, initial(seed), random, mutableListOf())
        }
    }

    private suspend fun SequenceScope<String>.decode(
        seed: Int, state: FloatArray, random: Random, path: MutableList<String>
    ) {
        for (token in predict(state).shuffled(random)) {
            if (token == END && path.isNotEmpty()) {
                yield(path.joinToString(" "))
            } else if (token >= firstWord && path.size < MAX_WORDS) {
                path.add(words[token - firstWord])
                decode(seed, advance(seed, state, token), random, path)
                path.removeAt(path.lastIndex)
            }
        }
    }

    private fun initial(seed: Int) = FloatArray(width) { tanh(seeds[seed][it]) }

    private fun advance(seed: Int, state: FloatArray, token: Int): FloatArray {
        val result = seeds[seed].copyOf()
        val embedding = vectors[token]
        for (i in state.indices) {
            val memory = recurrent[i]
            val input = projection[i]
            for (j in result.indices) result[j] += state[i] * memory[j] + embedding[i] * input[j]
        }
        for (j in result.indices) result[j] = tanh(result[j])
        return result
    }

    /** Multi-label training separates all plausible next tokens from the rest by a verified margin. */
    private fun predict(state: FloatArray): List<Int> = buildList {
        for (id in vectors.indices) {
            val vector = vectors[id]
            var score = 0f
            for (i in state.indices) score += state[i] * vector[i]
            if (score >= threshold) add(id)
        }
    }

    private companion object {
        const val MAGIC = 0x53565232 // SVR2
        const val BITS = 6
        const val MASK = (1 shl BITS) - 1
        const val ZERO = 1 shl (BITS - 1)
        const val LANGUAGES = 2
        const val END = 2
        const val FIRST_STYLE = 3
        const val MAX_WORDS = 12
    }
}
