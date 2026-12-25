package com.example.mathboard.export

import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Page layout for PDF export: how a board of any size maps onto A4 pages.
 *
 * Pure Kotlin, so the tiling/scaling decisions are unit-tested without
 * Android's `PdfDocument`; `BoardPdfRenderer` only draws what this plan says.
 *
 * Layout rules:
 * - A4, portrait or landscape — whichever needs fewer pages (portrait on a tie).
 * - Every page has the same margin, a title/date header band at the top and a
 *   page-number footer, so the drawable content rectangle is identical on
 *   every page and the board can be tiled over a regular grid of pages.
 * - Scale: 1 world unit = [BASE_SCALE_PT] points is the natural size (world
 *   units are screen pixels at 100% zoom, so this prints handwriting at a
 *   readable size). A board that fits on one page at that scale is enlarged
 *   to fill the page, up to [MAX_SCALE_PT]. A bigger board is **tiled** over
 *   several pages at the natural scale instead of being shrunk to illegibility
 *   — strokes that cross a page boundary are drawn (clipped) on each page
 *   they touch. Only if tiling would need more than [MAX_PAGES] pages is the
 *   board scaled down, just enough to fit the cap.
 *
 * All sizes are PDF points (1/72 inch), the unit `PdfDocument` page sizes use.
 */
data class PdfExportPlan(
    val pageWidthPt: Int,
    val pageHeightPt: Int,
    /** Points per world unit. */
    val scale: Double,
    val tilesX: Int,
    val tilesY: Int,
    /** World rectangle being exported (all strokes plus margin). */
    val bounds: WorldBounds,
    /** Offset of the content within the page's content rectangle; non-zero
     *  only when a small board is centred on a single page. */
    val contentOffsetXPt: Double,
    val contentOffsetYPt: Double,
) {
    val pageCount: Int get() = tilesX * tilesY
    val isLandscape: Boolean get() = pageWidthPt > pageHeightPt

    /** Drawable rectangle on every page, in points from the page's top-left. */
    val contentLeftPt: Double get() = PdfExportPlanner.MARGIN_PT
    val contentTopPt: Double get() = PdfExportPlanner.MARGIN_PT + PdfExportPlanner.HEADER_PT
    val contentWidthPt: Double get() = pageWidthPt - 2 * PdfExportPlanner.MARGIN_PT
    val contentHeightPt: Double
        get() = pageHeightPt - contentTopPt - PdfExportPlanner.FOOTER_PT - PdfExportPlanner.MARGIN_PT

    /** World width/height covered by one page (one tile). */
    val tileWorldWidth: Double get() = contentWidthPt / scale
    val tileWorldHeight: Double get() = contentHeightPt / scale

    fun columnOf(pageIndex: Int): Int = pageIndex % tilesX
    fun rowOf(pageIndex: Int): Int = pageIndex / tilesX

    /** World rectangle shown on [pageIndex] (pages run left→right, top→bottom). */
    fun tileBounds(pageIndex: Int): WorldBounds {
        val left = bounds.left + columnOf(pageIndex) * tileWorldWidth
        val top = bounds.top + rowOf(pageIndex) * tileWorldHeight
        return WorldBounds(left, top, left + tileWorldWidth, top + tileWorldHeight)
    }

    /**
     * Where a world point lands on [pageIndex], in points from that page's
     * top-left corner. PDF/Android canvas coordinates are y-down, like the
     * board, so there is no axis flip here (unlike TikZ).
     */
    fun worldToPage(pageIndex: Int, point: Pt): Pt {
        val tile = tileBounds(pageIndex)
        return Pt(
            contentLeftPt + contentOffsetXPt + (point.x - tile.left) * scale,
            contentTopPt + contentOffsetYPt + (point.y - tile.top) * scale,
        )
    }
}

object PdfExportPlanner {
    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    const val MARGIN_PT = 36.0

    /** Title/date band reserved at the top of every page, inside the margin. */
    const val HEADER_PT = 40.0

    /** Page-number band reserved above the bottom margin. */
    const val FOOTER_PT = 22.0

    /** Natural scale: points per world unit for a board that needs tiling. */
    const val BASE_SCALE_PT = 0.5

    /** A small board is enlarged to fill its page, but never beyond this. */
    const val MAX_SCALE_PT = 2.0

    /** Hard cap on pages; beyond it the board is scaled down to fit. */
    const val MAX_PAGES = 64

    /**
     * Largest board extent (world units) that gets a plan. Beyond this the
     * coordinates are corrupt rather than a drawing, and float canvas
     * transforms would overflow; export reports failure instead.
     */
    const val MAX_EXTENT = 1e9

    /** Plan for [strokes], or null if there is nothing (sane) to export. */
    fun plan(strokes: List<ExportStroke>): PdfExportPlan? =
        boundsOf(strokes)?.let { planForBounds(it) }

    /** Plan for an already-computed [bounds] rectangle. */
    fun planForBounds(bounds: WorldBounds): PdfExportPlan? {
        if (!bounds.width.isFinite() || !bounds.height.isFinite() ||
            bounds.width <= 0.0 || bounds.height <= 0.0 ||
            bounds.width > MAX_EXTENT || bounds.height > MAX_EXTENT
        ) {
            return null
        }
        val portrait = candidate(A4_WIDTH_PT, A4_HEIGHT_PT, bounds)
        val landscape = candidate(A4_HEIGHT_PT, A4_WIDTH_PT, bounds)
        // Fewer pages wins; on a tie keep portrait (the usual reading shape).
        return if (landscape.pageCount < portrait.pageCount) landscape else portrait
    }

    private fun candidate(pageWidthPt: Int, pageHeightPt: Int, bounds: WorldBounds): PdfExportPlan {
        val contentWidth = pageWidthPt - 2 * MARGIN_PT
        val contentHeight = pageHeightPt - (MARGIN_PT + HEADER_PT) - FOOTER_PT - MARGIN_PT

        val fitScale = min(contentWidth / bounds.width, contentHeight / bounds.height)
        if (fitScale >= BASE_SCALE_PT) {
            // Whole board on one page: enlarge to fill it (capped), centred.
            val scale = min(fitScale, MAX_SCALE_PT)
            return PdfExportPlan(
                pageWidthPt = pageWidthPt,
                pageHeightPt = pageHeightPt,
                scale = scale,
                tilesX = 1,
                tilesY = 1,
                bounds = bounds,
                contentOffsetXPt = (contentWidth - bounds.width * scale) / 2.0,
                contentOffsetYPt = (contentHeight - bounds.height * scale) / 2.0,
            )
        }

        // Tile at the natural scale, scaling down only if the page cap bites.
        var scale = BASE_SCALE_PT
        var tilesX = tiles(bounds.width, contentWidth / scale)
        var tilesY = tiles(bounds.height, contentHeight / scale)
        if (tilesX.toLong() * tilesY > MAX_PAGES) {
            // Pick the largest scale whose tile grid fits the cap: bounded
            // by area, and by each dimension on its own (an extremely wide,
            // short board needs the per-dimension bound, not the area one).
            // The loop then absorbs the rounding-up of whole tiles.
            scale = minOf(
                BASE_SCALE_PT,
                sqrt(MAX_PAGES * contentWidth * contentHeight / (bounds.width * bounds.height)),
                MAX_PAGES * contentWidth / bounds.width,
                MAX_PAGES * contentHeight / bounds.height,
            )
            tilesX = tiles(bounds.width, contentWidth / scale)
            tilesY = tiles(bounds.height, contentHeight / scale)
            var guard = 0
            while (tilesX.toLong() * tilesY > MAX_PAGES && guard++ < 100) {
                scale *= 0.95
                tilesX = tiles(bounds.width, contentWidth / scale)
                tilesY = tiles(bounds.height, contentHeight / scale)
            }
        }
        return PdfExportPlan(
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            scale = scale,
            tilesX = tilesX,
            tilesY = tilesY,
            bounds = bounds,
            contentOffsetXPt = 0.0,
            contentOffsetYPt = 0.0,
        )
    }

    /** Whole tiles needed to cover [extent] world units at [tileExtent] each. */
    private fun tiles(extent: Double, tileExtent: Double): Int {
        // The epsilon keeps an exact fit (extent == n * tileExtent, up to
        // floating-point noise) from spilling onto an extra blank page.
        val count = ceil(extent / tileExtent - 1e-9)
        return count.coerceIn(1.0, Int.MAX_VALUE.toDouble()).toInt()
    }
}
