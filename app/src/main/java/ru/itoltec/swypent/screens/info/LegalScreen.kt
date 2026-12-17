package ru.itoltec.swypent.screens.info

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import ru.itoltec.swypent.R
import ru.itoltec.swypent.appearance.MosaicShape
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.menu.ActionStyle
import ru.itoltec.swypent.menu.AppActionButton
import ru.itoltec.swypent.menu.MenuAlertDialog
import ru.itoltec.swypent.menu.MenuPageTitle
import ru.itoltec.swypent.menu.menuUiPalette

/** One credited resource and the bundled license asset, if a full license is provided. */
private data class LegalItem(val title: String, val credit: String, val source: String, val licenseAsset: String?)
/** Group of legal notices displayed with a shared heading and introduction. */
private data class LegalSection(val title: String, val introduction: String, val items: List<LegalItem>)

/** Notices are kept in one asset so adding a credited resource needs no screen changes. */
private fun readLegalSections(json: String, english: Boolean): List<LegalSection> {
    fun JSONObject.label(key: String) = if (english && has("${key}En")) getString("${key}En") else getString(key)
    val sections = JSONObject(json).getJSONArray("sections")
    return (0 until sections.length()).map { sectionIndex ->
        val section = sections.getJSONObject(sectionIndex)
        val items = section.getJSONArray("items")
        LegalSection(section.label("title"), section.label("introduction"),
            (0 until items.length()).map { itemIndex ->
                val item = items.getJSONObject(itemIndex)
                LegalItem(item.label("title"), item.label("credit"), item.getString("source"),
                    item.optString("licenseAsset").takeIf(String::isNotEmpty))
            })
    }
}

/** Offline attribution and bundled license texts; external sources open only on request. */
@Composable
internal fun LegalScreen() {
    val context = LocalContext.current
    val english = gameResources().configuration.locales[0].language == "en"
    val sections = remember(context, english) {
        context.assets.open("legal-notices.json").bufferedReader().use { readLegalSections(it.readText(), english) }
    }
    var licenseText by remember { mutableStateOf<Pair<String, String>?>(null) }
    var linkUnavailable by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().testTag("legalPage"),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { MenuPageTitle { Text(gameString(R.string.legal), style = MaterialTheme.typography.headlineLarge) } }
        item { Text("Swypent · © 2026 RoyMatus", style = MaterialTheme.typography.titleMedium) }
        item { Text(gameString(R.string.legal_intro)) }
        sections.forEach { section ->
            item { Text(section.title, style = MaterialTheme.typography.titleLarge) }
            item { Text(section.introduction, style = MaterialTheme.typography.bodyMedium) }
            section.items.forEach { notice ->
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(notice.title, style = MaterialTheme.typography.titleMedium)
                        Text(notice.credit, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppActionButton(gameString(R.string.source), ActionStyle.TEXT,
                                accent = menuUiPalette().piece(MosaicShape.J)) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(notice.source)))
                                } catch (_: ActivityNotFoundException) {
                                    linkUnavailable = true
                                } catch (_: SecurityException) {
                                    linkUnavailable = true
                                }
                            }
                            notice.licenseAsset?.let { asset ->
                                AppActionButton(gameString(R.string.license), ActionStyle.TEXT,
                                    Modifier.testTag("license-$asset"),
                                    menuUiPalette().piece(MosaicShape.T)) {
                                    licenseText = notice.title to context.assets.open("licenses/$asset")
                                        .bufferedReader().use { it.readText() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    licenseText?.let { (title, body) ->
        MenuAlertDialog(onDismissRequest = { licenseText = null }, title = { Text(title) },
            text = { LazyColumn { item { Text(body) } } },
            confirmButton = { AppActionButton(gameString(R.string.close), ActionStyle.TEXT) { licenseText = null } })
    }
    if (linkUnavailable) MenuAlertDialog(onDismissRequest = { linkUnavailable = false },
        text = { Text(gameString(R.string.link_unavailable)) },
        confirmButton = { AppActionButton(gameString(R.string.close), ActionStyle.TEXT) { linkUnavailable = false } })
}
