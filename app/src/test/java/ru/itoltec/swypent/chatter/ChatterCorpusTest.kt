package ru.itoltec.swypent.chatter

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatterCorpusTest {
    private val asset = File("src/main/assets/chatter/voice.bin")
    private val network = SnakeNetwork(asset.readBytes())

    @Test fun theTrainedNetworkCallsTheRightToolForEachSignal() {
        assertEquals(GameTool.RECENT_EVENT, network.call(Reaction.FRUIT))
        assertEquals(GameTool.RECENT_EVENT, network.call(Reaction.WALL))
        assertEquals(GameTool.RECENT_EVENT, network.call(Reaction.TAIL))
        assertEquals(GameTool.RUN_RESULT, network.call(Reaction.END))
    }

    @Test fun everyReachableSentenceIsReviewedAndTheBilingualModelFitsTheBudget() {
        assertTrue(asset.length() in 1..30_720L)
        for (language in listOf("ru", "en")) {
            val rows = File("../tools/chatter/$language.txt").readLines().map { it.split('|') }
            val originals = rows.flatMap { it.drop(1) }.toSet()
            val seen = mutableSetOf<String>()
            for (topic in Topic.entries) {
                val expected = rows.filter { it.first() == topic.name }.flatMap { endings(it.drop(1)) }.toSet()
                val lines = network.lines(language, topic, Random(136)).take(256).toList()
                assertFalse(topic.name, lines.isEmpty())
                assertEquals("$language $topic", expected, lines.toSet())
                for (line in lines) {
                    assertTrue(line, line.length in 1..44 && line.last() in ".!?")
                    assertTrue(line, seen.add(line))
                    val words = line.split(' ')
                    assertTrue(line, words.size <= 12 && words.size == words.distinct().size)
                }
            }
            assertTrue("$language must have over a thousand distinct reactions", seen.size > 1_000)
            assertTrue((seen - originals).size > 800)
            val vocabulary = seen.flatMap { it.lowercase().split(' ') }
                .map { it.trim('.', ',', '?', '!', '…') }.toSet()
            val minimumWords = if (language == "ru") 550 else 480
            assertTrue("$language has only ${vocabulary.size} distinct words", vocabulary.size >= minimumWords)
        }
    }

    // Independent of the decoder. Reconstruct the approved language from the training material.
    private fun endings(lines: List<String>): Set<String> {
        val tokens = lines.map { it.split(' ') }
        val joins = tokens.first().filter { word -> tokens.all { word in it } }
        return joins.map { word ->
            val starts = tokens.map { it.take(it.indexOf(word) + 1) }
            val ends = tokens.map { it.drop(it.indexOf(word) + 1) }
            starts.flatMap { start -> ends.map { end -> (start + end).joinToString(" ") } }.toSet()
        }.maxBy { it.size }
    }
}
