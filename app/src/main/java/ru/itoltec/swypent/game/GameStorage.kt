package ru.itoltec.swypent.game

import android.app.Application
import android.content.SharedPreferences

/** Selects preference stores; instrumentation tests inject isolated settings before Activity launch. */
object GameStorage {
    internal var testPreferences: SharedPreferences? = null
    /** Returns user preferences or the explicitly injected test store. */
    fun preferences(application: Application): SharedPreferences =
        testPreferences ?: application.getSharedPreferences("swypent", 0)

    /** Returns the separate session store or the isolated test store when one is injected. */
    internal fun sessionPreferences(application: Application): SharedPreferences =
        testPreferences ?: application.getSharedPreferences("swypent_session", 0)

    /** Returns the best score from stored record keys and results saved under older rule versions. */
    fun legacyRecord(preferences: SharedPreferences): Long = legacyRecord(preferences, ResultStore(preferences).read())

    /** Reuses an already loaded history while retaining every legacy preference-key rule. */
    internal fun legacyRecord(preferences: SharedPreferences, results: List<GameResult>): Long = maxOf(
        preferences.getInt("record", 0).toLong(), preferences.getInt("legacy_record", 0).toLong(),
        (2 until GameRules.VERSION).maxOfOrNull { preferences.getInt("record_v$it", 0).toLong() } ?: 0,
        results.filter { it.rulesVersion < GameRules.VERSION }.maxOfOrNull { it.score } ?: 0
    )

    /** Removes result history and every legacy record key in one preferences transaction. */
    fun clearStatistics(preferences: SharedPreferences) {
        val editor = preferences.edit()
        preferences.all.keys.filter { it == "record" || it == "legacy_record" ||
            it.matches(Regex("record_v\\d+|results_v\\d+")) }.forEach(editor::remove)
        check(editor.commit()) { "Не удалось удалить статистику" }
    }
}
