package com.leonoremods.diomedes.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal object Pixel {
    val Void = Color(0xFF040812)
    val Deep = Color(0xFF0B1630)
    val Blue = Color(0xFF2F6FD6)
    val Glow = Color(0xFF7FB6FF)
    val Silver = Color(0xFFC9D6EA)
    val Gold = Color(0xFFD9B26A)
    val Crimson = Color(0xFF8A2A3A)
}

/** Vertical gradient in pixel bands, faint grid, and sparse pixel stars. Static, so it costs little. */
internal fun DrawScope.drawPixelGrid() {
    val cell = 12.dp.toPx()
    val rows = (size.height / cell).toInt() + 1
    val cols = (size.width / cell).toInt() + 1
    for (r in 0 until rows) {
        drawRect(lerp(Pixel.Void, Pixel.Deep, r.toFloat() / rows), Offset(0f, r * cell), Size(size.width, cell))
    }
    val grid = Pixel.Blue.copy(alpha = 0.06f)
    for (c in 0 until cols step 4) drawRect(grid, Offset(c * cell, 0f), Size(1f, size.height))
    for (r in 0 until rows step 4) drawRect(grid, Offset(0f, r * cell), Size(size.width, 1f))
    for (r in 0 until rows) for (c in 0 until cols) {
        val h = (c * 73856093 xor r * 19349663) and 0x7fffffff
        if (h % 61 == 0) drawRect(Pixel.Glow.copy(alpha = 0.35f), Offset(c * cell, r * cell), Size(cell, cell))
    }
}

/** Stepped border: square corners cut into cells, so it reads as pixel art. */
internal fun Modifier.pixelBorder(color: Color, cell: Dp = 3.dp): Modifier = this.drawWithContent {
    drawContent()
    val c = cell.toPx()
    val w = size.width
    val h = size.height
    drawRect(color, Offset(c, 0f), Size(w - 2 * c, c))
    drawRect(color, Offset(c, h - c), Size(w - 2 * c, c))
    drawRect(color, Offset(0f, c), Size(c, h - 2 * c))
    drawRect(color, Offset(w - c, c), Size(c, h - 2 * c))
}
