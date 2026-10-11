package com.example.mathboard.canvas

import androidx.compose.ui.graphics.Path

/** Nudge that turns a one-point stroke into a visible dot (round caps need a segment). */
private const val DOT_EPSILON = 0.01f

/**
 * Appends [points] to this path as a smooth curve.
 *
 * Each sampled point becomes a quadratic control point, and the curve passes through the
 * midpoints between consecutive samples. This removes the jagged look of raw
 * `lineTo` chains without needing a heavier spline.
 */
internal fun Path.addSmoothedStroke(points: List<StrokePoint>) {
    if (points.isEmpty()) return
    val first = points[0]
    moveTo(first.x, first.y)

    when (points.size) {
        1 -> lineTo(first.x + DOT_EPSILON, first.y)
        2 -> lineTo(points[1].x, points[1].y)
        else -> {
            for (i in 1 until points.size - 1) {
                val control = points[i]
                val next = points[i + 1]
                quadraticBezierTo(
                    control.x, control.y,
                    (control.x + next.x) / 2f, (control.y + next.y) / 2f,
                )
            }
            // The loop ends at a midpoint; finish exactly at the last sample so the
            // ink reaches the pen tip.
            val last = points.last()
            lineTo(last.x, last.y)
        }
    }
}

/**
 * Appends an arrow: the shaft (line or curve) and the two strokes of the head.
 * Drawn with the same round-cap, round-join paint as freehand ink.
 */
internal fun Path.addArrow(shape: ArrowShape, width: Float) {
    moveTo(shape.start.x, shape.start.y)
    val control = shape.control
    if (control == null) {
        lineTo(shape.end.x, shape.end.y)
    } else {
        quadraticBezierTo(control.x, control.y, shape.end.x, shape.end.y)
    }
    val (left, right) = shape.headWings(width)
    moveTo(left.x, left.y)
    lineTo(shape.end.x, shape.end.y)
    lineTo(right.x, right.y)
}
