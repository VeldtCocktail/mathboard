package com.example.mathboard.canvas

import org.junit.Assert.assertThrows
import org.junit.Test

class StrokeTest {

    private fun stroke(
        points: List<StrokePoint> = listOf(StrokePoint(0f, 0f, 0L)),
        width: Float = 3f,
    ) = Stroke(points = points, colorArgb = 0, width = width)

    @Test
    fun nonFiniteGeometryIsRejected() {
        // NaN/Infinity would poison bounds, export sizing and JSON encoding.
        assertThrows(IllegalArgumentException::class.java) {
            stroke(points = listOf(StrokePoint(Float.NaN, 0f, 0L)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            stroke(points = listOf(StrokePoint(0f, Float.POSITIVE_INFINITY, 0L)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            stroke(points = listOf(StrokePoint(0f, 0f, 0L, pressure = Float.NaN)))
        }
    }

    @Test
    fun nonPositiveWidthIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { stroke(width = 0f) }
        assertThrows(IllegalArgumentException::class.java) { stroke(width = -1f) }
        assertThrows(IllegalArgumentException::class.java) { stroke(width = Float.NaN) }
    }
}
