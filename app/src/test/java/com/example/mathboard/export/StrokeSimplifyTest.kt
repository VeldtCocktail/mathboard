package com.example.mathboard.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class StrokeSimplifyTest {

    @Test
    fun collinearPointsCollapseToEndpoints() {
        val points = (0..10).map { Pt(it * 10.0, it * 5.0) }
        assertEquals(listOf(points.first(), points.last()), StrokeSimplify.simplify(points, 0.1))
    }

    @Test
    fun aSpikeIsKept() {
        val points = listOf(Pt(0.0, 0.0), Pt(50.0, 0.0), Pt(50.0, 40.0), Pt(100.0, 0.0))
        val simplified = StrokeSimplify.simplify(points, 1.0)
        assertTrue(Pt(50.0, 40.0) in simplified)
        assertEquals(points.first(), simplified.first())
        assertEquals(points.last(), simplified.last())
    }

    @Test
    fun smallWigglesWithinEpsilonAreDropped() {
        // Every interior point is within 0.5 of the straight line.
        val points = (0..20).map { Pt(it * 10.0, if (it % 2 == 0) 0.0 else 0.5) }
        assertEquals(2, StrokeSimplify.simplify(points, 1.0).size)
        // ...but a tighter tolerance keeps them.
        assertTrue(StrokeSimplify.simplify(points, 0.1).size > 2)
    }

    @Test
    fun zeroEpsilonKeepsEverything() {
        val points = listOf(Pt(0.0, 0.0), Pt(1.0, 1.0), Pt(2.0, 0.0), Pt(3.0, 1.0))
        assertEquals(points, StrokeSimplify.simplify(points, 0.0))
    }

    @Test
    fun oneAndTwoPointsPassThrough() {
        assertEquals(listOf(Pt(1.0, 2.0)), StrokeSimplify.simplify(listOf(Pt(1.0, 2.0)), 1.0))
        val two = listOf(Pt(0.0, 0.0), Pt(5.0, 5.0))
        assertEquals(two, StrokeSimplify.simplify(two, 1.0))
    }

    @Test
    fun duplicatePointsDoNotBreakIt() {
        val points = listOf(Pt(0.0, 0.0), Pt(0.0, 0.0), Pt(10.0, 0.0), Pt(10.0, 0.0))
        val simplified = StrokeSimplify.simplify(points, 0.1)
        assertEquals(Pt(0.0, 0.0), simplified.first())
        assertEquals(Pt(10.0, 0.0), simplified.last())
    }

    @Test
    fun distanceIsToTheSegmentNotTheInfiniteLine() {
        // Past the end of the segment: distance is to the endpoint (3-4-5).
        assertEquals(5.0, StrokeSimplify.distanceToSegment(Pt(13.0, 4.0), Pt(0.0, 0.0), Pt(10.0, 0.0)), 1e-9)
        assertEquals(4.0, StrokeSimplify.distanceToSegment(Pt(5.0, 4.0), Pt(0.0, 0.0), Pt(10.0, 0.0)), 1e-9)
        // Degenerate segment behaves like a point.
        assertEquals(5.0, StrokeSimplify.distanceToSegment(Pt(3.0, 4.0), Pt(0.0, 0.0), Pt(0.0, 0.0)), 1e-9)
    }

    @Test
    fun veryLongStrokeSimplifiesWithoutStackOverflow() {
        val points = (0 until 50_000).map { Pt(it * 0.1, sin(it * 0.01) * 20.0) }
        val simplified = StrokeSimplify.simplify(points, 0.5)
        assertTrue(simplified.size < points.size / 10)
        assertEquals(points.first(), simplified.first())
        assertEquals(points.last(), simplified.last())
    }
}
