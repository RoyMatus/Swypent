package ru.itoltec.swypent

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.filters.SdkSuppress
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import ru.itoltec.swypent.session.GameViewModel

@SdkSuppress(minSdkVersion = 26)
class ContactsShareLinksTest {
    @get:Rule(order = 0) val storage = IsolatedStorageRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun ruStoreQrAndDisplayedLinkUseOfficialListing() {
        openShareDialog("downloadApk")
        assertShareLink("apkQr", EXPECTED_RUSTORE_SHARE_URL)
        compose.onNodeWithText("Swypent в RuStore").performScrollTo().assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithTag("downloadApk").assertIsDisplayed()
        compose.onNodeWithText("RuStore").assertIsDisplayed()
    }

    @Test fun gitHubQrAndDisplayedLinkStillUseRepository() {
        openShareDialog("shareApp")
        assertShareLink("downloadQr", "https://github.com/RoyMatus/Swypent")
    }

    private fun openShareDialog(tag: String) {
        val model = ViewModelProvider(compose.activity)[GameViewModel::class.java]
        compose.runOnIdle { model.navigation.finishLaunchIntro() }
        compose.onNodeWithTag("contacts").performClick()
        compose.onNodeWithTag("contactsPage").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performClick()
    }

    private fun assertShareLink(qrTag: String, expectedUrl: String) {
        val bitmap = compose.onNodeWithTag(qrTag).performScrollTo().captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)))
        assertEquals(expectedUrl, decoded.text)
        val dialogLink = hasText(expectedUrl) and hasAnyAncestor(hasTestTag("shareLinkDialog"))
        compose.onNode(dialogLink).performScrollTo().assertIsDisplayed()
    }
}

internal const val EXPECTED_RUSTORE_SHARE_URL = "https://www.rustore.ru/catalog/app/ru.itoltec.swypent"
