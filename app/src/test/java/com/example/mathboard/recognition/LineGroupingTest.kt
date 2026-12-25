package com.example.mathboard.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineGroupingTest {
    private fun box(i: Int, l: Double, t: Double, r: Double, b: Double) =
        StrokeBox(i, l, t, r, b)

    @Test fun emptyAndNonFinite() {
        assertTrue(LineGrouping.group(emptyList()).isEmpty())
        assertTrue(LineGrouping.group(listOf(box(0, 0.0, Double.NaN, 1.0, 2.0))).isEmpty())
    }

    @Test fun twoLinesSortedTopThenLeft() {
        val lines = LineGrouping.group(listOf(
            box(0, 50.0, 100.0, 80.0, 130.0),   // line 2, right
            box(1, 10.0, 0.0, 40.0, 30.0),      // line 1, left
            box(2, 10.0, 100.0, 40.0, 130.0),   // line 2, left
            box(3, 50.0, 2.0, 80.0, 28.0),      // line 1, right
        ))
        assertEquals(2, lines.size)
        assertEquals(listOf(1, 3), lines[0].strokeIndices)
        assertEquals(listOf(2, 0), lines[1].strokeIndices)
    }

    @Test fun dotOfIStaysWithLine() {
        val lines = LineGrouping.group(listOf(
            box(0, 0.0, 10.0, 20.0, 40.0),
            box(1, 25.0, 0.0, 30.0, 6.0), // dot above the x-height
            box(2, 24.0, 14.0, 32.0, 40.0),
        ))
        assertEquals(1, lines.size)
        assertEquals(3, lines[0].strokeIndices.size)
    }

    @Test fun paragraphBreakOnLargeGap() {
        val lines = LineGrouping.group(listOf(
            box(0, 0.0, 0.0, 50.0, 30.0),
            box(1, 0.0, 40.0, 50.0, 70.0),
            box(2, 0.0, 200.0, 50.0, 230.0),
        ))
        assertEquals(3, lines.size)
        assertTrue(!lines[1].paragraphBreakBefore)
        assertTrue(lines[2].paragraphBreakBefore)
    }
}
