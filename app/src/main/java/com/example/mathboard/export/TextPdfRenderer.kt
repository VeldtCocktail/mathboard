package com.example.mathboard.export

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

/**
 * Typeset A4 PDF from recognised/edited text: real, selectable text drawn
 * with [android.graphics.Canvas.drawText] (not strokes, not rasterised),
 * wrapped and paginated via [TextLayout]. Title/date header on page 1,
 * "Page i of n" footer when there are several pages.
 */
object TextPdfRenderer {

    private const val PAGE_W = 595 // A4 points
    private const val PAGE_H = 842
    private const val MARGIN = 56f
    private const val BODY_PT = 12f
    private const val LINE_PT = 17f
    private const val TITLE_PT = 18f
    private const val DATE_PT = 10f
    private const val FOOTER_PT = 9f
    private const val INK = 0xFF1B1D23.toInt()
    private const val MUTED = 0xFF5F6675.toInt()

    fun render(title: String, dateLabel: String, text: String): ByteArray {
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; textSize = BODY_PT; typeface = Typeface.SERIF
        }
        val contentWidth = (PAGE_W - 2 * MARGIN).toDouble()
        val wrapped = TextLayout.wrap(text, contentWidth) {
            bodyPaint.measureText(it).toDouble()
        }
        // Page 1 loses lines to the title block.
        val firstPageLines = ((PAGE_H - 2 * MARGIN - 64f) / LINE_PT).toInt().coerceAtLeast(1)
        val otherPageLines = ((PAGE_H - 2 * MARGIN - 24f) / LINE_PT).toInt().coerceAtLeast(1)
        val pages = mutableListOf<List<String>>()
        var rest = wrapped
        pages += rest.take(firstPageLines); rest = rest.drop(firstPageLines)
        while (rest.isNotEmpty()) {
            pages += rest.take(otherPageLines); rest = rest.drop(otherPageLines)
        }

        val document = PdfDocument()
        try {
            pages.forEachIndexed { index, lines ->
                val page = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create(),
                )
                try {
                    val canvas = page.canvas
                    canvas.drawColor(android.graphics.Color.WHITE)
                    var y = MARGIN + BODY_PT
                    if (index == 0) {
                        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = INK; textSize = TITLE_PT
                            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                        }
                        val titleLines = TextLayout.wrap(title, contentWidth) {
                            titlePaint.measureText(it).toDouble()
                        }.ifEmpty { listOf("") }
                        y = MARGIN + TITLE_PT
                        for (line in titleLines) {
                            canvas.drawText(line, MARGIN, y, titlePaint); y += TITLE_PT + 6f
                        }
                        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = MUTED; textSize = DATE_PT; typeface = Typeface.SANS_SERIF
                        }
                        canvas.drawText(dateLabel, MARGIN, y, datePaint)
                        y += 28f
                    }
                    for (line in lines) {
                        if (line.isNotEmpty()) canvas.drawText(line, MARGIN, y, bodyPaint)
                        y += LINE_PT
                    }
                    if (pages.size > 1) {
                        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = MUTED; textSize = FOOTER_PT
                            typeface = Typeface.SANS_SERIF; textAlign = Paint.Align.CENTER
                        }
                        canvas.drawText(
                            "Page ${index + 1} of ${pages.size}",
                            PAGE_W / 2f, PAGE_H - MARGIN / 2f, footer,
                        )
                    }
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
}
