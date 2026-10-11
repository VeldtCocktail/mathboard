package com.example.mathboard.tools

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {

    @Test
    fun pointToSegmentUsesPerpendicularInTheMiddle() {
        val d = distancePointToSegment(Offset(5f, 3f), Offset(0f, 0f), Offset(10f, 0f))
        assertEquals(3f, d, 1e-4f)
    }

    @Test
    fun pointToSegmentUsesEndpointBeyondTheEnds() {
        val d = distancePointToSegment(Offset(13f, 4f), Offset(0f, 0f), Offset(10f, 0f))
        assertEquals(5f, d, 1e-4f) // 3-4-5 triangle to (10, 0)
    }

    @Test
    fun degenerateSegmentIsAPoint() {
        val d = distancePointToSegment(Offset(3f, 4f), Offset(0f, 0f), Offset(0f, 0f))
        assertEquals(5f, d, 1e-4f)
    }

    @Test
    fun crossingSegmentsHaveZeroDistance() {
        val a = Offset(0f, 0f); val b = Offset(10f, 10f)
        val c = Offset(0f, 10f); val d = Offset(10f, 0f)
        assertTrue(segmentsCross(a, b, c, d))
        assertEquals(0f, distanceSegmentToSegment(a, b, c, d), 0f)
    }

    @Test
    fun parallelSegmentsKeepTheirGap() {
        val d = distanceSegmentToSegment(
            Offset(0f, 0f), Offset(10f, 0f),
            Offset(0f, 4f), Offset(10f, 4f),
        )
        assertEquals(4f, d, 1e-4f)
    }

    @Test
    fun nonCrossingSegmentsMeasureFromTheNearestEndpoint() {
        val a = Offset(0f, 0f); val b = Offset(10f, 0f)
        val c = Offset(12f, -5f); val d = Offset(12f, 5f)
        assertFalse(segmentsCross(a, b, c, d))
        assertEquals(2f, distanceSegmentToSegment(a, b, c, d), 1e-4f)
    }

    @Test
    fun fastEraserSweepCannotSkipAThinStroke() {
        // A vertical line at x = 50; the eraser jumps from x = 0 to x = 100 in one sample.
        val d = distanceSegmentToSegment(
            Offset(0f, 5f), Offset(100f, 5f),
            Offset(50f, 0f), Offset(50f, 10f),
        )
        assertEquals(0f, d, 0f)
    }
}
