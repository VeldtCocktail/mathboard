package com.example.mathboard.export

import kotlin.math.hypot

/**
 * Polyline simplification for text-based export (TikZ).
 *
 * A handwriting stroke can hold thousands of sampled points; writing them all
 * into a .tex file makes it huge and slow to compile, while most samples sit
 * almost exactly on the line between their neighbours. The
 * Ramer–Douglas–Peucker algorithm keeps only the points that matter: every
 * dropped point lies within [epsilon] world units of the simplified polyline,
 * so the shape is preserved to a known tolerance.
 *
 * Pure Kotlin, iterative (an explicit stack, not recursion), so a very long
 * stroke cannot overflow the call stack.
 */
object StrokeSimplify {

    /**
     * Returns a subsequence of [points] (endpoints always kept) that stays
     * within [epsilon] of the original polyline. An epsilon of 0 (or less)
     * keeps every point.
     */
    fun simplify(points: List<Pt>, epsilon: Double): List<Pt> {
        if (points.size <= 2 || epsilon <= 0.0) return points

        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true

        // Ranges still to examine, as (first, last) index pairs.
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)
        while (stack.isNotEmpty()) {
            val (first, last) = stack.removeLast()
            if (last <= first + 1) continue

            val a = points[first]
            val b = points[last]
            var farthest = -1
            var farthestDistance = epsilon
            for (i in first + 1 until last) {
                val d = distanceToSegment(points[i], a, b)
                if (d > farthestDistance) {
                    farthestDistance = d
                    farthest = i
                }
            }
            if (farthest >= 0) {
                keep[farthest] = true
                stack.addLast(first to farthest)
                stack.addLast(farthest to last)
            }
        }

        return points.filterIndexed { index, _ -> keep[index] }
    }

    /** Shortest distance from [p] to the segment [a]–[b] (not the infinite line). */
    internal fun distanceToSegment(p: Pt, a: Pt, b: Pt): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return hypot(p.x - a.x, p.y - a.y)
        // Project p onto the segment, clamped to its ends.
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }
}
