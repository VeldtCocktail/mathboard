package com.example.mathboard.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Locale

class LatexExportTest {

    private fun line(
        x1: Double, y1: Double, x2: Double, y2: Double,
        color: Int = 0xFF000000.toInt(), width: Double = 4.0,
    ) = ExportStroke(listOf(Pt(x1, y1), Pt(x2, y2)), color, width)

    private fun generate(
        strokes: List<ExportStroke>,
        title: String = "Board 1",
        options: LatexOptions = LatexOptions(),
    ) = LatexExport.generate(strokes, title, "25 December 2026", options)

    @Test
    fun documentStructureIsCompilableArticleWithTikz() {
        val tex = generate(listOf(line(0.0, 0.0, 100.0, 50.0)))
        assertTrue(tex.contains("\\documentclass[11pt,a4paper]{article}"))
        assertTrue(tex.contains("\\usepackage[margin=2cm]{geometry}"))
        assertTrue(tex.contains("\\usepackage{tikz}"))
        assertTrue(tex.contains("\\title{Board 1}"))
        assertTrue(tex.contains("\\date{25 December 2026}"))
        assertTrue(tex.contains("\\begin{document}"))
        assertTrue(tex.contains("\\begin{tikzpicture}"))
        assertTrue(tex.contains("\\end{tikzpicture}"))
        assertTrue(tex.trimEnd().endsWith("\\end{document}"))
        // Environments are balanced and in order.
        assertTrue(tex.indexOf("\\begin{document}") < tex.indexOf("\\begin{tikzpicture}"))
        assertTrue(tex.indexOf("\\end{tikzpicture}") < tex.indexOf("\\end{document}"))
    }

    @Test
    fun escapesAllSpecialCharacters() {
        assertEquals(
            "\\textbackslash{}\\&\\%\\$\\#\\_\\{\\}\\textasciitilde{}\\textasciicircum{}",
            LatexExport.escape("\\&%$#_{}~^"),
        )
        assertEquals("100\\% \\& \\$5", LatexExport.escape("100% & $5"))
    }

    @Test
    fun titleIsEscapedInTheDocument() {
        val tex = generate(listOf(line(0.0, 0.0, 10.0, 10.0)), title = "A & B_100%")
        assertTrue(tex.contains("\\title{A \\& B\\_100\\%}"))
    }

    @Test
    fun greekAndSymbolsBecomeLatex() {
        assertEquals("$\\pi$ and $\\alpha$", LatexExport.escape("π and α"))
        assertEquals("a -- b", LatexExport.escape("a – b"))
        assertEquals("$\\leq$", LatexExport.escape("≤"))
    }

    @Test
    fun latin1PassesThroughAndUnknownBecomesQuestionMark() {
        assertEquals("Mathématiques", LatexExport.escape("Mathématiques"))
        assertEquals("?", LatexExport.escape("𝔘")) // astral plane: pdfLaTeX cannot do it
        assertEquals("a b", LatexExport.escape("a\nb"))
    }

    @Test
    fun newlineInTitleCannotBreakOutOfTheComment() {
        val tex = generate(listOf(line(0.0, 0.0, 10.0, 10.0)), title = "Hi\n\\evil{}")
        // The header comment stays on one line; \evil only appears escaped.
        val commentLines = tex.lines().filter { it.startsWith("% MathBoard export:") }
        assertEquals(1, commentLines.size)
        assertFalse(tex.lines().any { it.trim() == "\\evil{}" })
        assertTrue(tex.contains("\\textbackslash{}evil\\{\\}"))
    }

    @Test
    fun coloursAreDefinedOnceAndUsed() {
        val red = 0xFFFF0000.toInt()
        val tex = generate(
            listOf(
                line(0.0, 0.0, 100.0, 0.0, color = red),
                line(0.0, 50.0, 100.0, 50.0, color = red),
                line(0.0, 100.0, 100.0, 100.0, color = 0xFF0000FF.toInt()),
            ),
        )
        assertEquals(1, Regex("\\\\definecolor\\{mbcolor0\\}\\{RGB\\}\\{255,0,0\\}").findAll(tex).count())
        assertTrue(tex.contains("\\definecolor{mbcolor1}{RGB}{0,0,255}"))
        assertEquals(2, Regex("\\\\draw\\[mbcolor0,").findAll(tex).count())
        assertEquals(1, Regex("\\\\draw\\[mbcolor1,").findAll(tex).count())
    }

    @Test
    fun alphaBecomesOpacity() {
        val halfRed = (0x80 shl 24) or 0xFF0000
        val tex = generate(listOf(line(0.0, 0.0, 100.0, 0.0, color = halfRed)))
        assertTrue(tex.contains("opacity=0.502"))
        // Opaque strokes carry no opacity option.
        assertFalse(generate(listOf(line(0.0, 0.0, 100.0, 0.0))).contains("opacity"))
    }

    @Test
    fun yAxisIsFlippedForTikz() {
        // A vertical stroke from the top of the board (y=0) to y=100.
        // In TikZ the top of the board must have the larger y.
        val tex = generate(listOf(line(0.0, 0.0, 0.0, 100.0)))
        val coords = Regex("\\((\\d+(?:\\.\\d+)?),(\\d+(?:\\.\\d+)?)\\)")
            .findAll(tex).map { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }.toList()
        assertEquals(2, coords.size)
        assertTrue("first point is board-top, so TikZ y is larger", coords[0].second > coords[1].second)
        // Both x coordinates are the same (vertical line, centred by margin).
        assertEquals(coords[0].first, coords[1].first, 1e-9)
    }

    @Test
    fun pictureFitsThePageBox() {
        // Very wide board: width is the limiting dimension (17 cm).
        val tex = generate(listOf(line(0.0, 0.0, 10_000.0, 10.0)))
        val coords = Regex("\\((\\d+(?:\\.\\d+)?),(\\d+(?:\\.\\d+)?)\\)")
            .findAll(tex).map { it.groupValues[1].toDouble() to it.groupValues[2].toDouble() }.toList()
        assertTrue(coords.all { it.first in 0.0..17.0 && it.second in 0.0..21.5 })
        assertTrue(coords.maxOf { it.first } > 16.0) // actually uses the width
    }

    @Test
    fun lineWidthScalesWithThePicture() {
        // Long line, so the width's effect on the bounds is negligible, and
        // both widths stay above the minimum-line-width clamp.
        val thin = generate(listOf(line(0.0, 0.0, 1000.0, 0.0, width = 4.0)))
        val thick = generate(listOf(line(0.0, 0.0, 1000.0, 0.0, width = 16.0)))
        fun widthPt(tex: String) =
            Regex("line width=([0-9.]+)pt").find(tex)!!.groupValues[1].toDouble()
        assertEquals(4.0, widthPt(thick) / widthPt(thin), 0.05)
    }

    @Test
    fun gridIsOptional() {
        val strokes = listOf(line(0.0, 0.0, 500.0, 500.0))
        assertFalse(generate(strokes).contains("mbgrid"))
        val withGrid = generate(strokes, options = LatexOptions(includeGrid = true))
        assertTrue(withGrid.contains("\\definecolor{mbgrid}{RGB}{216,219,226}"))
        assertTrue(withGrid.contains("\\draw[mbgrid,line width=0.2pt]"))
        // Grid is drawn before the ink.
        assertTrue(withGrid.indexOf("mbgrid,line") < withGrid.indexOf("mbcolor0,line"))
    }

    @Test
    fun dotStrokeBecomesAFilledCircle() {
        val dot = ExportStroke(listOf(Pt(10.0, 10.0)), 0xFF000000.toInt(), width = 6.0)
        val tex = generate(listOf(dot, line(0.0, 0.0, 100.0, 100.0)))
        assertTrue(Regex("\\\\fill\\[mbcolor0\\] \\([0-9.]+,[0-9.]+\\) circle\\[radius=[0-9.]+cm\\];")
            .containsMatchIn(tex))
    }

    @Test
    fun straightArrowHasShaftAndHead() {
        val arrow = ExportStroke(
            listOf(Pt(0.0, 0.0), Pt(200.0, 0.0)),
            0xFF000000.toInt(), width = 4.0, kind = ExportStrokeKind.Arrow,
        )
        val tex = generate(listOf(arrow))
        // One \draw: shaft, then wing -- tip -- wing.
        val draw = tex.lines().single { it.startsWith("\\draw[mbcolor0") }
        assertEquals(3, Regex("--").findAll(draw).count())
        assertFalse(draw.contains("controls"))
    }

    @Test
    fun curvedArrowBecomesCubicBezier() {
        val arrow = ExportStroke(
            listOf(Pt(0.0, 100.0), Pt(100.0, 0.0), Pt(200.0, 100.0)),
            0xFF000000.toInt(), width = 4.0, kind = ExportStrokeKind.Arrow,
        )
        val tex = generate(listOf(arrow))
        assertTrue(tex.contains(".. controls"))
        assertTrue(tex.contains(".. ("))
    }

    @Test
    fun denseStrokeIsSimplified() {
        // 2000 samples along a gentle curve.
        val points = (0 until 2000).map { i ->
            Pt(i * 0.5, kotlin.math.sin(i * 0.01) * 30.0)
        }
        val tex = generate(listOf(ExportStroke(points, 0xFF000000.toInt(), width = 3.0)))
        val coordCount = Regex("\\([0-9.]+,[0-9.]+\\)").findAll(tex).count()
        assertTrue("expected heavy simplification, got $coordCount points", coordCount < 200)
    }

    @Test
    fun emptyBoardThrows() {
        try {
            generate(emptyList())
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun numberFormattingIsLocaleIndependent() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY) // decimal comma locale
            assertEquals("1.5", LatexExport.formatNumber(1.5))
            assertEquals("0", LatexExport.formatNumber(-0.0001))
            assertEquals("17", LatexExport.formatNumber(17.0))
            assertEquals("0.502", LatexExport.formatNumber(128.0 / 255.0))
            val tex = generate(listOf(line(0.0, 0.0, 100.0, 33.0)))
            assertFalse("decimal comma leaked into TikZ", Regex("\\(\\d+,\\d").containsMatchIn(tex))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun defaultEpsilonScalesWithBoardSize() {
        val small = WorldBounds(0.0, 0.0, 100.0, 100.0)
        val medium = WorldBounds(0.0, 0.0, 1000.0, 500.0)
        val huge = WorldBounds(0.0, 0.0, 100_000.0, 50_000.0)
        assertEquals(0.2, LatexExport.defaultEpsilon(small), 1e-9)
        assertEquals(0.8, LatexExport.defaultEpsilon(medium), 1e-9)
        assertEquals(3.0, LatexExport.defaultEpsilon(huge), 1e-9)
    }
}
