package com.example.mathboard.canvas

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ArrowShapeTest {

    private fun pts(vararg xy: Pair<Float, Float>) =
        xy.mapIndexed { i, (x, y) -> StrokePoint(x, y, i.toLong()) }

    @Test
    fun straightArrowUsesOnlyEndpoints() {
        val drag = pts(0f to 0f, 50f to 30f, 100f to 0f)
        val shape = ArrowShape.fromDrag(drag, curved = false)!!
        assertEquals(Offset(0f, 0f), shape.start)
        assertEquals(Offset(100f, 0f), shape.end)
        assertNull(shape.control)
    }

    @Test
    fun dragWithoutLengthIsNotAnArrow() {
        assertNull(ArrowShape.fromDrag(pts(5f to 5f), curved = false))
        assertNull(ArrowShape.fromDrag(pts(5f to 5f, 5f to 5f), curved = true))
    }

    @Test
    fun nearlyStraightDragStaysStraightEvenWhenCurved() {
        val drag = pts(0f to 0f, 50f to 2f, 100f to 0f) // 2% bow
        assertNull(ArrowShape.fromDrag(drag, curved = true)!!.control)
    }

    @Test
    fun curvedArrowPeaksWhereTheDragBowedMost() {
        // Chord along +x; the drag bows 20 units in +y at the middle.
        val drag = pts(0f to 0f, 50f to 20f, 100f to 0f)
        val shape = ArrowShape.fromDrag(drag, curved = true)!!
        val control = shape.control!!

        // The control point is twice as far out as the curve's peak (quadratic Bézier property).
        assertEquals(50f, control.x, 1e-3f)
        assertEquals(40f, control.y, 1e-3f)

        // And the flattened curve's middle sample really is ~20 off the chord.
        val mid = shape.shaftPoints(steps = 2)[1]
        assertEquals(20f, mid.y, 1e-3f)
    }

    @Test
    fun bendDirectionFollowsTheDrag() {
        val up = ArrowShape.fromDrag(pts(0f to 0f, 50f to -20f, 100f to 0f), curved = true)!!
        assertTrue(up.control!!.y < 0f)
    }

    @Test
    fun pointsRoundTrip() {
        val straight = ArrowShape(Offset(1f, 2f), Offset(30f, 40f))
        val curved = ArrowShape(Offset(1f, 2f), Offset(30f, 40f), Offset(5f, 50f))
        assertEquals(straight, ArrowShape.fromPoints(straight.toPoints(0, 10)))
        assertEquals(curved, ArrowShape.fromPoints(curved.toPoints(0, 10)))
    }

    @Test
    fun headIsAtTheEndAndSymmetricAboutTheShaft() {
        val shape = ArrowShape(Offset(0f, 0f), Offset(100f, 0f))
        val (a, b) = shape.headWings(width = 2f)

        // Both wings are behind the tip (smaller x) ...
        assertTrue(a.x < 100f && b.x < 100f)
        // ... mirrored across the shaft (y = 0).
        assertEquals(a.x, b.x, 1e-3f)
        assertEquals(a.y, -b.y, 1e-3f)
        assertNotNull(shape.hitPolylines(2f))
    }

    @Test
    fun arrowStrokeBoundsIncludeTheHead() {
        val shape = ArrowShape(Offset(0f, 0f), Offset(100f, 0f))
        val stroke = Stroke(
            points = shape.toPoints(0, 1),
            colorArgb = 0,
            width = 2f,
            kind = StrokeKind.Arrow,
        )
        val (a, _) = shape.headWings(2f)
        assertTrue(stroke.bounds.top <= a.y && abs(a.y) > 0f)
        assertTrue(stroke.bounds.bottom >= -a.y)
    }
}
