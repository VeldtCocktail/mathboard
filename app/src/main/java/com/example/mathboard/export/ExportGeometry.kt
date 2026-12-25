package com.example.mathboard.export

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin geometry for document export (PDF / LaTeX).
 *
 * This file deliberately has no Android or Compose dependencies, so the
 * coordinate transforms, bounds and arrow geometry can be unit-tested on the
 * JVM. [com.example.mathboard.canvas.Stroke] values are converted to
 * [ExportStroke] by the adapter in StrokeExportAdapter.kt.
 *
 * Coordinates are world coordinates, exactly as stored on the board: x grows
 * to the right, y grows **downwards**. Exporters that need y-up (TikZ) flip
 * the axis in their own transform.
 */

/** A point in world coordinates. Double, so page transforms lose no precision. */
data class Pt(val x: Double, val y: Double)

/** What an [ExportStroke]'s points mean; mirrors `canvas.StrokeKind`. */
enum class ExportStrokeKind {
    /** Sampled pen path. */
    Freehand,

    /** 2 points (start, end) or 3 points (start, control, end). */
    Arrow,
}

/**
 * One stroke, in the shape the document exporters consume.
 *
 * @param colorArgb Packed ARGB colour, as stored on the board.
 * @param width Stroke width in world units.
 */
data class ExportStroke(
    val points: List<Pt>,
    val colorArgb: Int,
    val width: Double,
    val kind: ExportStrokeKind = ExportStrokeKind.Freehand,
) {
    init {
        require(points.isNotEmpty()) { "A stroke needs at least one point" }
        require(width.isFinite() && width > 0.0) { "Stroke width must be positive and finite" }
        require(points.all { it.x.isFinite() && it.y.isFinite() }) {
            "Stroke points must be finite"
        }
        if (kind == ExportStrokeKind.Arrow) {
            require(points.size == 2 || points.size == 3) { "An arrow needs 2 or 3 points" }
        }
    }

    val alpha: Int get() = colorArgb ushr 24 and 0xFF
    val red: Int get() = colorArgb ushr 16 and 0xFF
    val green: Int get() = colorArgb ushr 8 and 0xFF
    val blue: Int get() = colorArgb and 0xFF
}

/** An axis-aligned rectangle in world coordinates. */
data class WorldBounds(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val width: Double get() = right - left
    val height: Double get() = bottom - top

    fun expanded(margin: Double): WorldBounds =
        WorldBounds(left - margin, top - margin, right + margin, bottom + margin)

    fun intersects(other: WorldBounds): Boolean =
        left <= other.right && right >= other.left &&
            top <= other.bottom && bottom >= other.top
}

/** Empty space around the content in exported documents, in world units. */
const val EXPORT_MARGIN = 24.0

/**
 * Arrowhead wing length in world units. Mirrors `canvas.arrowHeadLength`
 * (which is internal to the canvas package); keep the two in sync.
 */
fun exportArrowHeadLength(width: Double): Double = 10.0 + 4.0 * width

/**
 * The union of every stroke's bounds — including half the line width, and the
 * arrowhead for arrows, matching `Stroke.bounds` — plus [margin] on each side.
 *
 * Returns null if there are no strokes, or if the extent overflows to a
 * non-finite size (extreme coordinates), where no sane page layout exists.
 */
fun boundsOf(strokes: List<ExportStroke>, margin: Double = EXPORT_MARGIN): WorldBounds? {
    if (strokes.isEmpty()) return null
    var left = Double.POSITIVE_INFINITY
    var top = Double.POSITIVE_INFINITY
    var right = Double.NEGATIVE_INFINITY
    var bottom = Double.NEGATIVE_INFINITY
    for (stroke in strokes) {
        val pad = stroke.width / 2.0 +
            if (stroke.kind == ExportStrokeKind.Arrow) exportArrowHeadLength(stroke.width) else 0.0
        for (p in stroke.points) {
            left = min(left, p.x - pad)
            top = min(top, p.y - pad)
            right = max(right, p.x + pad)
            bottom = max(bottom, p.y + pad)
        }
    }
    val bounds = WorldBounds(left, top, right, bottom).expanded(margin)
    if (!bounds.width.isFinite() || !bounds.height.isFinite() ||
        bounds.width <= 0.0 || bounds.height <= 0.0
    ) {
        return null
    }
    return bounds
}

/**
 * The two outer ends of an arrow's head, in world coordinates. The head is
 * drawn as wing → tip → wing. Mirrors `canvas.ArrowShape.headWings`,
 * including the cap that keeps the head under 60% of a short arrow's length;
 * keep the two in sync.
 */
fun arrowHeadWings(stroke: ExportStroke): Pair<Pt, Pt> {
    require(stroke.kind == ExportStrokeKind.Arrow) { "Only arrows have a head" }
    val start = stroke.points.first()
    val end = stroke.points.last()
    val control = if (stroke.points.size == 3) stroke.points[1] else null

    // Direction the arrow points at its tip: the curve's tangent at t = 1.
    var dx = end.x - (control ?: start).x
    var dy = end.y - (control ?: start).y
    if (dx * dx + dy * dy < 1e-12) {
        dx = end.x - start.x
        dy = end.y - start.y
    }
    val length = kotlin.math.hypot(end.x - start.x, end.y - start.y)
    val back = atan2(dy, dx) + PI
    val wing = min(exportArrowHeadLength(stroke.width), length * 0.6)

    val a = Pt(end.x + cos(back + HEAD_HALF_ANGLE) * wing, end.y + sin(back + HEAD_HALF_ANGLE) * wing)
    val b = Pt(end.x + cos(back - HEAD_HALF_ANGLE) * wing, end.y + sin(back - HEAD_HALF_ANGLE) * wing)
    return a to b
}

/** Half the opening angle of the arrowhead, in radians (about 29 degrees). */
private const val HEAD_HALF_ANGLE = 0.5
