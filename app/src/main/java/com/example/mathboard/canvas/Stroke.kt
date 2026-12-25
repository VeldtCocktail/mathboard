package com.example.mathboard.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import java.util.UUID

/**
 * One sampled point of a stroke, in **world coordinates** (the infinite canvas space,
 * not screen pixels).
 *
 * @param timestamp Event time in milliseconds ([android.view.MotionEvent.getEventTime] base).
 *   Only differences matter, which is what handwriting recognition needs later.
 * @param pressure Raw stylus pressure. Stored now so later phases can vary width with it.
 */
@Immutable
data class StrokePoint(
    val x: Float,
    val y: Float,
    val timestamp: Long,
    val pressure: Float = 1f,
)

/** What a [Stroke]'s points mean. */
enum class StrokeKind {
    /** Sampled pen path, drawn as a smoothed curve through all points. */
    Freehand,

    /** 2 points (start, end) or 3 points (start, control, end); see [ArrowShape]. */
    Arrow,
}

/**
 * A finished stroke. Immutable, so it can be shared safely with Compose, the undo
 * history, and later the recognizer and exporters.
 *
 * @param colorArgb Packed ARGB color (plain Int keeps the model free of UI types).
 * @param width Stroke width in world units.
 */
@Immutable
data class Stroke(
    val points: List<StrokePoint>,
    val colorArgb: Int,
    val width: Float,
    val id: String = UUID.randomUUID().toString(),
    val kind: StrokeKind = StrokeKind.Freehand,
) {
    init {
        require(points.isNotEmpty()) { "A stroke needs at least one point" }
        // Non-finite geometry poisons bounds, the grid, export sizing and JSON encoding
        // (org.json refuses NaN/Infinity), so reject it at the model boundary.
        require(width.isFinite() && width > 0f) { "Stroke width must be positive and finite" }
        require(points.all { it.x.isFinite() && it.y.isFinite() && it.pressure.isFinite() }) {
            "Stroke points must be finite"
        }
        if (kind == StrokeKind.Arrow) {
            require(points.size == 2 || points.size == 3) { "An arrow needs 2 or 3 points" }
        }
    }

    // The lazies below are PUBLICATION (not NONE) because the image exporter reads `bounds`
    // from a background thread while the UI thread may be reading it too. That is harmless:
    // the value is computed from immutable points, so at worst it is computed twice.
    val startTime: Long get() = points.first().timestamp
    val endTime: Long get() = points.last().timestamp

    /** The arrow geometry, or null for freehand strokes. */
    val arrow: ArrowShape? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (kind == StrokeKind.Arrow) ArrowShape.fromPoints(points) else null
    }

    /**
     * World-space bounds including half the stroke width (and the arrowhead for arrows).
     * Used to skip strokes that are off-screen and to cheaply reject eraser hits.
     * Computed once, on first use. Quadratic curves never leave the convex hull of their
     * control points, so the raw points are enough.
     */
    val bounds: Rect by lazy(LazyThreadSafetyMode.PUBLICATION) {
        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (p in points) {
            if (p.x < left) left = p.x
            if (p.x > right) right = p.x
            if (p.y < top) top = p.y
            if (p.y > bottom) bottom = p.y
        }
        val pad = width / 2f + if (kind == StrokeKind.Arrow) arrowHeadLength(width) else 0f
        Rect(left - pad, top - pad, right + pad, bottom + pad)
    }

    /**
     * Path in world coordinates, built once and cached so we don't rebuild every committed
     * stroke on every frame. Main thread only (hence no locking): background work such as
     * image export builds its own paths instead of using this one.
     */
    val path: Path by lazy(LazyThreadSafetyMode.NONE) {
        Path().apply {
            val shape = arrow
            if (shape != null) addArrow(shape, width) else addSmoothedStroke(points)
        }
    }

    /**
     * The inked geometry as polylines (world coordinates), for hit-testing by the eraser.
     * Freehand is one polyline through the raw points; an arrow is its shaft plus its head.
     */
    val hitPolylines: List<List<Offset>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        arrow?.hitPolylines(width) ?: listOf(points.map { Offset(it.x, it.y) })
    }
}
