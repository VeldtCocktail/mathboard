package com.example.mathboard.export

import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import kotlin.math.max
import kotlin.math.min

/**
 * Converts board strokes to the pure-Kotlin [ExportStroke] shape the document
 * exporters (PDF planning, LaTeX generation) consume. Kept separate so those
 * exporters stay free of Android/Compose types and unit-testable.
 */
fun Stroke.toExportStroke(): ExportStroke = ExportStroke(
    points = points.map { Pt(it.x.toDouble(), it.y.toDouble()) },
    colorArgb = colorArgb,
    width = width.toDouble(),
    kind = when (kind) {
        StrokeKind.Freehand -> ExportStrokeKind.Freehand
        StrokeKind.Arrow -> ExportStrokeKind.Arrow
    },
)

fun List<Stroke>.toExportStrokes(): List<ExportStroke> = map { it.toExportStroke() }

/**
 * World bounds of these strokes plus [margin], computed from the strokes'
 * cached bounds (which already include half the line width and arrowheads).
 * Matches `boundsOf(toExportStrokes(), margin)` without copying every point;
 * used where only the extent is needed (PDF layout, the export dialog).
 * Returns null for an empty board or a non-finite extent.
 */
fun List<Stroke>.worldBounds(margin: Double = EXPORT_MARGIN): WorldBounds? {
    if (isEmpty()) return null
    var left = Double.POSITIVE_INFINITY
    var top = Double.POSITIVE_INFINITY
    var right = Double.NEGATIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    for (stroke in this) {
        val box = stroke.bounds
        left = min(left, box.left.toDouble())
        top = min(top, box.top.toDouble())
        right = max(right, box.right.toDouble())
        bottom = max(bottom, box.bottom.toDouble())
    }
    val bounds = WorldBounds(left, top, right, bottom).expanded(margin)
    if (!bounds.width.isFinite() || !bounds.height.isFinite() ||
        bounds.width <= 0.0 || bounds.height <= 0.0
    ) {
        return null
    }
    return bounds
}
