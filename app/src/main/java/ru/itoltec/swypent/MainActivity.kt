package ru.itoltec.swypent

import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ru.itoltec.swypent.ui.theme.SwypentTheme
import ru.itoltec.swypent.appearance.GamePalette
import ru.itoltec.swypent.appearance.GamePalettes
import ru.itoltec.swypent.appearance.LocalGamePalette
import ru.itoltec.swypent.game.control.GestureConfig
import ru.itoltec.swypent.menu.LocalMenuSkin
import ru.itoltec.swypent.menu.MenuSkin
import ru.itoltec.swypent.menu.ThemeBackdrop
import ru.itoltec.swypent.menu.motion.LaunchIntroMotion
import ru.itoltec.swypent.menu.rememberMenuSkin
import ru.itoltec.swypent.menu.usesMenuSkin
import ru.itoltec.swypent.screens.menu.LaunchIntroClock
import ru.itoltec.swypent.screens.settings.BackgroundCropPreview
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel
import ru.itoltec.swypent.updates.AppUpdates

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
                        palette.light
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
    GameLanguageProvider(model.language) { SwypentScreens(model, updates, onExit) }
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
                val safeInsets = if (model.screen == GameScreen.RECORD) {
                    // RecordPage fits the artwork to this viewport and applies the IME inset only to its controls.
                    WindowInsets.systemBars.union(WindowInsets.displayCutout)
                } else {
                    WindowInsets.safeDrawing
                }
                val gameplay = model.screen == GameScreen.PLAYING || model.screen == GameScreen.COLLISION
                val fullBleed = model.screen == GameScreen.MENU || gameplay ||
                    model.background.draft != null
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
