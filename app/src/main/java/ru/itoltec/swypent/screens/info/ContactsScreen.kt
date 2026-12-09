package ru.itoltec.swypent.screens.info

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.itoltec.swypent.appearance.MosaicShape
import ru.itoltec.swypent.menu.ActionStyle
import ru.itoltec.swypent.menu.AppActionButton
import ru.itoltec.swypent.menu.LocalMenuSkin
import ru.itoltec.swypent.menu.ScreenArtHeader
import ru.itoltec.swypent.menu.SettingsDivider
import ru.itoltec.swypent.menu.ThemedCard
import ru.itoltec.swypent.menu.menuUiPalette
import ru.itoltec.swypent.session.GameViewModel

/** Opens a contact; the UI handles devices without a suitable external application. */
internal fun openContact(context: Context, contact: DeveloperContact): Boolean = try {
    context.startActivity(contact.intent())
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** Shows developer contacts in colored cards while the current game remains paused. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun ContactsScreen(model: GameViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val messages = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val palette = menuUiPalette()
    var showGitHubShare by remember { mutableStateOf(false) }
    var showRuStoreShare by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(palette.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize().navigationBarsPadding().testTag("contactsPage"),
            contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ScreenArtHeader("Контакты", "Связаться с разработчиком") }
            DeveloperContact.entries.forEachIndexed { index, contact ->
                item {
                    ContactCard(contact, index, onOpen = {
                        if (!openContact(context, contact)) scope.launch {
                            messages.showSnackbar("Нет приложения для открытия. Скопируйте адрес.")
                        }
                    }, onCopy = {
                        clipboard.setText(AnnotatedString(contact.address))
                        scope.launch { messages.showSnackbar("Адрес скопирован") }
                    })
                }
            }
            item { ShareAppSection(onGitHub = { showGitHubShare = true }, onRuStore = { showRuStoreShare = true }) }
            item {
                val accent = palette.piece(MosaicShape.T)
                ThemedCard(accent, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("О ПРИЛОЖЕНИИ", color = LocalMenuSkin.current?.text ?: accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        SettingsDivider(accent)
                        Text("SWYPENT\n\n© Первачук Александр Юрьевич aka Roy Matus\n" +
                            "Создано с использованием ChatGPT", color = palette.text,
                            style = MaterialTheme.typography.bodyMedium)
                        val repository = "https://github.com/RoyMatus/Swypent"
                        AppActionButton(repository, ActionStyle.TEXT,
                            Modifier.fillMaxWidth().testTag("aboutRepository"), accent) {
                            if (!openAppDownload(context, repository)) scope.launch {
                                messages.showSnackbar("Нет приложения для открытия ссылки.")
                            }
                        }
                        AppActionButton("Лицензии и права", ActionStyle.SECONDARY,
                            Modifier.fillMaxWidth().testTag("legal"), palette.piece(MosaicShape.J),
                                model.navigation::legal)
                        AppActionButton("Конфиденциальность", ActionStyle.SECONDARY,
                            Modifier.fillMaxWidth().testTag("privacy"), accent, model.navigation::privacy)
                    }
                }
            }
        }
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (showGitHubShare) ShareAppDialog(onDismiss = { showGitHubShare = false })
    if (showRuStoreShare) RuStoreShareDialog(onDismiss = { showRuStoreShare = false })
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ContactCard(contact: DeveloperContact, index: Int, onOpen: () -> Unit, onCopy: () -> Unit) {
    val palette = menuUiPalette()
    val accent = listOf(palette.accent, palette.secondary, palette.gold)[index]
    ThemedCard(accent, Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(contact.title.uppercase(), color = LocalMenuSkin.current?.text ?: accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            SettingsDivider(accent)
            Text(contact.address, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppActionButton("Открыть", ActionStyle.TEXT,
                    Modifier.testTag("open${contact.name}"), accent) {
                    onOpen()
                }
                AppActionButton("Копировать", ActionStyle.TEXT, Modifier.testTag("copy${contact.name}"),
                    menuUiPalette().piece(MosaicShape.J)) {
                    onCopy()
                }
            }
        }
    }
}

@Composable
private fun ShareAppSection(onGitHub: () -> Unit, onRuStore: () -> Unit) {
    val palette = menuUiPalette()
    val accent = palette.piece(MosaicShape.S)
    ThemedCard(accent, Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("shareAppSection")) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ПОДЕЛИТЬСЯ ПРИЛОЖЕНИЕМ", color = LocalMenuSkin.current?.text ?: accent,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            SettingsDivider(accent)
            AppActionButton("GitHub", ActionStyle.SECONDARY,
                Modifier.fillMaxWidth().testTag("shareApp"), palette.piece(MosaicShape.S)) {
                onGitHub()
            }
            AppActionButton("RuStore", ActionStyle.SECONDARY,
                Modifier.fillMaxWidth().testTag("downloadApk"), palette.piece(MosaicShape.S)) {
                onRuStore()
            }
        }
    }
}
