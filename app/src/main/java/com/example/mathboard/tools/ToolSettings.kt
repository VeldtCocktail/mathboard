package com.example.mathboard.tools

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.mathboard.canvas.InteractionMode

/**
 * What the user currently has selected in the toolbar. Shared by all boards, so switching
 * boards keeps your pen. Every property is Compose state: the toolbar reads it to render,
 * and the input handler reads it (outside composition) at the start of each gesture.
 *
 * Not persisted across app restarts yet.
 */
@Stable
class ToolSettings {
    var tool by mutableStateOf(ToolType.Pen)

    /** Active color, used by the pen and the arrow tool. */
    var colorArgb by mutableIntStateOf(PenPalette.BLACK)

    /** The color behind the "custom" swatch. */
    var customColorArgb by mutableIntStateOf(PenPalette.DEFAULT_CUSTOM)

    /** Stroke width in dp (on-screen size at the moment of drawing). */
    var widthDp by mutableFloatStateOf(DEFAULT_WIDTH_DP)

    /** Arrow tool: fit a curve to the drag instead of a straight line. */
    var curvedArrows by mutableStateOf(false)

    /** What finger / ball-tip-pen touches do (the "Draw" checkbox). */
    var mode by mutableStateOf(InteractionMode.Draw)

    companion object {
        const val MIN_WIDTH_DP = 1f
        const val MAX_WIDTH_DP = 24f
        const val DEFAULT_WIDTH_DP = 3f
    }
}
