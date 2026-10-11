package com.example.mathboard.tools

import androidx.compose.ui.geometry.Offset

/** Shortest distance from point [p] to the segment [a]–[b]. */
internal fun distancePointToSegment(p: Offset, a: Offset, b: Offset): Float {
    val abx = b.x - a.x
    val aby = b.y - a.y
    val lengthSq = abx * abx + aby * aby
    if (lengthSq == 0f) return (p - a).getDistance() // degenerate segment = a point
    val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lengthSq).coerceIn(0f, 1f)
    return (p - Offset(a.x + abx * t, a.y + aby * t)).getDistance()
}

/** Twice the signed area of triangle o-a-b; the sign says which side of o→a the point b is on. */
private fun cross(o: Offset, a: Offset, b: Offset): Float =
    (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

/** True if segments [a]–[b] and [c]–[d] properly cross each other. */
internal fun segmentsCross(a: Offset, b: Offset, c: Offset, d: Offset): Boolean {
    val d1 = cross(a, b, c)
    val d2 = cross(a, b, d)
    val d3 = cross(c, d, a)
    val d4 = cross(c, d, b)
    return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
        ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
}

/**
 * Shortest distance between segments [a]–[b] and [c]–[d].
 *
 * If they cross it is 0. Otherwise the closest points always include an endpoint of one
 * of the segments, so checking the four endpoint-to-segment distances is enough. This
 * also covers touching and collinear-overlapping segments.
 */
internal fun distanceSegmentToSegment(a: Offset, b: Offset, c: Offset, d: Offset): Float {
    if (segmentsCross(a, b, c, d)) return 0f
    return minOf(
        distancePointToSegment(a, c, d),
        distancePointToSegment(b, c, d),
        distancePointToSegment(c, a, b),
        distancePointToSegment(d, a, b),
    )
}
