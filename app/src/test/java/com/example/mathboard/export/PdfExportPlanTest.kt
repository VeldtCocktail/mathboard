package com.example.mathboard.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfExportPlanTest {

    private fun stroke(x1: Double, y1: Double, x2: Double, y2: Double, width: Double = 4.0) =
        ExportStroke(listOf(Pt(x1, y1), Pt(x2, y2)), 0xFF000000.toInt(), width)

    @Test
    fun boundsIncludeWidthAndMargin() {
        val bounds = boundsOf(listOf(stroke(0.0, 0.0, 100.0, 50.0, width = 10.0)))!!
        // Half the width (5) plus the 24-unit margin on every side.
        assertEquals(-29.0, bounds.left, 1e-9)
        assertEquals(-29.0, bounds.top, 1e-9)
        assertEquals(129.0, bounds.right, 1e-9)
        assertEquals(79.0, bounds.bottom, 1e-9)
    }

    @Test
    fun boundsIncludeArrowhead() {
        val arrow = ExportStroke(
            listOf(Pt(0.0, 0.0), Pt(100.0, 0.0)),
            0xFF000000.toInt(),
            width = 5.0,
            kind = ExportStrokeKind.Arrow,
        )
        val bounds = boundsOf(listOf(arrow), margin = 0.0)!!
        // Pad is width/2 + arrowhead length (10 + 4*5 = 30).
        assertEquals(-32.5, bounds.left, 1e-9)
        assertEquals(132.5, bounds.right, 1e-9)
    }

    @Test
    fun noStrokesOrExtremeExtentMeansNoPlan() {
        assertNull(boundsOf(emptyList()))
        assertNull(PdfExportPlanner.plan(emptyList()))
        assertNull(PdfExportPlanner.plan(listOf(stroke(-3e38, 0.0, 3e38, 0.0))))
    }

    @Test
    fun smallBoardIsOneCentredPageEnlargedToFill() {
        val plan = PdfExportPlanner.plan(listOf(stroke(0.0, 0.0, 200.0, 100.0)))!!
        assertEquals(1, plan.pageCount)
        assertTrue(plan.scale > PdfExportPlanner.BASE_SCALE_PT)
        // The bounds' top-left and bottom-right land symmetrically inside
        // the content rectangle (centred, nothing clipped).
        val topLeft = plan.worldToPage(0, Pt(plan.bounds.left, plan.bounds.top))
        val bottomRight = plan.worldToPage(0, Pt(plan.bounds.right, plan.bounds.bottom))
        assertTrue(topLeft.x >= plan.contentLeftPt)
        assertTrue(topLeft.y >= plan.contentTopPt)
        assertTrue(bottomRight.x <= plan.contentLeftPt + plan.contentWidthPt + 1e-6)
        assertTrue(bottomRight.y <= plan.contentTopPt + plan.contentHeightPt + 1e-6)
        val leftGap = topLeft.x - plan.contentLeftPt
        val rightGap = plan.contentLeftPt + plan.contentWidthPt - bottomRight.x
        assertEquals(leftGap, rightGap, 1e-6)
    }

    @Test
    fun tinyBoardScaleIsCapped() {
        val plan = PdfExportPlanner.plan(listOf(stroke(0.0, 0.0, 1.0, 1.0, width = 1.0)))!!
        assertEquals(1, plan.pageCount)
        assertEquals(PdfExportPlanner.MAX_SCALE_PT, plan.scale, 1e-9)
    }

    @Test
    fun largeBoardTilesAtNaturalScale() {
        // ~4000x3000 world units: far too big for one page at 0.5 pt/unit.
        val plan = PdfExportPlanner.plan(
            listOf(stroke(0.0, 0.0, 4000.0, 0.0), stroke(0.0, 3000.0, 4000.0, 3000.0)),
        )!!
        assertTrue(plan.pageCount > 1)
        assertEquals(PdfExportPlanner.BASE_SCALE_PT, plan.scale, 1e-9)
        // Tiles cover the whole bounds with no gaps.
        val lastTile = plan.tileBounds(plan.pageCount - 1)
        assertTrue(lastTile.right >= plan.bounds.right)
        assertTrue(lastTile.bottom >= plan.bounds.bottom)
        // Adjacent tiles share an edge.
        assertEquals(plan.tileBounds(0).right, plan.tileBounds(1).left, 1e-9)
        assertEquals(plan.tileBounds(0).bottom, plan.tileBounds(plan.tilesX).top, 1e-9)
    }

    @Test
    fun wideBoardUsesLandscape() {
        val plan = PdfExportPlanner.plan(listOf(stroke(0.0, 0.0, 6000.0, 400.0)))!!
        assertTrue(plan.isLandscape)
        assertEquals(PdfExportPlanner.A4_HEIGHT_PT, plan.pageWidthPt)
        assertEquals(PdfExportPlanner.A4_WIDTH_PT, plan.pageHeightPt)
    }

    @Test
    fun hugeBoardIsScaledDownToThePageCap() {
        val plan = PdfExportPlanner.plan(
            listOf(stroke(0.0, 0.0, 200_000.0, 0.0), stroke(0.0, 200_000.0, 200_000.0, 200_000.0)),
        )!!
        assertTrue(plan.pageCount <= PdfExportPlanner.MAX_PAGES)
        assertTrue(plan.scale < PdfExportPlanner.BASE_SCALE_PT)
        val lastTile = plan.tileBounds(plan.pageCount - 1)
        assertTrue(lastTile.right >= plan.bounds.right)
        assertTrue(lastTile.bottom >= plan.bounds.bottom)
    }

    @Test
    fun worldToPageMapsTileOriginToContentCorner() {
        val plan = PdfExportPlanner.plan(
            listOf(stroke(0.0, 0.0, 4000.0, 0.0), stroke(0.0, 3000.0, 4000.0, 3000.0)),
        )!!
        for (page in 0 until plan.pageCount) {
            val tile = plan.tileBounds(page)
            val mapped = plan.worldToPage(page, Pt(tile.left, tile.top))
            assertEquals(plan.contentLeftPt + plan.contentOffsetXPt, mapped.x, 1e-6)
            assertEquals(plan.contentTopPt + plan.contentOffsetYPt, mapped.y, 1e-6)
        }
    }

    @Test
    fun arrowHeadWingsAreBehindAndBesideTheTip() {
        val arrow = ExportStroke(
            listOf(Pt(0.0, 0.0), Pt(100.0, 0.0)),
            0xFF000000.toInt(),
            width = 5.0,
            kind = ExportStrokeKind.Arrow,
        )
        val (left, right) = arrowHeadWings(arrow)
        // Both wings sit behind the tip (x < 100), one above, one below.
        assertTrue(left.x < 100.0 && right.x < 100.0)
        assertTrue(left.y * right.y < 0.0)
        assertEquals(kotlin.math.abs(left.y), kotlin.math.abs(right.y), 1e-9)
    }

    @Test
    fun exportFormatsHaveExtensionsAndMimeTypes() {
        assertEquals("png", ExportFormat.Png.extension)
        assertEquals("image/png", ExportFormat.Png.mimeType)
        assertEquals("pdf", ExportFormat.Pdf.extension)
        assertEquals("application/pdf", ExportFormat.Pdf.mimeType)
        assertEquals("tex", ExportFormat.Tex.extension)
        assertEquals("text/x-tex", ExportFormat.Tex.mimeType)
    }
}
