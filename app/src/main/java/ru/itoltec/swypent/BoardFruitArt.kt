package ru.itoltec.swypent

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp

private const val BOARD_FRUIT_SPAN = 1.16f
private val bananaBitePixel = Offset(150f, 159f)

/** Source pixels; right and bottom are exclusive at alpha >= 8. */
private data class BoardFruitSprite(val drawable: Int, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width = right - left
    val height = bottom - top
    val centerX = (left + right) * .5f
    val centerY = (top + bottom) * .5f
}

private fun Fruit.boardSprite(): BoardFruitSprite = when (this) {
    Fruit.CHERRY -> BoardFruitSprite(
        R.drawable.board_fruit_cherry, left = 19, top = 8, right = 236, bottom = 248
    )
    Fruit.BANANA -> BoardFruitSprite(
        R.drawable.board_fruit_banana, left = 8, top = 14, right = 248, bottom = 242
    )
    Fruit.GRAPES -> BoardFruitSprite(
        R.drawable.board_fruit_grapes, left = 39, top = 8, right = 216, bottom = 248
    )
    Fruit.STRAWBERRY -> BoardFruitSprite(
        R.drawable.board_fruit_strawberry, left = 28, top = 8, right = 228, bottom = 248
    )
    Fruit.APPLE -> BoardFruitSprite(
        R.drawable.board_fruit_apple, left = 24, top = 8, right = 231, bottom = 248
    )
    Fruit.PEAR -> BoardFruitSprite(
        R.drawable.board_fruit_pear, left = 49, top = 8, right = 207, bottom = 248
    )
    Fruit.PINEAPPLE -> BoardFruitSprite(
        R.drawable.board_fruit_pineapple, left = 41, top = 8, right = 215, bottom = 248
    )
    Fruit.WATERMELON -> BoardFruitSprite(
        R.drawable.board_fruit_watermelon, left = 18, top = 8, right = 238, bottom = 248
    )
}

/** Use a point within the fruit's opaque area so the fork appears to touch the cutout. */
internal fun fruitBitePoint(food: Food, cellSize: Size): Offset {
    val center = Offset(cellSize.width * (food.cell.x + .5f), cellSize.height * (food.cell.y + .5f))
    if (food.fruit != Fruit.BANANA) return center

    // The banana curves around its center. Project a measured point inside the edible part of the sprite.
    val sprite = food.fruit.boardSprite()
    val scale = minOf(cellSize.width / sprite.width, cellSize.height / sprite.height) * BOARD_FRUIT_SPAN
    return center + (bananaBitePixel - Offset(sprite.centerX, sprite.centerY)) * scale
}

/** An overlay in the board's coordinate system. Grid and gameplay input belong to its parent. */
@Composable
internal fun BoardFruitArt(food: Food, cellWidth: Dp, cellHeight: Dp) {
    val sprite = remember(food.fruit) { food.fruit.boardSprite() }
    val bitmap = ImageBitmap.imageResource(sprite.drawable)
    val scale = minOf(cellWidth / sprite.width, cellHeight / sprite.height) * BOARD_FRUIT_SPAN
    val centerX = cellWidth * (food.cell.x + .5f)
    val centerY = cellHeight * (food.cell.y + .5f)
    Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = AbsoluteAlignment.TopLeft) {
        Image(
            bitmap = bitmap,
            contentDescription = food.fruit.title,
            modifier = Modifier.absoluteOffset(centerX - scale * sprite.centerX, centerY - scale * sprite.centerY)
                .size(scale * bitmap.width, scale * bitmap.height)
                .testTag("food"),
        )
    }
}
