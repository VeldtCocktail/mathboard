package com.example.mathboard.canvas

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * The stroke currently being drawn, before the pen lifts.
 *
 * Kept outside the ViewModel on purpose: it changes on every touch sample (hundreds of
 * times per second) and must only trigger a *redraw*, never a recomposition.
 */
@Stable
class LiveStroke {
    private val _points = ArrayList<StrokePoint>()

    /** Bumped on every mutation so draw scopes that read [points] are invalidated. */
    private var revision by mutableIntStateOf(0)

    var colorArgb: Int = 0
        private set

    var width: Float = 1f
        private set

    /**
     * Points so far, in world coordinates. Reading this inside a draw scope subscribes
     * that scope to changes.
     */
    @Suppress("UNUSED_EXPRESSION")
    val points: List<StrokePoint>
        get() {
            revision // snapshot read; this is what triggers the redraw
            return _points
        }

    fun begin(colorArgb: Int, width: Float) {
        _points.clear()
        this.colorArgb = colorArgb
        this.width = width
        revision++
    }

    fun add(point: StrokePoint) {
        val last = _points.lastOrNull()
        // Stylus digitizers repeat identical samples when the pen is held still.
        if (last != null && last.x == point.x && last.y == point.y) return
        _points.add(point)
        revision++
    }

    /** Converts to an immutable [Stroke] and resets. Returns null if nothing was drawn. */
    fun finish(): Stroke? {
        if (_points.isEmpty()) return null
        val stroke = Stroke(points = _points.toList(), colorArgb = colorArgb, width = width)
        discard()
        return stroke
    }

    /** Drops the in-progress stroke (e.g. the system cancelled the gesture). */
    fun discard() {
        _points.clear()
        revision++
    }
}
