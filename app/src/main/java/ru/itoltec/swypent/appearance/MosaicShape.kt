package ru.itoltec.swypent.appearance

import ru.itoltec.swypent.game.Cell

/** Decorative clusters used in menu textures and theme samples. */
enum class MosaicShape(val shape: List<Cell>, val box: Int = 3) {
    I(listOf(Cell(0, 1), Cell(1, 1), Cell(2, 1), Cell(x = 3, y = 1)), box = 4),
    O(listOf(Cell(0, 0), Cell(1, 0), Cell(0, 1), Cell(1, 1)), 2),
    T(listOf(Cell(1, 0), Cell(0, 1), Cell(1, 1), Cell(2, 1))),
    S(listOf(Cell(1, 0), Cell(2, 0), Cell(0, 1), Cell(1, 1))),
    Z(listOf(Cell(0, 0), Cell(1, 0), Cell(1, 1), Cell(2, 1))),
    J(listOf(Cell(0, 0), Cell(0, 1), Cell(1, 1), Cell(2, 1))),
    L(listOf(Cell(2, 0), Cell(0, 1), Cell(1, 1), Cell(2, 1)))
}
