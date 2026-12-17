package ru.itoltec.swypent.screens.info

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Surface
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.onClick
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import ru.itoltec.swypent.R
import ru.itoltec.swypent.gameResources
import ru.itoltec.swypent.gameString
import ru.itoltec.swypent.menu.ActionStyle
import ru.itoltec.swypent.menu.AppActionButton
import ru.itoltec.swypent.menu.LocalMenuSkin
import ru.itoltec.swypent.menu.MenuDialog
import ru.itoltec.swypent.menu.menuSurfaceArt

private const val QR_QUIET_ZONE_MODULES = 4


/** The encoder's four-module margin remains part of the white image in every theme. */
internal fun downloadQrMatrix(url: String): BitMatrix = QRCodeWriter().encode(
    url, BarcodeFormat.QR_CODE, 0, 0,
    mapOf(EncodeHintType.MARGIN to QR_QUIET_ZONE_MODULES)
)

/** Renders at an integer scale so the modules stay crisp when Compose resizes the image. */
internal fun downloadQrBitmap(url: String): Bitmap {
    val matrix = downloadQrMatrix(url)
    val scale = 16
    val width = matrix.width * scale
    val pixels = IntArray(width * width) { android.graphics.Color.WHITE }
    for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
        if (!matrix[x, y]) continue
        for (py in y * scale until (y + 1) * scale) {
            java.util.Arrays.fill(pixels, py * width + x * scale,
                py * width + (x + 1) * scale, android.graphics.Color.BLACK)
        }
    }
    return Bitmap.createBitmap(pixels, width, width, Bitmap.Config.RGB_565)
}

internal fun openAppDownload(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

internal fun shareAppDownload(context: Context, url: String, title: String): Boolean = try {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(send, title))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
internal fun ShareAppDialog(onDismiss: () -> Unit) = DownloadLinkDialog(onDismiss, ruStore = false)

@Composable
internal fun RuStoreShareDialog(onDismiss: () -> Unit) = DownloadLinkDialog(onDismiss, ruStore = true)

@Composable
private fun DownloadLinkDialog(onDismiss: () -> Unit, ruStore: Boolean) {
    val context = LocalContext.current
    val strings = gameResources()
    val url = context.getString(if (ruStore) R.string.rustore_download_url else R.string.app_download_url)
    val qr = remember(url) { downloadQrBitmap(url).asImageBitmap() }
    var actionUnavailable by remember { mutableStateOf(false) }

    MenuDialog(onDismissRequest = onDismiss) {
        Surface(shape = if (LocalMenuSkin.current == null) MaterialTheme.shapes.extraLarge else
                androidx.compose.ui.graphics.RectangleShape,
            color = if (LocalMenuSkin.current == null) MaterialTheme.colorScheme.surface else
                androidx.compose.ui.graphics.Color.Transparent,
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .9f)
                .menuSurfaceArt("dialog")
                .testTag("shareLinkDialog")
                .semantics { onClick(strings.getString(R.string.close)) { onDismiss(); true } }
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }) {
            Column(Modifier.padding(24.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (ruStore) gameString(R.string.rustore_title) else gameString(R.string.github_title),
                    style = MaterialTheme.typography.headlineSmall)
                Text(if (ruStore) gameString(R.string.rustore_scan)
                    else gameString(R.string.github_scan))
                Image(qr, contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                        .testTag(if (ruStore) "apkQr" else "downloadQr")
                        .semantics {
                            contentDescription = strings.getString(if (ruStore) R.string.rustore_qr
                                else R.string.github_qr)
                        },
                    filterQuality = FilterQuality.None)
                Text(url, style = MaterialTheme.typography.bodySmall)
                AppActionButton(gameString(R.string.share_link), ActionStyle.SECONDARY,
                    Modifier.fillMaxWidth().testTag(if (ruStore) "shareApk" else "shareDownload")) {
                    actionUnavailable = !shareAppDownload(context, url, strings.getString(R.string.share_swypent))
                }
                if (actionUnavailable) Text(gameString(R.string.share_unavailable),
                    color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
