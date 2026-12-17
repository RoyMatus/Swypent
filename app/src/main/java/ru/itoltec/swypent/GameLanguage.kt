package ru.itoltec.swypent

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

internal enum class GameLanguage(val locale: Locale) {
    RU(Locale.forLanguageTag("ru")), EN(Locale.ENGLISH);

    val other: GameLanguage get() = if (this == RU) EN else RU

    fun resources(context: Context): Resources =
        context.createConfigurationContext(Configuration().apply { setLocale(this@GameLanguage.locale) }).resources

    companion object {
        fun restore(code: String?): GameLanguage = entries.firstOrNull { it.locale.language == code } ?: RU
    }
}

// Scope only text resources to the game. Keep the Activity context for dialogs, intents and file pickers.
private val LocalGameResources = staticCompositionLocalOf<Resources?> { null }

@Composable
internal fun GameLanguageProvider(language: GameLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resources = remember(context, language) { language.resources(context) }
    CompositionLocalProvider(LocalGameResources provides resources,
        LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

@Composable
internal fun gameResources(): Resources {
    LocalGameResources.current?.let { return it }
    val context = LocalContext.current
    return remember(context) { GameLanguage.RU.resources(context) }
}

@Composable
internal fun gameString(@StringRes id: Int): String = gameResources().getString(id)

@Composable
internal fun gameString(@StringRes id: Int, vararg args: Any): String = gameResources().getString(id, *args)
