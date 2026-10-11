package com.example.mathboard.canvas

import androidx.compose.runtime.Immutable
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
) {
    init {
        require(points.isNotEmpty()) { "A stroke needs at least one point" }
    }

    val startTime: Long get() = points.first().timestamp
    val endTime: Long get() = points.last().timestamp

    /**
     * World-space bounds including half the stroke width. Used to skip strokes that are
     * off-screen. Computed once, on first use. Quadratic curves never leave the convex
     * hull of their control points, so the raw points are enough.
     */
    val bounds: Rect by lazy(LazyThreadSafetyMode.NONE) {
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
        val pad = width / 2f
        Rect(left - pad, top - pad, right + pad, bottom + pad)
    }

    /**
     * Smoothed path in world coordinates, built once and cached so we don't rebuild
     * every committed stroke on every frame. Main thread only (hence no locking).
     */
    val path: Path by lazy(LazyThreadSafetyMode.NONE) {
        Path().apply { addSmoothedStroke(points) }
    }
}
