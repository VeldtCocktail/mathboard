package com.example.mathboard.canvas

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Half the opening angle of the arrowhead, in radians (about 29 degrees). */
private const val HEAD_HALF_ANGLE = 0.5f

/** A drag whose sideways bow is below this fraction of its length becomes a straight arrow. */
private const val STRAIGHT_RATIO = 0.08f

/** Arrowhead wing length in world units. Grows with the line width. */
internal fun arrowHeadLength(width: Float): Float = 10f + 4f * width

/**
 * Geometry of an arrow: a shaft from [start] to [end] with a head at [end].
 *
 * The shaft is a straight line, or a quadratic Bézier when [control] is set. All values
 * are in world coordinates.
 */
@Immutable
data class ArrowShape(
    val start: Offset,
    val end: Offset,
    val control: Offset? = null,
) {
    /** Straight-line distance from start to end. */
    val length: Float get() = (end - start).getDistance()

    /**
     * The two outer ends of the arrowhead, for a shaft of the given [width]. The head is
     * drawn as wing → tip → wing. It never gets longer than 60% of the arrow so very short
     * arrows still look like arrows.
     */
    fun headWings(width: Float): Pair<Offset, Offset> {
        // Direction the arrow points at its tip: the curve's tangent at t = 1.
        var direction = end - (control ?: start)
        if (direction.getDistance() < 1e-6f) direction = end - start
        val back = atan2(direction.y, direction.x) + PI.toFloat()
        val wing = min(arrowHeadLength(width), length * 0.6f)

        val a = Offset(cos(back + HEAD_HALF_ANGLE), sin(back + HEAD_HALF_ANGLE)) * wing
        val b = Offset(cos(back - HEAD_HALF_ANGLE), sin(back - HEAD_HALF_ANGLE)) * wing
        return (end + a) to (end + b)
    }

    /** The shaft as a polyline (for hit-testing). A curve is sampled in [steps] segments. */
    fun shaftPoints(steps: Int = 16): List<Offset> {
        val c = control ?: return listOf(start, end)
        return List(steps + 1) { i ->
            val t = i / steps.toFloat()
            val u = 1f - t
            start * (u * u) + c * (2f * u * t) + end * (t * t)
        }
    }

    /** Everything that is inked, as polylines: the shaft and the head. */
    fun hitPolylines(width: Float): List<List<Offset>> {
        val (left, right) = headWings(width)
        return listOf(shaftPoints(), listOf(left, end, right))
    }

    /** Converts to the 2 or 3 points stored in a [Stroke] (start, optional control, end). */
    fun toPoints(startTime: Long, endTime: Long): List<StrokePoint> {
        val c = control
        return if (c == null) {
            listOf(
                StrokePoint(start.x, start.y, startTime),
                StrokePoint(end.x, end.y, endTime),
            )
        } else {
            listOf(
                StrokePoint(start.x, start.y, startTime),
                StrokePoint(c.x, c.y, (startTime + endTime) / 2),
                StrokePoint(end.x, end.y, endTime),
            )
        }
    }

    companion object {
        /** Inverse of [toPoints]. */
        fun fromPoints(points: List<StrokePoint>): ArrowShape {
            require(points.size == 2 || points.size == 3) { "An arrow has 2 or 3 points" }
            val s = points.first()
            val e = points.last()
            val c = if (points.size == 3) points[1] else null
            return ArrowShape(Offset(s.x, s.y), Offset(e.x, e.y), c?.let { Offset(it.x, it.y) })
        }

        /**
         * Builds an arrow from the raw points of a drag, or null if the drag has no length yet.
         *
         * Straight: just the first and last point.
         *
         * Curved: the first and last point are the ends, and the sample that strays furthest
         * from the straight chord decides the bend. A quadratic curve bulges half as far as
         * its control point, so the control point is placed twice that far from the chord.
         * Nearly straight drags (see [STRAIGHT_RATIO]) stay straight so a quick flick doesn't
         * produce an accidental curve.
         */
        fun fromDrag(drag: List<StrokePoint>, curved: Boolean): ArrowShape? {
            if (drag.size < 2) return null
            val start = Offset(drag.first().x, drag.first().y)
            val end = Offset(drag.last().x, drag.last().y)
            val chord = end - start
            val len = chord.getDistance()
            if (len < 1e-3f) return null
            if (!curved) return ArrowShape(start, end)

            // Unit normal to the chord.
            val nx = -chord.y / len
            val ny = chord.x / len

            var bow = 0f // signed distance of the furthest sample
            for (p in drag) {
                val d = (p.x - start.x) * nx + (p.y - start.y) * ny
                if (abs(d) > abs(bow)) bow = d
            }
            if (abs(bow) < len * STRAIGHT_RATIO) return ArrowShape(start, end)

            val mid = (start + end) / 2f
            return ArrowShape(start, end, Offset(mid.x + nx * 2f * bow, mid.y + ny * 2f * bow))
        }
    }
}
