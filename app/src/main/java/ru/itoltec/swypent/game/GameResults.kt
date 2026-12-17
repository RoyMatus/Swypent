package ru.itoltec.swypent.game

import android.content.SharedPreferences
import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject
import ru.itoltec.swypent.R

/** Fruit awards cycle through the collection; the first two follow Brick Game, the rest Swypent. */
enum class Fruit(@param:StringRes @get:StringRes val title: Int) {
    CHERRY(R.string.fruit_cherry), BANANA(R.string.fruit_banana),
    GRAPES(R.string.fruit_grapes), STRAWBERRY(R.string.fruit_strawberry),
    APPLE(R.string.fruit_apple), PEAR(R.string.fruit_pear),
    PINEAPPLE(R.string.fruit_pineapple), WATERMELON(R.string.fruit_watermelon)
}

private const val MIN_KNOWN_RESULT_RULES_VERSION = 2
internal const val ROUND_COLLECTION_RULES_VERSION = 4

/** JSON counters must be exact nonnegative integers; never silently narrow fractions or oversized values. */
internal fun JSONObject.gameCounter(key: String): Long {
    val value = get(key)
    require(value is Int || value is Long)
    return (value as Number).toLong().also { require(it >= 0) }
}

/** Counts awards earned at each fruit threshold, including multiple thresholds crossed at once. */
fun fruitCount(score: Long): Long = score.coerceAtLeast(0) / GameRules.FRUIT_STEP

/** Returns how many times a particular [fruit] has been earned in this game. */
fun fruitQuantity(score: Long, fruit: Fruit): Long =
    (fruitCount(score) / Fruit.entries.size) + if (fruit.ordinal < fruitCount(score) % Fruit.entries.size) 1 else 0

/** Uses known recorded rules only; old single collections never acquire invented repeat awards. */
internal fun recordFruitQuantities(result: GameResult): List<Long>? = when (result.rulesVersion) {
    in MIN_KNOWN_RESULT_RULES_VERSION until ROUND_COLLECTION_RULES_VERSION ->
        Fruit.entries.map { fruitQuantity(result.score, it).coerceAtMost(1) }
    in ROUND_COLLECTION_RULES_VERSION..GameRules.VERSION -> Fruit.entries.map { fruitQuantity(result.score, it) }
    else -> null
}

/** Final game result with a rules version; active play time excludes pauses,
    and old rules do not compete with new ones. */
data class GameResult(
    val id: String,
    val dateMillis: Long,
    val name: String,
    val score: Long,
    val eaten: Int,
    val level: Int,
    val durationMillis: Long,
    val rulesVersion: Int = GameRules.VERSION,
    val completedRounds: Long = 0,
    val difficulty: Difficulty? = null,
    val startingLevel: Int = GameRules.MIN_STARTING_LEVEL
) {
    @get:StringRes
    internal val modeLabel: Int get() = when {
        rulesVersion != GameRules.VERSION -> R.string.mode_legacy
        quickStart -> R.string.mode_quick
        else -> R.string.mode_marathon
    }
    internal val quickStart: Boolean get() = rulesVersion == GameRules.VERSION && startingLevel > 1
}

/** Unbounded local result history; stable IDs prevent duplicate writes. */
class ResultStore(private val preferences: SharedPreferences) {
    /** Reads saved results, skipping malformed entries individually. */
    fun read(): List<GameResult> = runCatching {
        val array = JSONArray(preferences.getString("results_v2", "[]"))
        (0 until array.length()).mapNotNull { index -> runCatching {
            val row = array.getJSONObject(index)
            GameResult(row.getString("id"), row.getLong("date"), row.getString("name"),
                row.gameCounter("score"), row.getInt("eaten"), row.getInt("level"), row.getLong("duration"),
                    row.optInt("rulesVersion", 2),
                if (row.has("completedRounds")) row.gameCounter("completedRounds") else 0,
                Difficulty.find(row.optString("difficulty")),
                row.optInt("startingLevel", GameRules.MIN_STARTING_LEVEL))
        }.getOrNull() }
    }.getOrDefault(emptyList())

    /** Writes the current history snapshot, including edits to a record holder's name. */
    fun write(results: List<GameResult>) {
        val array = JSONArray()
        results.distinctBy { it.id }.forEach { result ->
            array.put(JSONObject().put("id", result.id).put("date", result.dateMillis)
                .put("name", result.name).put("score", result.score).put("eaten", result.eaten)
                .put("level", result.level).put("duration", result.durationMillis).put("rulesVersion",
                    result.rulesVersion)
                .put("completedRounds", result.completedRounds).put("difficulty", result.difficulty?.id)
                .put("startingLevel", result.startingLevel))
        }
        preferences.edit().putString("results_v2", array.toString()).commit()
    }
}

/** Keeps chronological personal-best eligibility, then ranks display by score, newer date and stable ID. */
fun recordHistory(results: List<GameResult>): List<GameResult> {
    val best = mutableMapOf<Triple<Int, Difficulty?, Boolean>, Long>()
    val ids = mutableSetOf<String>()
    results.asReversed().sortedBy { it.dateMillis }.forEach { result ->
        val key = Triple(result.rulesVersion, result.difficulty, result.quickStart)
        if (result.score > (best[key] ?: 0)) {
            best[key] = result.score
            ids += result.id
        }
    }
    return results.filter { it.id in ids }.distinctBy { it.id }
        .sortedWith(compareByDescending<GameResult> { it.score }.thenByDescending { it.dateMillis }.thenBy { it.id })
}
