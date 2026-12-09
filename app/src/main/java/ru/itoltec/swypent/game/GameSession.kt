package ru.itoltec.swypent.game

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

internal data class GameSession(
    val id: String,
    val state: GameState,
    val playedMillis: Long,
    val remainingMillis: Long,
    val recordAtStart: Long,
    val finishedAt: Long = 0L
)

internal class SessionStore(private val preferences: SharedPreferences) {
    fun write(session: GameSession) {
        val edit = preferences.edit().putString(KEY, encodeSession(session))
        if (session.state.gameOver) edit.commit() else edit.apply()
    }

    fun read(): GameSession? = preferences.getString(KEY, null)?.let(::decodeSession)

    fun clearForMigration() { preferences.edit().remove(KEY).commit() }

    private companion object { const val KEY = "snake_session" }
}

internal fun encodeSession(session: GameSession): String {
    val s = session.state
    val food = s.food?.let { JSONObject().put("cell", it.cell.toJson()).put("fruit", it.fruit.name) }
    val body = JSONArray()
    s.body.forEach { body.put(it.toJson()) }
    val turns = JSONArray()
    s.turns.forEach { turns.put(it.name) }
    return JSONObject().put("id", session.id).put("version", s.rulesVersion)
        .put("body", body).put("food", food)
        .put("direction", s.direction.name).put("turns", turns)
        .put("score", s.score).put("eaten", s.eaten).put("start", s.startingLevel)
        .put("rounds", s.completedRounds).put("over", s.gameOver).put("played", session.playedMillis)
        .put("remaining", session.remainingMillis).put("best", session.recordAtStart)
        .put("finished", session.finishedAt).toString()
}

internal fun decodeSession(text: String): GameSession? = runCatching {
    val root = JSONObject(text)
    val rulesVersion = root.getInt("version")
    require(rulesVersion in GameRules.PREVIOUS_VERSION..GameRules.VERSION)
    val cells = root.getJSONArray("body")
    require(cells.length() in BoardGeometry.INITIAL_LENGTH..BoardGeometry.CAPACITY)
    val body = List(cells.length()) { cells.getJSONArray(it).toCell() }
    val rawFood = root.optJSONObject("food")
    val food = rawFood?.let { Food(it.getJSONArray("cell").toCell(), Fruit.valueOf(it.getString("fruit"))) }
    val rawTurns = root.getJSONArray("turns")
    require(rawTurns.length() <= GameEngine.MAX_BUFFERED_TURNS)
    val state = GameState(body, Direction.valueOf(root.getString("direction")),
        List(rawTurns.length()) { Direction.valueOf(rawTurns.getString(it)) }, food,
        root.gameCounter("score"), root.getInt("eaten"), root.getInt("start"), root.gameCounter("rounds"),
        root.getBoolean("over"), rulesVersion)
    validateSession(state)
    val remaining = root.gameCounter("remaining")
    require(remaining <= state.stepMillis)
    val id = root.getString("id")
    require(id.isNotBlank())
    GameSession(id, state, root.gameCounter("played"), remaining, root.gameCounter("best"),
        root.gameCounter("finished"))
}.getOrNull()

private fun validateSession(state: GameState) {
    val body = state.body
    require(body.size == body.toSet().size && body.all(BoardGeometry::contains))
    require(body.zipWithNext().all { (first, second) -> Direction.entries.any { first.move(it) == second } })
    require(body[1].move(state.direction) == body.first())
    require(state.eaten >= body.size - BoardGeometry.INITIAL_LENGTH)
    require(state.startingLevel in GameRules.MIN_STARTING_LEVEL..GameRules.MAX_STARTING_LEVEL)
    require(state.completedRounds <= fruitCount(state.score) / Fruit.entries.size)
    require((listOf(state.direction) + state.turns).zipWithNext().all { (a, b) -> a != b && !a.opposes(b) })
    val food = state.food
    if (food == null) require(state.boardFull && state.gameOver)
    else require(BoardGeometry.contains(food.cell) && food.cell !in body)
}

private fun Cell.toJson(): JSONArray = JSONArray().put(x).put(y)
private fun JSONArray.toCell(): Cell = Cell(getInt(0), getInt(1))
