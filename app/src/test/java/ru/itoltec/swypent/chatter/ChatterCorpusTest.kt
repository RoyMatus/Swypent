package ru.itoltec.swypent.chatter

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatterCorpusTest {
    @Test fun bothLanguagesFitTheBudgetAndEveryTopicHasSafeBoundedPaths() {
        val assets = listOf("ru", "en").map { File("src/main/assets/chatter/$it.txt") }
        assertTrue(assets.sumOf { it.length() } <= 30_000)
        for (file in assets) {
            val rows = file.readLines().filter(String::isNotBlank).map { it.split('|') }
            assertEquals(Topic.entries.map { it.name }.toSet(), rows.map { it.first() }.toSet())
            val examples = rows.flatMap { it.drop(1) }.toSet()
            val seen = mutableSetOf<String>()
            for (row in rows) {
                val lines = WordChain(row.drop(1)).sentences()
                assertTrue("Too little variety: $row", lines.size >= 6)
                for (line in lines) {
                    assertTrue(line, line.length in 1..44 && line.last() in ".!?")
                    assertTrue(line, line !in examples && seen.add(line))
                    val words = line.split(' ')
                    assertTrue(line, words.size <= 12 && words.size == words.distinct().size)
                }
            }
        }
    }
}
