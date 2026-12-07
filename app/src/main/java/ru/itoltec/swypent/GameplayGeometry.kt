package ru.itoltec.swypent

internal data class GameplayGeometry(val safeTop: Float, val cellHeight: Float)

internal fun gameplayGeometry(height: Float, safeTop: Float): GameplayGeometry =
    GameplayGeometry(safeTop, (height - safeTop).coerceAtLeast(0f) / BoardGeometry.HEIGHT)
