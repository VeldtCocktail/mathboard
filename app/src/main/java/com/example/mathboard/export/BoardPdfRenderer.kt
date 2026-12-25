package com.example.mathboard.export

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import com.example.mathboard.canvas.ArrowShape
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.example.mathboard.canvas.addArrow
import com.example.mathboard.canvas.addSmoothedStroke
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Renders a board to a **vector** PDF with Android's [PdfDocument]: strokes
 * are drawn as paths (the same smoothed/arrow geometry as the screen and the
 * PNG export), never rasterised, so the result stays sharp at any zoom and
 * prints cleanly.
 *
 * Page layout (A4, orientation, tiling a large board over several pages,
 * header/footer bands) is decided by the pure-Kotlin [PdfExportPlanner];
 * this object only draws. Every page carries a title/date header and a
 * "Page i of n" footer. Colours (including alpha) and relative line widths
 * are preserved; a minimum effective line width keeps hairlines visible when
 * a huge board is scaled down to the page cap.
 *
 * Blocking work; call off the main thread. Safe off the main thread because
 * it builds its own paths rather than using the strokes' cached ones.
 */
object BoardPdfRenderer {

    // Light-theme tokens (ui/theme/Theme.kt): the PDF is white paper in
    // both app themes, like the canvas itself.
    private const val TITLE_COLOR = 0xFF1B1D23.toInt()
    private const val MUTED_COLOR = 0xFF5F6675.toInt()
    private const val RULE_COLOR = 0xFFD8DBE2.toInt()

    private const val TITLE_TEXT_PT = 13f
    private const val DATE_TEXT_PT = 10f
    private const val FOOTER_TEXT_PT = 9f

    /** Thinnest line drawn, in points, however far the board is scaled down. */
    private const val MIN_LINE_WIDTH_PT = 0.25

    /**
     * The PDF bytes for [strokes].
     *
     * @param title Board name for the header (truncated with an ellipsis if
     *   it does not fit next to the date).
     * @param dateLabel Human-readable export date for the header.
     * @throws IllegalArgumentException if there is nothing (sane) to export.
     */
    fun render(strokes: List<Stroke>, title: String, dateLabel: String): ByteArray {
        val bounds = requireNotNull(strokes.worldBounds()) { "Nothing to export" }
        val plan = requireNotNull(PdfExportPlanner.planForBounds(bounds)) {
            "Board is too large to export as PDF"
        }

        val document = PdfDocument()
        try {
            for (pageIndex in 0 until plan.pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    plan.pageWidthPt,
                    plan.pageHeightPt,
                    pageIndex + 1,
                ).create()
                val page = document.startPage(pageInfo)
                try {
                    drawPage(page.canvas, plan, pageIndex, strokes, title, dateLabel)
                } finally {
                    document.finishPage(page)
                }
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } finally {
            document.close()
        }
    }

    private fun drawPage(
        canvas: android.graphics.Canvas,
        plan: PdfExportPlan,
        pageIndex: Int,
        strokes: List<Stroke>,
        title: String,
        dateLabel: String,
    ) {
        canvas.drawColor(android.graphics.Color.WHITE)
        drawHeaderAndFooter(canvas, plan, pageIndex, title, dateLabel)

        val tile = plan.tileBounds(pageIndex)
        canvas.save()
        try {
            // Clip to the content rectangle so a stroke crossing a page
            // boundary stops exactly at the edge (it continues, clipped the
            // same way, on the neighbouring page).
            canvas.clipRect(
                plan.contentLeftPt.toFloat(),
                plan.contentTopPt.toFloat(),
                (plan.contentLeftPt + plan.contentWidthPt).toFloat(),
                (plan.contentTopPt + plan.contentHeightPt).toFloat(),
            )
            // World -> page points for this tile (see PdfExportPlan.worldToPage).
            canvas.translate(
                (plan.contentLeftPt + plan.contentOffsetXPt).toFloat(),
                (plan.contentTopPt + plan.contentOffsetYPt).toFloat(),
            )
            canvas.scale(plan.scale.toFloat(), plan.scale.toFloat())
            canvas.translate(-tile.left.toFloat(), -tile.top.toFloat())

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val minWidthWorld = (MIN_LINE_WIDTH_PT / plan.scale).toFloat()
            val path = Path() // reused for every stroke
            for (stroke in strokes) {
                // Skip strokes that cannot touch this page. Stroke bounds
                // already include half the width and the arrowhead.
                val box = stroke.bounds
                val strokeBounds = WorldBounds(
                    box.left.toDouble(), box.top.toDouble(),
                    box.right.toDouble(), box.bottom.toDouble(),
                )
                if (!strokeBounds.intersects(tile)) continue

                path.rewind()
                if (stroke.kind == StrokeKind.Arrow) {
                    path.addArrow(ArrowShape.fromPoints(stroke.points), stroke.width)
                } else {
                    path.addSmoothedStroke(stroke.points)
                }
                paint.color = stroke.colorArgb
                paint.strokeWidth = max(stroke.width, minWidthWorld)
                canvas.drawPath(path.asAndroidPath(), paint)
            }
        } finally {
            canvas.restore()
        }
    }

    private fun drawHeaderAndFooter(
        canvas: android.graphics.Canvas,
        plan: PdfExportPlan,
        pageIndex: Int,
        title: String,
        dateLabel: String,
    ) {
        val left = plan.contentLeftPt.toFloat()
        val right = (plan.contentLeftPt + plan.contentWidthPt).toFloat()
        val headerBaseline = (PdfExportPlanner.MARGIN_PT + TITLE_TEXT_PT).toFloat()

        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED_COLOR
            textSize = DATE_TEXT_PT
            typeface = Typeface.SANS_SERIF
        }
        val dateWidth = datePaint.measureText(dateLabel)
        canvas.drawText(dateLabel, right - dateWidth, headerBaseline, datePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TITLE_COLOR
            textSize = TITLE_TEXT_PT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleText = ellipsize(titlePaint, title, right - left - dateWidth - 16f)
        canvas.drawText(titleText, left, headerBaseline, titlePaint)

        val rulePaint = Paint().apply {
            color = RULE_COLOR
            strokeWidth = 0.75f
        }
        val ruleY = (plan.contentTopPt - 12.0).toFloat()
        canvas.drawLine(left, ruleY, right, ruleY, rulePaint)

        if (plan.pageCount > 1) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = MUTED_COLOR
                textSize = FOOTER_TEXT_PT
                typeface = Typeface.SANS_SERIF
                textAlign = Paint.Align.CENTER
            }
            val footerY = (plan.pageHeightPt - PdfExportPlanner.MARGIN_PT).toFloat()
            canvas.drawText(
                "Page ${pageIndex + 1} of ${plan.pageCount}",
                plan.pageWidthPt / 2f,
                footerY,
                footerPaint,
            )
        }
    }

    /** [text] cut with a trailing ellipsis to fit [maxWidth] points. */
    private fun ellipsize(paint: Paint, text: String, maxWidth: Float): String {
        if (maxWidth <= 0f) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val count = paint.breakText(text, true, maxWidth - paint.measureText(ellipsis), null)
        return text.substring(0, count.coerceAtLeast(0)).trimEnd() + ellipsis
    }
}
