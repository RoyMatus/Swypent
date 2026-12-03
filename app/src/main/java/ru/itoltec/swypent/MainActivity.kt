package ru.itoltec.swypent

import android.os.Build
import android.os.Bundle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ru.itoltec.swypent.ui.theme.SwypentTheme

private const val SCORE_FONT_FIT_STEPS = 12
private const val SCORE_PULSE_LEG_MILLIS = 110
private const val FRUIT_COLUMNS = 3
private const val MAX_HUD_FRUIT_SIZE_DP = 30f
private const val GAMEPLAY_FRUIT_SHRINK_FACTOR = 1.5f


/** Current score scale exposed for testing a single pulse with a controlled Compose clock. */
internal val ScorePulseScale = androidx.compose.ui.semantics.SemanticsPropertyKey<Float>("ScorePulseScale")

/** Android entry point that connects a retained game model to the Compose UI. */
class MainActivity : ComponentActivity() {
    private val gameModel: GameViewModel by viewModels()
    private val appUpdates by lazy { AppUpdates(this) }
    private var windowFocused by mutableStateOf(false)

    /** Keep status information visible while content respects the window's safe upper edge. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SwypentTheme(darkTheme = true, dynamicColor = false) {
                val menuSkin = rememberMenuSkin(GamePalettes.find(gameModel.paletteId))
                val menuStyled = usesMenuSkin(gameModel.screen, gameModel.background.draft != null)
                DisposableEffect(gameModel.paletteId, gameModel.screen, menuStyled) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    val palette = GamePalettes.find(gameModel.paletteId)
                    val lightBars = if (menuStyled) menuSkin.light else
                        palette.light && gameModel.screen != GameScreen.VICTORY
                    controller.isAppearanceLightStatusBars = lightBars
                    controller.isAppearanceLightNavigationBars = lightBars
                    @Suppress("DEPRECATION")
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    controller.show(WindowInsetsCompat.Type.systemBars())
                    onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
                }
                LaunchedEffect(gameModel.screen, windowFocused) {
                    if (windowFocused) {
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                SwypentApp(gameModel, appUpdates, onExit = { gameModel.pause(); finishAndRemoveTask() })
            }
        }
        if (savedInstanceState == null) appUpdates.check(manual = false)
    }

    override fun onDestroy() {
        appUpdates.close()
        super.onDestroy()
    }

    /** Forwards backgrounding to the model so gameplay clocks and effects stop. */
    override fun onPause() {
        gameModel.onBackground()
        super.onPause()
    }

    /** Restores foreground status while leaving an explicitly paused game paused. */
    override fun onResume() {
        super.onResume()
        gameModel.onForeground()
    }

    /** Reports focus changes so an obscured window cannot keep gameplay running. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowFocused = hasFocus
        gameModel.onWindowFocusChanged(hasFocus)
    }

    /** Handles a new launch intent without replacing the retained game model. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Reusing the task must never start or resume a game implicitly.
        gameModel.pause()
        appUpdates.check(manual = false)
    }
}

/** Connects Android lifecycle, system gesture settings, and screen selection. */
@Composable
internal fun SwypentApp(model: GameViewModel, updates: AppUpdates? = null, onExit: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(model, density, owner) {
        val configuration = ViewConfiguration.get(context)
        model.input.configureGestures(GestureConfig(
            tapSlop = configuration.scaledTouchSlop / density
        ))
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) model.onBackground()
            if (event == Lifecycle.Event.ON_RESUME) model.onForeground()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            model.input.cancelGesture()
        }
    }
    LaunchIntroClock(model)
    BackHandler(enabled = model.launchIntroPending || model.screen != GameScreen.MENU) {
        if (model.background.draft != null) model.background.cancel() else model.navigation.back()
    }
    SwypentScreens(model, updates, onExit)
}

/** Applies menu presentation only to the screens owned by the menu. */
@Composable
private fun SwypentScreens(model: GameViewModel, updates: AppUpdates?, onExit: () -> Unit) {
    val palette = GamePalettes.find(model.paletteId)
    val menuSkin = screenMenuSkin(palette, model.screen, model.background.draft != null)
    CompositionLocalProvider(LocalGamePalette provides palette, LocalMenuSkin provides menuSkin) {
        MaterialTheme(colorScheme = menuSkin?.scheme() ?: palette.scheme(), typography = MaterialTheme.typography) {
            Surface(color = menuSkin?.background ?: palette.background,
                contentColor = menuSkin?.text ?: palette.text, modifier = Modifier.fillMaxSize()) {
                val safeInsets = WindowInsets.safeDrawing
                val gameplay = model.screen == GameScreen.PLAYING || model.screen == GameScreen.COLLISION
                val fullBleed = model.screen == GameScreen.MENU || gameplay ||
                    model.screen == GameScreen.VICTORY || model.background.draft != null
                Box(Modifier.fillMaxSize().then(
                    if (fullBleed) Modifier else Modifier.windowInsetsPadding(safeInsets))) {
                    if (model.background.draft != null) BackgroundCropPreview(model.background) else {
                        if (model.screen == GameScreen.MENU) ThemeBackdrop(palette,
                            LaunchIntroMotion.approachProgress(model.launchIntroMillis))
                        key(if (gameplay) GameScreen.PLAYING else model.screen) {
                            AppScreen(model, updates, onExit)
                        }
                    }
                }
            }
            if (model.screen in listOf(GameScreen.MENU, GameScreen.SETTINGS) && updates != null)
                AppUpdateDialogs(model, updates)
        }
    }
}

@Composable
private fun screenMenuSkin(palette: GamePalette, screen: GameScreen, cropPreview: Boolean): MenuSkin? =
    rememberMenuSkin(palette).takeIf { usesMenuSkin(screen, cropPreview) }

/** Fits one HUD line without clipping its text at large font scales or long scores. */
@Composable
private fun fittedHudFont(text: String, preferred: TextUnit, width: Dp, height: Dp? = null,
    fontFamily: FontFamily? = null, fontWeight: FontWeight? = null): TextUnit {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = preferred, fontFamily = fontFamily, fontWeight = fontWeight,
        lineHeight = preferred * 1.2f, letterSpacing = 0.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false))
    return remember(text, preferred, width, height, density, style, measurer) {
        val widthPx = with(density) { width.roundToPx() }.coerceAtLeast(1)
        val bounds = Constraints(minWidth = widthPx, maxWidth = widthPx,
            maxHeight = height?.let { with(density) { it.toPx().toInt() }.coerceAtLeast(1) } ?: Constraints.Infinity)
        fun fits(font: TextUnit): Boolean = !measurer.measure(text,
            style = style.copy(fontSize = font, lineHeight = font * 1.2f),
            constraints = bounds, softWrap = false, maxLines = 1).hasVisualOverflow
        if (fits(preferred)) preferred else {
            // Measure the actual constrained paragraph rather than assuming proportional glyph widths.
            var low = .1f
            var high = preferred.value
            repeat(SCORE_FONT_FIT_STEPS) {
                val middle = (low + high) / 2
                if (fits(middle.sp)) low = middle else high = middle
            }
            low.sp
        }
    }
}

/** Keeps the digital score and collection in the top-right HUD lane. */
@Composable
internal fun GameHud(state: GameState, modifier: Modifier = Modifier) {
    val displayed = remember(state.score) { displayScore(state.score) }
    val scale = rememberScorePulse(state)
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        val laneWidth = maxWidth * .55f
        val scoreHeight = minOf(27.dp, laneWidth / digitalScoreAspect(displayed.length) / SCORE_MAX_SCALE)
        val scoreWidth = maxOf(66.dp, scoreHeight * digitalScoreAspect(displayed.length))
        Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(FRUIT_GAP.dp)) {
            DigitalScore(displayed, scoreHeight, color = LocalGamePalette.current.text,
                modifier = Modifier.graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)
                    scaleX = scale.value
                    scaleY = scale.value
                }.semantics {
                    this[ScorePulseScale] = scale.value
                    contentDescription = "Очки $displayed"
                }.testTag("score"))
            EarnedFruits(state, scoreWidth, Modifier.width(scoreWidth).testTag("earnedFruits"))
        }
        LevelProgress(state, maxWidth - laneWidth, Modifier.align(Alignment.TopStart))
    }
}

@Composable
private fun LevelProgress(state: GameState, width: Dp, modifier: Modifier) {
    var previousLevel by remember { mutableIntStateOf(state.level) }
    var highlighted by remember { mutableStateOf(false) }
    LaunchedEffect(state.level) {
        highlighted = state.level > previousLevel
        previousLevel = state.level
        if (highlighted) {
            delay(LEVEL_HIGHLIGHT_MILLIS)
            highlighted = false
        }
    }
    val palette = LocalGamePalette.current
    val level = "Уровень ${state.level} · ещё ${state.fruitsUntilNextLevel}"
    val eaten = "Съедено ${state.eaten}"
    val titleStyle = MaterialTheme.typography.titleMedium
    val bodyStyle = MaterialTheme.typography.bodyMedium
    Column(modifier.width(width)) {
        Text(level, color = if (highlighted) palette.accent else palette.text, maxLines = 1,
            style = titleStyle, fontWeight = FontWeight.Bold,
            fontSize = fittedHudFont(level, titleStyle.fontSize, width, fontWeight = FontWeight.Bold),
            modifier = Modifier.testTag("levelProgress").semantics {
                contentDescription = "Уровень ${state.level}. " +
                    "Фруктов до следующего уровня: ${state.fruitsUntilNextLevel}."
            })
        Text(eaten, color = palette.muted, style = bodyStyle, maxLines = 1,
            fontSize = fittedHudFont(eaten, bodyStyle.fontSize, width))
    }
}

private const val LEVEL_HIGHLIGHT_MILLIS = 900L

/** Fixed cells keep fruit columns and icon bounds stable as quantities change. */
@Composable
private fun EarnedFruits(state: GameState, width: Dp, modifier: Modifier) {
    val fruitRows = remember(fruitCount(state.score)) {
        Fruit.entries.zip(state.fruitCounts).filter { it.second > 0 }.chunked(FRUIT_COLUMNS)
    }
    if (fruitRows.isEmpty()) return
    val itemWidth = ((width - FRUIT_GAP.dp * (FRUIT_COLUMNS - 1)) / FRUIT_COLUMNS).coerceAtLeast(1.dp)
    val iconSize = minOf(MAX_HUD_FRUIT_SIZE_DP.dp, itemWidth * .8f).coerceAtLeast(1.dp)
    val renderedIconSize = iconSize / GAMEPLAY_FRUIT_SHRINK_FACTOR
    val badgeWidth = minOf(18.dp, itemWidth)
    val badgeHeight = minOf(14.dp, badgeWidth)
    val itemHeight = renderedIconSize + badgeHeight * .5f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FRUIT_GAP.dp)) {
        fruitRows.forEach { row ->
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                row.forEach { (fruit, count) ->
                    Box(Modifier.size(itemWidth, itemHeight).testTag("earnedFruit_${fruit.name}")) {
                        FruitIcon(fruit, Modifier.align(Alignment.TopStart)
                            .size(renderedIconSize)
                            .testTag("earnedFruitIcon_${fruit.name}"))
                        if (count > 1) {
                            val badgeLeft = minOf(itemWidth - badgeWidth,
                                renderedIconSize - badgeWidth * .5f).coerceAtLeast(0.dp)
                            Box(Modifier.align(Alignment.BottomStart).offset(x = badgeLeft)
                                .size(badgeWidth, badgeHeight).testTag("earnedFruitQuantity_${fruit.name}"),
                                contentAlignment = Alignment.Center) {
                                FruitQuantity(fruit, count, badgeWidth, badgeHeight)
                            }
                        }
                    }
                }
                repeat(FRUIT_COLUMNS - row.size) { Spacer(Modifier.size(itemWidth, itemHeight)) }
            }
        }
    }
}

/** Decorative stroke shares the fill's layout but exposes no duplicate accessibility label. */
@Composable
private fun FruitQuantity(fruit: Fruit, count: Long, width: Dp, height: Dp) {
    val label = fruitQuantityLabel(count)
    val font = fittedHudFont(label, 10.sp, (width - 2.dp).coerceAtLeast(1.dp), height)
    val style = TextStyle(fontSize = font, lineHeight = font * 1.2f, letterSpacing = 0.sp,
        textAlign = TextAlign.Center, platformStyle = PlatformTextStyle(includeFontPadding = false))
    val strokeWidth = with(LocalDensity.current) { 1.dp.toPx() }
    val textWidth = Modifier.width((width - 2.dp).coerceAtLeast(1.dp))
    Text(label, maxLines = 1, softWrap = false, color = Color.Black,
        style = style.copy(drawStyle = Stroke(width = strokeWidth)),
        modifier = textWidth.clearAndSetSemantics {})
    Text(label, maxLines = 1, softWrap = false, color = Color.White, style = style,
        modifier = textWidth.testTag("earnedFruitCount_${fruit.name}")
            .semantics { contentDescription = "${fruit.title}: $count" })
}


@Composable
private fun rememberScorePulse(state: GameState):
    androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val currentEaten by rememberUpdatedState(state.eaten)
    val nearing by rememberUpdatedState(state.fruitsUntilNextLevel == 1L)
    val scale = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        var pulsing = false
        snapshotFlow { currentEaten }.drop(1).collect {
            if (nearing && !pulsing) {
                pulsing = true
                launch {
                    try {
                        scale.animateTo(SCORE_MAX_SCALE, tween(SCORE_PULSE_LEG_MILLIS))
                        scale.animateTo(1f, tween(SCORE_PULSE_LEG_MILLIS))
                    } finally { pulsing = false }
                }
            }
        }
    }
    return scale
}
