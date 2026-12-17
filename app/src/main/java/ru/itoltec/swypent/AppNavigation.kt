package ru.itoltec.swypent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ru.itoltec.swypent.menu.MenuAlertDialog
import ru.itoltec.swypent.menu.MenuTextButton
import ru.itoltec.swypent.screens.info.ContactsScreen
import ru.itoltec.swypent.screens.info.HelpScreen
import ru.itoltec.swypent.screens.info.LegalScreen
import ru.itoltec.swypent.screens.info.PrivacyScreen
import ru.itoltec.swypent.screens.menu.MainMenu
import ru.itoltec.swypent.screens.play.GameContent
import ru.itoltec.swypent.screens.records.AllRecordsScreen
import ru.itoltec.swypent.screens.records.NewRecordScreen
import ru.itoltec.swypent.screens.records.ResultsScreen
import ru.itoltec.swypent.screens.settings.SettingsScreen
import ru.itoltec.swypent.session.GameScreen
import ru.itoltec.swypent.session.GameViewModel
import ru.itoltec.swypent.updates.AppUpdates
import ru.itoltec.swypent.updates.UpdateNotice

@Composable
internal fun AppScreen(model: GameViewModel, updates: AppUpdates?, onExit: () -> Unit) {
    if (model.screen == GameScreen.MENU) MainMenu(model, onExit, onCheckUpdates = { updates?.check(true) })
    else if (model.screen == GameScreen.CONTACTS) ContactsScreen(model)
    else if (model.screen == GameScreen.PRIVACY) PrivacyScreen()
    else if (model.screen == GameScreen.LEGAL) LegalScreen()
    else if (model.screen == GameScreen.HELP) HelpScreen(model)
    else if (model.screen == GameScreen.SETTINGS) SettingsScreen(model)
    else if (model.screen == GameScreen.RECORD) NewRecordScreen(model, model.previousRecordScore)
    else if (model.screen == GameScreen.RESULTS) AllRecordsScreen(model)
    else if (model.screen == GameScreen.GAME_OVER) ResultsScreen(model)
    else model.game?.let { GameContent(model, it) }
}

@Composable
internal fun AppUpdateDialogs(model: GameViewModel, updates: AppUpdates) {
    updates.notice?.let { notice ->
        MenuAlertDialog(onDismissRequest = { if (notice != UpdateNotice.StoreInstalling) updates.dismiss() },
            title = { Text(if (notice is UpdateNotice.Available) gameString(R.string.update_available)
                else gameString(R.string.update_check)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(updateNoticeMessage(notice)) } },
            confirmButton = {
                if (notice is UpdateNotice.Available) MenuTextButton(onClick = { updates.open(notice.update) },
                    modifier = Modifier.testTag("confirmUpdate")) {
                    Text(if (notice.update.fromRuStore) gameString(R.string.update_now)
                        else gameString(R.string.update_release)) }
                else if (notice is UpdateNotice.StoreReady) MenuTextButton(onClick = { updates
                    .installStore(model) }) { Text(gameString(R.string.install)) }
                else if (notice != UpdateNotice.StoreInstalling) MenuTextButton(onClick = updates::dismiss) {
                    Text(gameString(R.string.acknowledge)) }
            },
            dismissButton = if (notice is UpdateNotice.Available || notice is UpdateNotice.StoreReady) ({
                MenuTextButton(onClick = updates::dismiss, modifier = Modifier.testTag("laterUpdate")) {
                    Text(gameString(R.string.later))
                }
            }) else null)
    }

}

@Composable
private fun updateNoticeMessage(notice: UpdateNotice): String = when (notice) {
    is UpdateNotice.Available -> gameString(R.string.update_versions, BuildConfig.VERSION_NAME,
        notice.update.versionName)
    is UpdateNotice.StoreReady -> gameString(R.string.update_ready, notice.update.versionName)
    UpdateNotice.StoreInstalling -> gameString(R.string.update_installing)
    UpdateNotice.Current -> gameString(R.string.update_current, BuildConfig.VERSION_NAME)
    UpdateNotice.Failed -> gameString(R.string.update_failed)
    is UpdateNotice.RateLimited -> {
        val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,
            java.text.DateFormat.MEDIUM, gameResources().configuration.locales[0])
        gameString(R.string.update_rate_limited, format.format(java.util.Date(notice.retryAtMillis)))
    }
    is UpdateNotice.ManualLimited -> gameString(R.string.update_manual_limited, retryMinutes(notice.retryAfterMillis))
    is UpdateNotice.StoreBackoff -> gameString(R.string.update_store_backoff, retryMinutes(notice.retryAfterMillis))
}

private const val MILLIS_PER_MINUTE = 60_000L

private fun retryMinutes(delayMillis: Long): Long =
    delayMillis / MILLIS_PER_MINUTE + if (delayMillis % MILLIS_PER_MINUTE > 0) 1 else 0
