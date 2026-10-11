package com.example.mathboard.canvas

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * The stroke currently being drawn, before the pen lifts. Used by the pen and the arrow
 * tool (the eraser has its own state, see [com.example.mathboard.tools.StrokeEraser]).
 *
 * For an arrow, [points] holds the raw drag; the arrow shape is derived from it on demand
 * ([arrowPreview] while dragging, [finish] when the pen lifts).
 *
 * Kept outside the ViewModel on purpose: it changes on every touch sample (hundreds of
 * times per second) and must only trigger a *redraw*, never a recomposition.
 */
@Stable
class LiveStroke {
    private val _points = ArrayList<StrokePoint>()

    /** Bumped on every mutation so draw scopes that read [points] are invalidated. */
    private var revision by mutableIntStateOf(0)

    var kind: StrokeKind = StrokeKind.Freehand
        private set

    var colorArgb: Int = 0
        private set

    var width: Float = 1f
        private set

    /** Arrow only: whether the drag is fitted with a curve. */
    var curved: Boolean = false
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

    fun begin(kind: StrokeKind, colorArgb: Int, width: Float, curved: Boolean = false) {
        _points.clear()
        this.kind = kind
        this.colorArgb = colorArgb
        this.width = width
        this.curved = curved
        revision++
    }

    fun add(point: StrokePoint) {
        val last = _points.lastOrNull()
        // Stylus digitizers repeat identical samples when the pen is held still.
        if (last != null && last.x == point.x && last.y == point.y) return
        _points.add(point)
        revision++
    }

    /** The arrow to preview while dragging, or null if this isn't an arrow / hasn't moved. */
    fun arrowPreview(): ArrowShape? =
        if (kind == StrokeKind.Arrow) ArrowShape.fromDrag(points, curved) else null

    /**
     * Converts to an immutable [Stroke] and resets. Returns null if nothing worth keeping was
     * drawn (e.g. an arrow dragged less than about two line-widths, which is an accidental tap).
     */
    fun finish(): Stroke? {
        if (_points.isEmpty()) return null
        val stroke = when (kind) {
            StrokeKind.Freehand -> Stroke(points = _points.toList(), colorArgb = colorArgb, width = width)
            StrokeKind.Arrow -> {
                val shape = ArrowShape.fromDrag(_points, curved)
                if (shape == null || shape.length < width * 2f) {
                    discard()
                    return null
                }
                Stroke(
                    points = shape.toPoints(_points.first().timestamp, _points.last().timestamp),
                    colorArgb = colorArgb,
                    width = width,
                    kind = StrokeKind.Arrow,
                )
            }
        }
        discard()
        return stroke
    }

    /** Drops the in-progress stroke (e.g. the system cancelled the gesture). */
    fun discard() {
        _points.clear()
        revision++
    }
}
