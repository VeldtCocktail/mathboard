package com.example.mathboard.canvas

import android.graphics.Matrix
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * A saved camera position: uniform [scale] plus the screen-pixel translation of the world
 * origin. Enough to restore a board to where the user left it (there is no rotation).
 */
data class ViewState(val scale: Float, val translateX: Float, val translateY: Float) {
    companion object {
        val Identity = ViewState(1f, 0f, 0f)
    }
}

/**
 * The camera over the infinite canvas.
 *
 * Strokes live in *world* coordinates and never change when the user pans or zooms.
 * The only thing that changes is [matrix], which maps world → screen. Because the
 * world is unbounded floats, the canvas is effectively infinite.
 *
 * [matrix] is Compose snapshot state, so reading it inside a draw scope redraws on
 * pan/zoom without recomposing anything. Treat the returned Matrix as read-only; every
 * update replaces it with a new instance.
 */
@Stable
class Viewport(
    private val minScale: Float = 0.05f,
    private val maxScale: Float = 20f,
) {
    /** World → screen. */
    var matrix: Matrix by mutableStateOf(Matrix())
        private set

    /** Screen → world, kept in sync with [matrix]. */
    private var inverse = Matrix()

    // Scratch buffers (main thread only) to avoid per-touch-event allocations.
    private val values = FloatArray(9)
    private val point = FloatArray(2)

    /** Current zoom factor (1 = one world unit per pixel). */
    val scale: Float
        get() {
            matrix.getValues(values)
            return values[Matrix.MSCALE_X]
        }

    /** The current camera position, for saving. */
    fun snapshot(): ViewState {
        matrix.getValues(values)
        return ViewState(values[Matrix.MSCALE_X], values[Matrix.MTRANS_X], values[Matrix.MTRANS_Y])
    }

    /** Jumps to a saved camera position (scale is clamped to the allowed range). */
    fun restore(view: ViewState) {
        if (!view.scale.isFinite() || !view.translateX.isFinite() || !view.translateY.isFinite()) return
        val s = view.scale.coerceIn(minScale, maxScale)
        val next = Matrix()
        next.setScale(s, s)
        next.postTranslate(view.translateX, view.translateY)
        val nextInverse = Matrix()
        if (!next.invert(nextInverse)) return
        inverse = nextInverse
        matrix = next
    }

    /** Converts a screen position (e.g. from a MotionEvent) to world coordinates. */
    fun screenToWorld(x: Float, y: Float): Offset {
        point[0] = x
        point[1] = y
        inverse.mapPoints(point)
        return Offset(point[0], point[1])
    }

    /** Converts a world position to screen pixels. */
    fun worldToScreen(x: Float, y: Float): Offset {
        point[0] = x
        point[1] = y
        matrix.mapPoints(point)
        return Offset(point[0], point[1])
    }

    /** The part of the world currently visible in a view of the given pixel size. */
    fun visibleWorldRect(width: Float, height: Float): Rect {
        val topLeft = screenToWorld(0f, 0f)
        val bottomRight = screenToWorld(width, height)
        return Rect(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
    }

    /**
     * Applies one step of a pan/zoom gesture.
     *
     * The world point that was under [fromFocal] ends up under [toFocal], and the scale
     * is multiplied by [zoom] (clamped to the allowed range). Doing zoom and pan in one
     * step keeps the content "stuck" to the fingers.
     */
    fun transformBy(fromFocal: Offset, toFocal: Offset, zoom: Float) {
        // A NaN/infinite zoom or focal point would poison the matrix for good
        // (and make drawGrid loop forever); ignore such a step instead.
        if (!zoom.isFinite() || zoom <= 0f) return
        if (!fromFocal.x.isFinite() || !fromFocal.y.isFinite() ||
            !toFocal.x.isFinite() || !toFocal.y.isFinite()
        ) return
        val current = scale
        if (!current.isFinite() || current <= 0f) return
        val factor = (current * zoom).coerceIn(minScale, maxScale) / current

        val next = Matrix(matrix)
        next.postScale(factor, factor, fromFocal.x, fromFocal.y)
        next.postTranslate(toFocal.x - fromFocal.x, toFocal.y - fromFocal.y)

        val nextInverse = Matrix()
        if (!next.invert(nextInverse)) return // degenerate; keep the old transform
        inverse = nextInverse
        matrix = next
    }
}
