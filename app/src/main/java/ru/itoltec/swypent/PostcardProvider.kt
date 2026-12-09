package ru.itoltec.swypent

import androidx.core.content.FileProvider

/** Only the postcard cache directory is exposed; other app files remain private. */
class PostcardProvider : FileProvider()
