package com.example.mathboard.export

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Options for [LatexExport.generate]. */
data class LatexOptions(
    /** Draw the board's background grid (48 world units, as on screen). */
    val includeGrid: Boolean = false,

    /**
     * Ramer–Douglas–Peucker tolerance in world units, or null to pick one
     * from the board size (see [LatexExport.defaultEpsilon]).
     */
    val simplifyEpsilon: Double? = null,

    /** The picture is scaled to fit inside this box (centimetres), keeping
     *  its aspect ratio, so it always fits on one A4 page under the title. */
    val maxWidthCm: Double = 17.0,
    val maxHeightCm: Double = 21.5,
)

/**
 * Generates a compilable LaTeX document (article + geometry + TikZ) with the
 * board redrawn as vector TikZ paths: one `\draw` per stroke, colours and
 * line widths preserved, arrows with their heads, optional grid.
 *
 * The board model has no text elements (strokes only), so the only text in
 * the document is the title/date header, which is escaped with [escape].
 * Handwriting is **not** recognised or turned into maths — it stays as ink,
 * exactly as drawn.
 *
 * Pure Kotlin (no Android types) so generation, escaping and the coordinate
 * transform are unit-tested on the JVM. The output compiles with pdfLaTeX
 * (and therefore also XeLaTeX/LuaLaTeX): only `geometry`, `xcolor` and
 * `tikz` are required beyond the base classes.
 *
 * Coordinate transform: world y grows downwards, TikZ y grows upwards, so
 * the picture is flipped vertically — a point at the top of the board gets
 * the largest TikZ y. Coordinates are emitted directly in centimetres.
 */
object LatexExport {

    /** Grid spacing in world units; matches the on-screen grid. */
    const val GRID_SPACING = 48.0

    /** Points per centimetre, for turning scaled widths into TikZ line widths. */
    private const val PT_PER_CM = 28.3464567

    /** Thinnest line emitted; below this a stroke would vanish in print. */
    private const val MIN_LINE_WIDTH_PT = 0.25

    /**
     * Cap on simplified points in the whole picture. If a board still has
     * more after simplification, the tolerance is doubled (repeatedly) until
     * it fits, so the .tex file stays a sane size and compiles quickly.
     */
    private const val MAX_TOTAL_POINTS = 30_000

    /**
     * Builds the .tex source for [strokes].
     *
     * @param title Board name, used as the document title (escaped here).
     * @param dateLabel Human-readable export date, e.g. "25 December 2026"
     *   (escaped here; passed in so generation is deterministic and testable).
     * @throws IllegalArgumentException if there are no strokes, or their
     *   extent is not finite.
     */
    fun generate(
        strokes: List<ExportStroke>,
        title: String,
        dateLabel: String,
        options: LatexOptions = LatexOptions(),
    ): String {
        val bounds = requireNotNull(boundsOf(strokes)) { "Nothing to export" }
        val scaleCm = min(options.maxWidthCm / bounds.width, options.maxHeightCm / bounds.height)
        val pictureWidthCm = bounds.width * scaleCm
        val pictureHeightCm = bounds.height * scaleCm

        fun tx(p: Pt): Pt = Pt((p.x - bounds.left) * scaleCm, (bounds.bottom - p.y) * scaleCm)
        fun coord(p: Pt): String {
            val t = tx(p)
            return "(${formatNumber(t.x)},${formatNumber(t.y)})"
        }

        // One \definecolor per distinct RGB (alpha becomes TikZ opacity).
        val colorNames = LinkedHashMap<Int, String>()
        for (stroke in strokes) {
            val rgb = stroke.colorArgb and 0x00FFFFFF
            if (rgb !in colorNames) colorNames[rgb] = "mbcolor${colorNames.size}"
        }

        val simplified = simplifyAll(strokes, options.simplifyEpsilon ?: defaultEpsilon(bounds))

        return buildString {
            appendLine("% MathBoard export: ${commentText(title)}")
            appendLine("% Compile with pdfLaTeX (needs the geometry, xcolor and tikz packages).")
            appendLine("% Strokes are TikZ paths; handwriting is kept as ink, not recognised text.")
            appendLine("\\documentclass[11pt,a4paper]{article}")
            appendLine("\\usepackage[margin=2cm]{geometry}")
            appendLine("\\usepackage[T1]{fontenc}")
            appendLine("\\usepackage[utf8]{inputenc}")
            appendLine("\\usepackage{lmodern}")
            appendLine("\\usepackage{xcolor}")
            appendLine("\\usepackage{tikz}")
            for ((rgb, name) in colorNames) {
                val r = rgb ushr 16 and 0xFF
                val g = rgb ushr 8 and 0xFF
                val b = rgb and 0xFF
                appendLine("\\definecolor{$name}{RGB}{$r,$g,$b}")
            }
            if (options.includeGrid) {
                // Light border token of the app theme (#D8DBE2).
                appendLine("\\definecolor{mbgrid}{RGB}{216,219,226}")
            }
            appendLine("\\title{${escape(title)}}")
            appendLine("\\author{MathBoard}")
            appendLine("\\date{${escape(dateLabel)}}")
            appendLine("\\begin{document}")
            appendLine("\\maketitle")
            appendLine("\\begin{center}")
            appendLine("\\begin{tikzpicture}[x=1cm,y=1cm]")
            if (options.includeGrid) {
                appendGrid(bounds, scaleCm, pictureWidthCm, pictureHeightCm, ::coord)
            }
            strokes.forEachIndexed { index, stroke ->
                appendStroke(stroke, simplified[index], colorNames, scaleCm, ::coord)
            }
            appendLine("\\end{tikzpicture}")
            appendLine("\\end{center}")
            appendLine("\\end{document}")
        }
    }

    /**
     * Default simplification tolerance for a board of this size: proportional
     * to the board, so a small detailed sketch is barely touched and a huge
     * board still simplifies well, clamped to a sane range.
     */
    internal fun defaultEpsilon(bounds: WorldBounds): Double =
        (max(bounds.width, bounds.height) * 0.0008).coerceIn(0.2, 3.0)

    /** Simplifies every freehand stroke, raising the tolerance if the total
     *  point count would make the file unwieldy. Arrows are never simplified. */
    private fun simplifyAll(strokes: List<ExportStroke>, epsilon: Double): List<List<Pt>> {
        var tolerance = epsilon
        repeat(7) {
            val result = strokes.map { stroke ->
                if (stroke.kind == ExportStrokeKind.Arrow) {
                    stroke.points
                } else {
                    StrokeSimplify.simplify(stroke.points, tolerance)
                }
            }
            if (result.sumOf { it.size } <= MAX_TOTAL_POINTS) return result
            tolerance *= 2.0
        }
        // Even at 64x tolerance it is over the cap (a board with tens of
        // thousands of separate strokes); emit it anyway rather than fail.
        return strokes.map { stroke ->
            if (stroke.kind == ExportStrokeKind.Arrow) stroke.points
            else StrokeSimplify.simplify(stroke.points, tolerance)
        }
    }

    private fun StringBuilder.appendGrid(
        bounds: WorldBounds,
        scaleCm: Double,
        pictureWidthCm: Double,
        pictureHeightCm: Double,
        coord: (Pt) -> String,
    ) {
        // Double the spacing until lines are at least ~2.5 mm apart on paper,
        // like the on-screen grid does when zooming out.
        var spacing = GRID_SPACING
        while (spacing * scaleCm < 0.25) spacing *= 2.0

        appendLine("\\draw[mbgrid,line width=0.2pt]")
        var wx = ceil(bounds.left / spacing) * spacing
        while (wx <= bounds.right) {
            val x = (wx - bounds.left) * scaleCm
            appendLine("  (${formatNumber(x)},0) -- (${formatNumber(x)},${formatNumber(pictureHeightCm)})")
            wx += spacing
        }
        var wy = ceil(bounds.top / spacing) * spacing
        while (wy <= bounds.bottom) {
            val y = (bounds.bottom - wy) * scaleCm
            appendLine("  (0,${formatNumber(y)}) -- (${formatNumber(pictureWidthCm)},${formatNumber(y)})")
            wy += spacing
        }
        appendLine(";")
    }

    private fun StringBuilder.appendStroke(
        stroke: ExportStroke,
        simplifiedPoints: List<Pt>,
        colorNames: Map<Int, String>,
        scaleCm: Double,
        coord: (Pt) -> String,
    ) {
        val color = colorNames.getValue(stroke.colorArgb and 0x00FFFFFF)
        val opacity = if (stroke.alpha < 255) {
            ",opacity=${formatNumber(stroke.alpha / 255.0)}"
        } else {
            ""
        }
        val lineWidthPt = max(stroke.width * scaleCm * PT_PER_CM, MIN_LINE_WIDTH_PT)
        val style = "$color,line width=${formatNumber(lineWidthPt)}pt" +
            ",line cap=round,line join=round$opacity"

        when {
            stroke.kind == ExportStrokeKind.Arrow -> {
                val start = stroke.points.first()
                val end = stroke.points.last()
                val (left, right) = arrowHeadWings(stroke)
                append("\\draw[$style] ${coord(start)}")
                if (stroke.points.size == 3) {
                    // Quadratic Bézier (start, control, end) as the equivalent
                    // cubic TikZ understands: c1 = s + 2/3(c-s), c2 = e + 2/3(c-e).
                    val c = stroke.points[1]
                    val c1 = Pt(start.x + 2.0 / 3.0 * (c.x - start.x), start.y + 2.0 / 3.0 * (c.y - start.y))
                    val c2 = Pt(end.x + 2.0 / 3.0 * (c.x - end.x), end.y + 2.0 / 3.0 * (c.y - end.y))
                    append(" .. controls ${coord(c1)} and ${coord(c2)} .. ${coord(end)}")
                } else {
                    append(" -- ${coord(end)}")
                }
                appendLine(" ${coord(left)} -- ${coord(end)} -- ${coord(right)};")
            }

            simplifiedPoints.size == 1 -> {
                // A tap: a filled dot of the stroke's width.
                val radiusCm = max(stroke.width / 2.0 * scaleCm, 0.01)
                appendLine(
                    "\\fill[$color$opacity] ${coord(simplifiedPoints[0])} " +
                        "circle[radius=${formatNumber(radiusCm)}cm];",
                )
            }

            else -> {
                append("\\draw[$style]")
                simplifiedPoints.forEachIndexed { index, point ->
                    if (index > 0) append(" --")
                    // Wrap long paths so the file stays readable/diffable.
                    if (index % 6 == 0) append("\n  ")
                    append(" ${coord(point)}")
                }
                appendLine(";")
            }
        }
    }

    /**
     * Escapes [text] for use in LaTeX text mode (the title and date).
     *
     * The ten special characters are escaped; common symbols a board name
     * might contain (Greek letters, dashes, quotes, ≤, →, …) become their
     * LaTeX equivalents; Latin-1 letters (é, ü, …) pass through for
     * `inputenc`/T1. Anything else pdfLaTeX cannot typeset becomes `?`
     * rather than breaking compilation. Newlines become spaces.
     */
    fun escape(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            // An astral-plane character is a surrogate pair; it becomes a
            // single "?", not one per half.
            if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                append('?')
                i += 2
                continue
            }
            i++
            append(
                when (c) {
                    '\\' -> "\\textbackslash{}"
                    '&' -> "\\&"
                    '%' -> "\\%"
                    '$' -> "\\$"
                    '#' -> "\\#"
                    '_' -> "\\_"
                    '{' -> "\\{"
                    '}' -> "\\}"
                    '~' -> "\\textasciitilde{}"
                    '^' -> "\\textasciicircum{}"
                    '\n', '\r', '\t' -> " "
                    '–' -> "--" // en dash
                    '—' -> "---" // em dash
                    '‘' -> "`"
                    '’' -> "'"
                    '“' -> "``"
                    '”' -> "''"
                    '…' -> "\\ldots{}"
                    '×' -> "\\texttimes{}"
                    '·' -> "\\textperiodcentered{}"
                    '−' -> "-" // minus sign
                    '≤' -> "$\\leq$"
                    '≥' -> "$\\geq$"
                    '≠' -> "$\\neq$"
                    '→' -> "$\\rightarrow$"
                    '∞' -> "$\\infty$"
                    in GREEK -> "$\\${GREEK.getValue(c)}$"
                    else -> when {
                        c.code < 0x20 -> "" // control characters: drop
                        c.code <= 0xFF -> c.toString() // ASCII + Latin-1
                        else -> "?"
                    }
                },
            )
        }
    }

    /** Single-line, comment-safe version of [text] for the `%` header lines:
     *  a newline in a board name must not break out of the comment into code. */
    private fun commentText(text: String): String =
        text.replace(Regex("[\\r\\n]+"), " ").trim().ifEmpty { "Untitled board" }

    /**
     * Formats a coordinate/width for TikZ: at most 3 decimals (0.001 cm is
     * 0.01 mm, far below print resolution), no trailing zeros, no "-0", and
     * always a `.` decimal separator whatever the device locale — a comma
     * would corrupt TikZ coordinates.
     */
    internal fun formatNumber(value: Double): String {
        var s = String.format(Locale.US, "%.3f", value)
        if (s.contains('.')) s = s.trimEnd('0').trimEnd('.')
        return if (s == "-0" || s.isEmpty()) "0" else s
    }

    private val GREEK: Map<Char, String> = mapOf(
        'α' to "alpha", 'β' to "beta", 'γ' to "gamma", 'δ' to "delta",
        'ε' to "epsilon", 'ζ' to "zeta", 'η' to "eta", 'θ' to "theta",
        'ι' to "iota", 'κ' to "kappa", 'λ' to "lambda", 'μ' to "mu",
        'ν' to "nu", 'ξ' to "xi", 'π' to "pi", 'ρ' to "rho",
        'σ' to "sigma", 'τ' to "tau", 'υ' to "upsilon", 'φ' to "phi",
        'χ' to "chi", 'ψ' to "psi", 'ω' to "omega",
        'Γ' to "Gamma", 'Δ' to "Delta", 'Θ' to "Theta", 'Λ' to "Lambda",
        'Ξ' to "Xi", 'Π' to "Pi", 'Σ' to "Sigma", 'Φ' to "Phi",
        'Ψ' to "Psi", 'Ω' to "Omega",
    )
}
