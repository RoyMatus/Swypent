package ru.itoltec.swypent.screens.records

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.itoltec.swypent.R
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.gameString

/** Exports only an image; the ongoing run and its result journal are untouched. */
@Composable
internal fun RecordShareAction(score: Long, playerName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val strings = gameResources()
    val name = playerName.ifBlank { gameString(R.string.default_player) }
    val label = gameString(R.string.share_record)
    val scope = rememberCoroutineScope()
    var sharing by remember(score) { mutableStateOf(false) }
    var failed by remember(score) { mutableStateOf(false) }
    Box(modifier) {
        IconButton(enabled = !sharing, modifier = Modifier.size(48.dp).testTag("shareRoundRecord"), onClick = {
            scope.launch {
                sharing = true
                failed = false
                var image: Bitmap? = null
                try {
                    val postcard = withContext(Dispatchers.Default) {
                        AbsolutePostcard.create(strings, name, score).also { image = it }
                    }
                    val send = withContext(Dispatchers.IO) { AbsolutePostcard.shareIntent(context, postcard) }
                    context.startActivity(Intent.createChooser(send, label))
                } catch (_: IOException) { failed = true }
                catch (_: ActivityNotFoundException) { failed = true }
                finally { image?.recycle(); sharing = false }
            }
        }) {
            Icon(Icons.AutoMirrored.Outlined.Send, label, tint = Color.White)
        }
        if (failed) AlertDialog(onDismissRequest = { failed = false },
            title = { Text(gameString(R.string.share_failed)) }, text = { Text(gameString(R.string.try_again)) },
            confirmButton = { TextButton(onClick = { failed = false }) { Text(gameString(R.string.acknowledge)) } })
    }
}
