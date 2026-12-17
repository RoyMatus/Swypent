package ru.itoltec.swypent.screens.info

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import ru.itoltec.swypent.R

/** Developer contact with a display address, copyable text, and an external URI. */
internal enum class DeveloperContact(@param:StringRes @get:StringRes val title: Int,
    val address: String, val uri: String) {
    EMAIL(R.string.contact_email, "piligrim18@gmail.com", "mailto:piligrim18@gmail.com"),
    TELEGRAM(R.string.contact_telegram, "@RoyMatus", "https://t.me/RoyMatus"),
    WEBSITE(R.string.website, "https://itoltec.ru/", "https://itoltec.ru/");

    /** Builds an email or browser intent without sending any message on the user's behalf. */
    fun intent(): Intent = Intent(if (this == EMAIL) Intent.ACTION_SENDTO else Intent.ACTION_VIEW, Uri.parse(uri))
}
