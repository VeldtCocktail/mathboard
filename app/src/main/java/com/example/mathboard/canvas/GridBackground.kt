package com.example.mathboard.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil

/**
 * Draws a grid in world space so panning and zooming are visible on an empty board.
 *
 * Spacing doubles as you zoom out so lines never get denser than [minPixelSpacing]
 * on screen. That also keeps the number of lines drawn per frame small.
 */
internal fun DrawScope.drawGrid(
    viewport: Viewport,
    color: Color,
    baseSpacing: Float = 48f,
    minPixelSpacing: Float = 24f,
) {
    val scale = viewport.scale
    if (!scale.isFinite() || scale <= 0f) return
    var spacing = baseSpacing
    while (spacing * scale < minPixelSpacing) spacing *= 2f

    val visible = viewport.visibleWorldRect(size.width, size.height)

    // Vertical lines
    var wx = ceil(visible.left / spacing) * spacing
    while (wx <= visible.right) {
        val sx = viewport.worldToScreen(wx, 0f).x
        drawLine(color, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
        wx += spacing
    }

    // Horizontal lines
    var wy = ceil(visible.top / spacing) * spacing
    while (wy <= visible.bottom) {
        val sy = viewport.worldToScreen(0f, wy).y
        drawLine(color, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
        wy += spacing
    }
}
