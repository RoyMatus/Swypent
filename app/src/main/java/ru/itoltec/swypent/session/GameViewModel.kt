package ru.itoltec.swypent.session

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.core.content.edit
import androidx.lifecycle.viewModelScope
import ru.itoltec.swypent.GameLanguage
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.appearance.systemAnimationsEnabled
import ru.itoltec.swypent.audio.AndroidGameFeedback
import ru.itoltec.swypent.audio.AndroidSnakeVoice
import ru.itoltec.swypent.audio.FeedbackEvent
import ru.itoltec.swypent.audio.GameFeedback
import ru.itoltec.swypent.audio.GameMusic
import ru.itoltec.swypent.audio.MAX_VIBRATION_STRENGTH
import ru.itoltec.swypent.audio.MusicMode
import ru.itoltec.swypent.audio.MusicPlayback
import ru.itoltec.swypent.audio.MusicSelection
import ru.itoltec.swypent.audio.SilentFeedback
import ru.itoltec.swypent.audio.SnakeVoice
import ru.itoltec.swypent.background.BackgroundStore
import ru.itoltec.swypent.background.CustomBackground
import ru.itoltec.swypent.board.CollisionImpactPose
import ru.itoltec.swypent.board.CommittedSnakeMotion
import ru.itoltec.swypent.board.MovementSlice
import ru.itoltec.swypent.board.SnakeBiteCue
import ru.itoltec.swypent.board.snakeArmorSeed
import ru.itoltec.swypent.chatter.ChatterController
import ru.itoltec.swypent.chatter.Reaction
import ru.itoltec.swypent.game.Direction
import ru.itoltec.swypent.game.Food
import ru.itoltec.swypent.game.GameEngine
import ru.itoltec.swypent.game.GameResult
import ru.itoltec.swypent.game.GameRules
import ru.itoltec.swypent.game.GameSession
import ru.itoltec.swypent.game.GameState
import ru.itoltec.swypent.game.GameStorage
import ru.itoltec.swypent.game.ResultStore
import ru.itoltec.swypent.game.SessionStore
import ru.itoltec.swypent.game.control.AndroidGameTimer
import ru.itoltec.swypent.game.control.COLLISION_DURATION_MS
import ru.itoltec.swypent.game.control.GameTimeline
import ru.itoltec.swypent.game.control.GameTimer
import ru.itoltec.swypent.game.control.GestureConfig
import ru.itoltec.swypent.game.control.GestureController
import ru.itoltec.swypent.game.control.MovementTempo
import ru.itoltec.swypent.game.recordHistory
import ru.itoltec.swypent.menu.motion.LaunchIntroMotion

private enum class MusicPopupTransfer { NONE, OPENING, CLOSING }
/** A paused game is owned by the model while the ordinary menu is displayed. */
enum class GameScreen {
    MENU, SETTINGS, HELP, CONTACTS, PRIVACY, LEGAL, PLAYING, COLLISION, GAME_OVER, RESULTS, RECORD
}

/**
 * Владелец партии: соединяет движок, жесты, анимацию и рекорд; переживает пересоздание Activity.
 * Внутренний конструктор принимает исходное поле и часы для воспроизводимых проверок;
 * [autoTick] отключает автоматический цикл, позволяя тестам вызывать [Simulation.advanceFrame] вручную.
 */
class GameViewModel internal constructor(
    application: Application,
    initialState: GameState?,
    private val clock: () -> Long,
    internal val autoTick: Boolean,
    feedback: GameFeedback? = null,
    musicPlayback: MusicPlayback? = null,
    showLaunchIntro: Boolean = autoTick && initialState == null,
    timer: GameTimer? = null,
    private val paletteRandom: kotlin.random.Random = kotlin.random.Random(System.nanoTime()),
    snakeVoice: () -> SnakeVoice = { AndroidSnakeVoice(application) },
    private val animationsEnabled: () -> Boolean = { systemAnimationsEnabled(application.contentResolver) }
) : AndroidViewModel(application) {
    internal val input = Input()
    internal val simulation = Simulation()
    internal val options = Options()
    internal val statistics = Statistics()
    internal val navigation = Navigation()
    internal val musicPopup = MusicPopup()

    /** The standard Android constructor uses a monotonic clock and an automatic game loop. */
    constructor(application: Application) : this(application, null, SystemClock::uptimeMillis, true)
    private val preferences = GameStorage.preferences(application)
    internal val chatter = ChatterController(application, preferences, clock, snakeVoice) { requestRecordName }
    internal val background = CustomBackground(BackgroundStore(java.io.File(application.filesDir, "backgrounds"),
        preferences, java.io.File(application.cacheDir, "background-import")), viewModelScope)
    private val resultStore = ResultStore(preferences)
    private val sessionStore = SessionStore(GameStorage.sessionPreferences(application))
    private val restored = if (initialState == null) sessionStore.read() else null
    private var sessionId = restored?.id ?: java.util.UUID.randomUUID().toString()
    internal val armorTextureSeed: Long get() = snakeArmorSeed(sessionId)
    private var finishedAt = restored?.finishedAt ?: 0L
    internal var language by mutableStateOf(GameLanguage.restore(preferences.getString("language", null)))
        private set
    var startingLevel by mutableStateOf(preferences.getInt("starting_level", 1)
        .coerceIn(GameRules.MIN_STARTING_LEVEL, GameRules.MAX_STARTING_LEVEL))
        private set
    private val music = musicPlayback ?: if (autoTick) GameMusic(application) else null
    var results by mutableStateOf(resultStore.read())
        private set
    var legacyRecord by mutableStateOf(GameStorage.legacyRecord(preferences, results))
        private set
    var currentResultId by mutableStateOf<String?>(null)
        private set
    var latestResult by mutableStateOf<GameResult?>(null)
        private set
    val recordResults: List<GameResult> by derivedStateOf { recordHistory(results) }
    var requestRecordName by mutableStateOf(false)
        private set
    var playerName by mutableStateOf(preferences.getString("player_name", "") ?: "")
        private set
    var musicSelection by mutableStateOf(MusicSelection.restore(preferences.getString("music_selection", null),
        preferences.getBoolean("music", true)))
        private set
    val musicEnabled: Boolean get() = musicSelection != MusicSelection.Off
    private var foreground = true
    private var windowFocused = true
    private val activeForeground: Boolean get() = foreground && (windowFocused || musicPopup.active)
    var launchIntroMillis by mutableStateOf(if (showLaunchIntro) 0L else LaunchIntroMotion.DURATION)
        private set
    val launchIntroPending by derivedStateOf { launchIntroMillis < LaunchIntroMotion.DURATION }
    val launchLogoAssembled by derivedStateOf { launchIntroMillis >= 2650L }
    private var recordAtStart = restored?.recordAtStart ?: statistics.bestFor(initialState)
    internal val previousRecordScore: Long get() = recordAtStart
    private var playedMillis = restored?.playedMillis ?: 0L
    private val feedback = feedback ?: if (autoTick) AndroidGameFeedback(application) else SilentFeedback
    var soundEnabled by mutableStateOf(preferences.getBoolean("sound", true))
        private set
    var vibrationEnabled by mutableStateOf(preferences.getBoolean("vibration", true))
        private set
    var vibrationStrength by mutableStateOf(preferences.getInt("vibration_strength", MAX_VIBRATION_STRENGTH)
        .coerceIn(0, MAX_VIBRATION_STRENGTH))
        private set
    private val vibrationAllowed: Boolean get() = vibrationEnabled && vibrationStrength > 0
    var paletteId by mutableStateOf(GamePalettes.find(preferences.getString("palette", null)).id)
        private set
    var randomThemeEnabled by mutableStateOf(preferences.getBoolean("random_theme", false))
        private set
    internal var collisionImpact by mutableStateOf<CollisionImpactPose?>(null)
        private set
    internal var collisionElapsedMs by mutableStateOf(0L)
        private set
    private var collisionStartedAt = 0L
    private val movement = CommittedSnakeMotion()
    internal var movementGeneration by mutableStateOf(0L)
        private set
    internal val sampledMovement: MovementSlice?
        get() = if (simulation.playing) movement.sample(clock()) else null
    val engine = GameEngine()
    var game by mutableStateOf<GameState?>(initialState ?: restored?.state)
        private set
    var screen by mutableStateOf(if (initialState == null) GameScreen.MENU else GameScreen.PLAYING)
        private set
    var record by mutableStateOf(statistics.bestFor(game))
        private set
    private var gestures = input.createGestures(GestureConfig())
    private var timeline = GameTimeline(game?.stepMillis ?: GameRules.stepMillis(1, 1), clock(),
        restored?.remainingMillis ?: game?.stepMillis ?: GameRules.stepMillis(1, 1))
    private var lastAccountedAt = clock()
    private val timer = timer ?: if (autoTick) AndroidGameTimer() else null
    private var scheduledAt: Long? = null

    init {
        if (screen == GameScreen.PLAYING) chatter.prepare(language)
        this.feedback.setVibrationStrength(vibrationStrength)
        this.feedback.setPalette(paletteId)
        if (restored?.state?.gameOver == true) {
            statistics.saveResult(restored.state)
            screen = GameScreen.MENU
            requestRecordName = false
        }
        music?.select(musicSelection)
        if (autoTick) simulation.syncOrdinaryMusic()
        simulation.scheduleNextEvent()
    }

    /** Retains intro progress across Activity recreation; background time does not advance it. */
    fun advanceLaunchIntro(delta: Long) {
        if (activeForeground && launchIntroPending)
            launchIntroMillis = (launchIntroMillis + delta.coerceIn(0L, LaunchIntroMotion.DURATION))
                .coerceAtMost(LaunchIntroMotion.DURATION)
    }

    fun newGame() {
        if (!activeForeground || screen == GameScreen.COLLISION) return
        sessionId = java.util.UUID.randomUUID().toString()
        finishedAt = 0L
        val state = engine.newGame(startingLevel)
        record = statistics.bestFor(state)
        recordAtStart = record
        playedMillis = 0L
        currentResultId = null
        latestResult = null
        requestRecordName = false
        startPlaying(state, freshBoard = true)
    }

    fun resume() {
        val state = game ?: return
        if (!activeForeground || screen == GameScreen.PLAYING || state.gameOver) return
        val remaining = timeline.baseRemaining(lastAccountedAt, state.stepMillis)
        startPlaying(state, freshBoard = false, remaining = remaining)
    }

    private fun startPlaying(state: GameState, freshBoard: Boolean, remaining: Long = state.stepMillis) {
        chatter.prepare(language)
        gestures.cancel()
        movement.reset()
        feedback.stop()
        game = state
        if (freshBoard) options.randomizeNewGameTheme()
        lastAccountedAt = clock()
        timeline = GameTimeline(state.stepMillis, lastAccountedAt, remaining)
        simulation.anticipateTurn(state, lastAccountedAt)
        screen = GameScreen.PLAYING
        simulation.syncOrdinaryMusic()
        simulation.saveSession()
        simulation.scheduleNextEvent()
    }

    /** Freeze the current movement interval and release the held swipe. */
    fun pause() {
        chatter.silence()
        movement.reset()
        if (screen == GameScreen.COLLISION) {
            simulation.finishCollision(announce = false)
            simulation.scheduleNextEvent()
            return
        }
        val wasPlaying = screen == GameScreen.PLAYING
        if (wasPlaying) {
            val now = clock()
            simulation.account(now)
            game?.let { timeline.setTempo(MovementTempo.BASE, now, it.stepMillis) }
            screen = GameScreen.MENU
        }
        gestures.cancel()
        simulation.syncOrdinaryMusic()
        feedback.stop()
        if (wasPlaying && game?.gameOver != true) simulation.saveSession()
        simulation.scheduleNextEvent()
    }

    /** Backgrounding stops both gameplay and settings music preview. */
    fun onBackground() {
        foreground = false
        musicPopup.lifecycle(false)
        pause()
    }

    /** Returning to the foreground restores only the music appropriate for the current screen. */
    fun onForeground() {
        foreground = true
        musicPopup.lifecycle(true)
        simulation.syncOrdinaryMusic()
    }

    /** Focus belongs to either our Activity or its focusable Settings popup. */
    fun onWindowFocusChanged(focused: Boolean) {
        windowFocused = focused
        musicPopup.hostFocusChanged(focused)
        if (!activeForeground) pause()
        else simulation.syncOrdinaryMusic()
    }

    /** Tracks acknowledged native windows and explicit transfers, not popup visibility alone. */
    internal inner class MusicPopup {
        private var focused = false
        private var transfer = MusicPopupTransfer.NONE
        private var view: java.lang.ref.WeakReference<android.view.View>? = null
        val active: Boolean get() = focused || transfer != MusicPopupTransfer.NONE

        fun begin() {
            if (screen == GameScreen.SETTINGS) transfer = MusicPopupTransfer.OPENING
        }

        fun attach(popup: android.view.View) {
            view = java.lang.ref.WeakReference(popup)
            focused = popup.hasWindowFocus()
            if (focused) transfer = MusicPopupTransfer.NONE
        }

        fun hostFocusChanged(hasFocus: Boolean) {
            if (hasFocus && transfer == MusicPopupTransfer.CLOSING) transfer = MusicPopupTransfer.NONE
        }

        fun onFocusChanged(hasFocus: Boolean) {
            focused = hasFocus
            // A live popup losing native focus is an external interruption, not its dismissal.
            transfer = MusicPopupTransfer.NONE
            if (!activeForeground) pause()
            else simulation.syncOrdinaryMusic()
        }

        fun dismiss() {
            transfer = if (foreground) MusicPopupTransfer.CLOSING else MusicPopupTransfer.NONE
        }

        fun detach(popup: android.view.View, host: android.view.View) {
            if (view?.get() !== popup) return
            if (foreground && (focused || transfer == MusicPopupTransfer.OPENING)) dismiss()
            view = null
            focused = false
            if (host.hasWindowFocus()) onWindowFocusChanged(true)
            else if (!activeForeground) pause()
        }

        fun lifecycle(resumed: Boolean) {
            transfer = MusicPopupTransfer.NONE
            focused = resumed && view?.get()?.hasWindowFocus() == true
        }

        fun close() { view = null; focused = false; transfer = MusicPopupTransfer.NONE }
    }

    /** Closes audio resources when the Activity's model is finally destroyed. */
    override fun onCleared() {
        chatter.release()
        musicPopup.close()
        timer?.cancel()
        scheduledAt = null
        feedback.release()
        music?.release()
        super.onCleared()
    }
    internal inner class Input {
        fun createGestures(config: GestureConfig) = GestureController(config, ::turn, ::tap)

        fun configureGestures(config: GestureConfig) {
            cancelGesture()
            gestures = createGestures(config)
        }

        fun turn(direction: Direction, at: Long = clock()): Boolean {
            simulation.advanceFrame(at)
            val state = game?.takeIf { simulation.playing }
            val turned = state?.let { engine.turn(it, direction) }
            if (turned != null && turned != state) {
                game = turned
                if (turned.turns.size == 1) {
                    simulation.anticipateTurn(turned, at)
                    movementGeneration++
                }
                simulation.saveSession()
            }
            return turned != null
        }

        fun tap(at: Long = clock()) {
            simulation.advanceFrame(at)
            if (simulation.playing) simulation.step(at, manual = true)
            simulation.scheduleNextEvent()
        }

        fun pointerDown(x: Float, y: Float, time: Long) {
            if (!simulation.playing) return
            gestures.down(x, y, time)
            simulation.scheduleNextEvent()
        }

        fun pointerMove(x: Float, y: Float, time: Long) {
            // Apply any due hold before a later drag segment can replace its event.
            if (gestures.acceleration?.at?.let { it <= time } == true) simulation.advanceFrame(time)
            if (simulation.playing) gestures.move(x, y, time)
            if (gestures.acceleration?.at == time) simulation.advanceFrame(time)
            else simulation.scheduleNextEvent()
        }

        fun pointerUp(x: Float, y: Float, time: Long) {
            if (!simulation.playing) return
            gestures.up(x, y, time)
            releaseAcceleration(time)
            simulation.scheduleNextEvent()
        }

        fun cancelGesture() {
            releaseAcceleration(clock())
            gestures.cancel()
            simulation.scheduleNextEvent()
        }

        private fun releaseAcceleration(now: Long) {
            if (simulation.playing && timeline.tempo != MovementTempo.BASE) game?.let {
                timeline.setTempo(MovementTempo.BASE, now, it.stepMillis)
                movement.retime(now, timeline.deadline)
            }
        }
    }

    /** Project the existing account clock for presentation without advancing the simulation or writing a session. */
    internal val snakeFaceTimeMs: Long?
        get() = if (simulation.playing && animationsEnabled()) {
            playedMillis + (clock() - lastAccountedAt).coerceAtLeast(0L)
        } else null

    private val foodAhead by derivedStateOf { game?.let(engine::approachingFood) }
    internal val approachingFood: Food?
        get() = if (simulation.playing) foodAhead else null

    internal val snakeBiteCue: SnakeBiteCue?
        get() = approachingFood?.takeIf { animationsEnabled() }
            ?.let { SnakeBiteCue(it, timeline.approachProgress(clock())) }

    internal inner class Simulation {
        val playing: Boolean get() = screen == GameScreen.PLAYING && activeForeground

        fun syncOrdinaryMusic() {
            val next = when {
                !musicEnabled || !activeForeground -> MusicMode.SILENT
                screen == GameScreen.PLAYING -> MusicMode.GAME
                screen == GameScreen.RECORD -> MusicMode.RECORD
                screen == GameScreen.GAME_OVER || screen == GameScreen.COLLISION -> MusicMode.SILENT
                else -> MusicMode.MENU
            }
            music?.setMode(next)
        }

        fun scheduleNextEvent() {
            val timer = timer ?: return
            val deadline = when {
                playing -> minOf(timeline.deadline, gestures.acceleration?.at ?: Long.MAX_VALUE)
                collisionImpact != null -> collisionStartedAt + COLLISION_DURATION_MS
                else -> null
            }
            if (scheduledAt == deadline) return
            scheduledAt = deadline
            if (deadline == null) timer.cancel()
            else timer.schedule((deadline - clock()).coerceAtLeast(0L)) {
                scheduledAt = null
                advanceFrame()
            }
        }

        fun advanceFrame(now: Long = clock()) {
            advanceCollision(now)
            while (playing) {
                val acceleration = gestures.acceleration
                val accelerationAt = acceleration?.at ?: Long.MAX_VALUE
                val at = minOf(accelerationAt, timeline.deadline)
                if (at > now) break
                account(at)
                if (timeline.deadline <= accelerationAt) step(at, manual = false)
                else {
                    gestures.consumeAcceleration()
                    timeline.setTempo(checkNotNull(acceleration).tempo, at, checkNotNull(game).stepMillis)
                    movement.retime(at, timeline.deadline)
                }
            }
            if (playing) account(now)
            scheduleNextEvent()
        }

        fun account(now: Long) {
            val elapsed = (now - lastAccountedAt).coerceAtLeast(0L)
            playedMillis += elapsed
            lastAccountedAt = maxOf(now, lastAccountedAt)
        }

        fun anticipateTurn(state: GameState, at: Long) {
            val direction = state.turns.firstOrNull() ?: return
            if (animationsEnabled()) {
                movement.anticipate(state, direction, at, timeline.deadline,
                    canRound = engine.canEnter(state, state.body.first().move(direction)))
            }
        }

        fun step(at: Long, manual: Boolean) {
            val previous = game?.takeIf { playing && !it.gameOver } ?: return
            val next = engine.step(previous, manual)
            game = next
            if (manual) timeline.retime(at, next.stepMillis) else timeline.nextStep(at, next.stepMillis)
            if (animationsEnabled()) {
                movement.commit(previous, next, at, timeline.deadline)
                anticipateTurn(next, at)
            } else movement.reset()
            movementGeneration++
            when {
                next.gameOver -> commitTerminalStep(previous, next)
                next.body.size > previous.body.size -> {
                    feedback.play(FeedbackEvent.FRUIT, soundEnabled, vibrationAllowed)
                }
            }
            if (next != previous && !next.gameOver) {
                saveSession()
                chatter.step(previous, next, at)
            }
            if (next.gameOver) syncOrdinaryMusic()
        }

        private fun commitTerminalStep(previous: GameState, next: GameState) {
            val contactAt = clock()
            chatter.silence()
            finishedAt = System.currentTimeMillis()
            gestures.cancel()
            feedback.stop()
            saveSession()
            statistics.saveResult(next)
            val contact = CollisionImpactPose.fromStep(previous, next)
            when {
                contact != null -> feedback.play(FeedbackEvent.COLLISION, soundEnabled, false)
                next.body.size > previous.body.size -> feedback.play(FeedbackEvent.FRUIT, soundEnabled, false)
            }
            val impact = contact?.takeIf { animationsEnabled() }
            if (impact == null) showResult(announce = true)
            else {
                collisionStartedAt = contactAt
                collisionElapsedMs = 0L
                collisionImpact = impact
                screen = GameScreen.COLLISION
                if (soundEnabled) feedback.playCollisionCascade(next.body.size) { clock() - contactAt }
            }
        }

        private fun advanceCollision(now: Long) {
            if (collisionImpact == null) return
            val elapsed = (now - collisionStartedAt).coerceAtLeast(collisionElapsedMs)
            if (elapsed < COLLISION_DURATION_MS && animationsEnabled()) collisionElapsedMs = elapsed
            else finishCollision()
        }

        fun finishCollision(announce: Boolean = true) {
            feedback.stopCollisionCascade()
            collisionImpact = null
            collisionElapsedMs = 0L
            showResult(announce)
            syncOrdinaryMusic()
        }

        private fun showResult(announce: Boolean) {
            screen = if (requestRecordName) GameScreen.RECORD else GameScreen.GAME_OVER
            if (announce && activeForeground && game?.boardFull == false) {
                chatter.announce(Reaction.END)
            }
        }

        fun saveSession() {
            val state = game ?: return
            sessionStore.write(GameSession(sessionId, state, playedMillis,
                timeline.baseRemaining(lastAccountedAt, state.stepMillis), recordAtStart, finishedAt))
        }
    }

    /** Options operations use the model's state; they do not keep a second copy. */
    internal inner class Options {
        fun switchLanguage() {
            language = language.other
            preferences.edit { putString("language", language.locale.language) }
            chatter.prepare(language)
        }

        fun setChatter(enabled: Boolean) = chatter.select(enabled, language)

        /** Applies only to future games; a resumed session keeps its own starting level. */
        fun chooseStartingLevel(value: Int) {
            require(value in GameRules.MIN_STARTING_LEVEL..GameRules.MAX_STARTING_LEVEL)
            startingLevel = value
            preferences.edit().putInt("starting_level", value).apply()
        }

        /** Persists sound preference and immediately stops active effects when disabled. */
        fun setSound(enabled: Boolean) {
            soundEnabled = enabled
            preferences.edit().putBoolean("sound", enabled).apply()
            if (!enabled) feedback.stopSound()
        }

        /** Persists vibration permission independently of sound. */
        fun setVibration(enabled: Boolean) {
            val wasEnabled = vibrationEnabled
            vibrationEnabled = enabled
            preferences.edit().putBoolean("vibration", enabled).apply()
            if (!enabled) feedback.stopVibration()
            else if (!wasEnabled && vibrationAllowed) feedback.previewVibration()
        }

        /** Takes effect immediately while keeping the separate vibration toggle intact. */
        fun setVibrationStrength(percent: Int) {
            require(percent in 0..MAX_VIBRATION_STRENGTH)
            vibrationStrength = percent
            preferences.edit { putInt("vibration_strength", percent) }
            feedback.setVibrationStrength(percent)
        }

        /** Applies a known palette without altering the game. */
        fun setPalette(id: String) {
            setRandomTheme(false)
            paletteId = GamePalettes.find(id).id
            feedback.setPalette(paletteId)
            preferences.edit().putString("palette", paletteId).apply()
        }

        /** Uses the same persistent manual selection as the settings picker. */
        fun cyclePalette(forward: Boolean) = setPalette(GamePalettes.adjacentId(paletteId, forward))

        /** Enabling takes effect at the next new game, never mid-game or on resume. */
        fun setRandomTheme(enabled: Boolean) {
            randomThemeEnabled = enabled
            preferences.edit { putBoolean("random_theme", enabled) }
        }

        fun randomizeNewGameTheme() {
            if (randomThemeEnabled) {
                paletteId = GamePalettes.randomId(paletteId, paletteRandom)
                feedback.setPalette(paletteId)
                preferences.edit { putString("palette", paletteId) }
            }
        }

        /** Persists the selection; ordinary menus retain their theme and gameplay uses the playlist. */
        fun chooseMusic(selection: MusicSelection) {
            if (selection == musicSelection) return
            musicSelection = selection
            preferences.edit().putString("music_selection", selection.id).apply()
            music?.select(selection)
            simulation.syncOrdinaryMusic()
        }
    }

    /** Statistics operations use the model's state; they do not keep a second copy. */
    internal inner class Statistics {
        /** Historical rules and difficulty records remain separate from the new Marathon record. */
        fun bestFor(state: GameState?): Long {
            val version = state?.rulesVersion ?: GameRules.VERSION
            val quickStart = version == GameRules.VERSION && (state?.startingLevel ?: startingLevel) > 1
            return results.filter { it.difficulty == null && it.rulesVersion == version && it.quickStart == quickStart }
                .maxOfOrNull { it.score } ?: 0
        }

        /** Clears saved results without changing settings or the current game's state. */
        fun resetStatistics() {
            GameStorage.clearStatistics(preferences)
            results = emptyList()
            legacyRecord = 0L
            record = 0L
            recordAtStart = 0L
            latestResult = null
            currentResultId = null
            requestRecordName = false
            if (game?.gameOver == true) {
                game = null
                sessionStore.clearForMigration()
            } else simulation.saveSession()
        }

        /** A persisted session ID is also the history key after process recreation. */
        fun saveResult(state: GameState) {
            if (currentResultId != null) return
            val existing = results.firstOrNull { it.id == sessionId }
            val result = existing ?: GameResult(sessionId, finishedAt, playerName, state.score,
                state.eaten, state.level, playedMillis, rulesVersion = state.rulesVersion,
                completedRounds = state.completedRounds, startingLevel = state.startingLevel)
            latestResult = result
            currentResultId = result.id
            requestRecordName = existing == null && !state.boardFull && state.score > recordAtStart
            if (existing == null) {
                results = listOf(result) + results
                resultStore.write(results)
                legacyRecord = GameStorage.legacyRecord(preferences, results)
            }
            record = bestFor(state)
        }

        /** Store blank input as such so the UI can translate its placeholder without changing real names. */
        fun saveRecordName(name: String) {
            chatter.silence()
            val entered = name.trim().take(40)
            if (entered.isNotEmpty()) {
                playerName = entered
                preferences.edit().putString("player_name", entered).apply()
            }
            results = results.map { if (it.id == currentResultId) it.copy(name = entered) else it }
            latestResult = latestResult?.copy(name = entered)
            resultStore.write(results)
            requestRecordName = false
            music?.setPlaying(false)
            screen = GameScreen.GAME_OVER
        }
    }

    /** Navigation operations use the model's state; they do not keep a second copy. */
    internal inner class Navigation {
        /** Skips the intro without sound, vibration, or activating a menu action. */
        fun finishLaunchIntro() { launchIntroMillis = LaunchIntroMotion.DURATION }

        /** Opens settings while preserving and pausing the game and clear progress. */
        fun settings() {
            menu()
            screen = GameScreen.SETTINGS
            simulation.syncOrdinaryMusic()
        }

        /** Opens help while preserving the game and stopping its clock. */
        fun help() {
            menu()
            screen = GameScreen.HELP
        }

        /** Opens contacts while keeping the game paused until explicit resume. */
        fun contacts() {
            menu()
            screen = GameScreen.CONTACTS
        }

        /** Opens the local privacy policy without resuming game or music. */
        fun privacy() {
            menu()
            screen = GameScreen.PRIVACY
        }

        /** Opens license information while keeping the current game paused. */
        fun legal() {
            menu()
            screen = GameScreen.LEGAL
        }

        /** Opens the main menu while retaining the current game in memory. */
        fun menu() {
            pause()
            screen = GameScreen.MENU
            simulation.syncOrdinaryMusic()
        }

        /** Opens saved results while keeping the current game paused. */
        fun showResults() {
            menu()
            screen = GameScreen.RESULTS
        }

        /** Skips intro; skips record-name entry to results; leaves other pages for the menu. */
        fun back() {
            if (launchIntroPending) { finishLaunchIntro(); return }
            if (screen == GameScreen.PRIVACY || screen == GameScreen.LEGAL) { contacts(); return }
            when (screen) {
                GameScreen.COLLISION -> pause()
                GameScreen.RECORD -> statistics.saveRecordName("")
                else -> menu()
            }
        }
    }

}
