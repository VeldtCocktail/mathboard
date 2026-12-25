package com.example.mathboard.export

import com.example.mathboard.canvas.ArrowShape
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.example.mathboard.canvas.StrokePoint
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max

/** Tests the sizing logic; actually drawing needs a real Bitmap, so it isn't covered here. */
class BoardImageRendererTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = 10f) = Stroke(
        points = listOf(StrokePoint(x1, y1, 0L), StrokePoint(x2, y2, 1L)),
        colorArgb = 0xFF000000.toInt(),
        width = width,
    )

    @Test
    fun noStrokesMeansNothingToExport() {
        assertNull(BoardImageRenderer.plan(emptyList()))
    }

    @Test
    fun coversAllStrokesEvenFarApart() {
        // One stroke far left/top, one far right/bottom: the image must span both.
        val plan = BoardImageRenderer.plan(
            listOf(line(-5000f, -3000f, -4900f, -3000f), line(4900f, 2900f, 5000f, 2900f)),
        )!!
        assertTrue(plan.left <= -5000f)
        assertTrue(plan.top <= -3000f)
        assertTrue(plan.left + plan.widthPx / plan.scale >= 5000f)
        assertTrue(plan.top + plan.heightPx / plan.scale >= 2900f)
    }

    @Test
    fun includesLineWidthAndMargin() {
        val plan = BoardImageRenderer.plan(listOf(line(0f, 0f, 2000f, 0f, width = 10f)))!!
        // Stroke bounds are -5..2005 horizontally; the margin adds MARGIN on each side.
        assertEquals(-5f - BoardImageRenderer.MARGIN, plan.left, 1e-3f)
        assertEquals(-5f - BoardImageRenderer.MARGIN, plan.top, 1e-3f)
        assertEquals(1f, plan.scale, 1e-6f) // already big enough: 1 world unit = 1 px
    }

    @Test
    fun arrowheadIsInsideTheImage() {
        val shape = ArrowShape(Offset(0f, 0f), Offset(1500f, 0f))
        val arrow = Stroke(
            points = shape.toPoints(0, 1),
            colorArgb = 0,
            width = 8f,
            kind = StrokeKind.Arrow,
        )
        val plan = BoardImageRenderer.plan(listOf(arrow))!!
        val (wing, _) = shape.headWings(8f)
        // The arrow is horizontal, so the head's wings stick out above and below the shaft.
        val headTop = -kotlin.math.abs(wing.y)
        val headBottom = kotlin.math.abs(wing.y)
        assertTrue("head cut off at the top", headTop >= plan.top)
        assertTrue("head cut off at the bottom", headBottom <= plan.top + plan.heightPx / plan.scale)
    }

    @Test
    fun smallDrawingsAreScaledUpToAReadableSize() {
        val plan = BoardImageRenderer.plan(listOf(line(0f, 0f, 100f, 0f)))!!
        assertTrue(plan.scale > 1f)
        assertEquals(BoardImageRenderer.MIN_LONG_SIDE_PX.toInt(), max(plan.widthPx, plan.heightPx))
    }

    @Test
    fun hugeDrawingsAreScaledDownToFitInMemory() {
        val plan = BoardImageRenderer.plan(listOf(line(0f, 0f, 40_000f, 0f)))!!
        assertTrue(plan.scale < 1f)
        assertTrue(max(plan.widthPx, plan.heightPx) <= BoardImageRenderer.MAX_LONG_SIDE_PX.toInt())
    }

    @Test
    fun hugeSquareDrawingsRespectThePixelBudget() {
        val plan = BoardImageRenderer.plan(
            listOf(line(0f, 0f, 20_000f, 0f), line(0f, 20_000f, 20_000f, 20_000f)),
        )!!
        val pixels = plan.widthPx.toLong() * plan.heightPx
        assertTrue("$pixels pixels", pixels <= BoardImageRenderer.MAX_PIXELS * 1.01f)
        assertNotNull(plan)
    }

    @Test
    fun extremeCoordinatesHaveNoExportPlan() {
        // Width overflows to Infinity; a 1x1 "plan" would be a lie.
        assertNull(BoardImageRenderer.plan(listOf(line(-3e38f, 0f, 3e38f, 0f))))
    }

    @Test
    fun dimensionsAreNeverZero() {
        val dot = Stroke(
            points = listOf(StrokePoint(5f, 5f, 0L)),
            colorArgb = 0,
            width = 0.5f,
        )
        val plan = BoardImageRenderer.plan(listOf(dot))!!
        assertTrue(plan.widthPx >= 1 && plan.heightPx >= 1)
    }
}
