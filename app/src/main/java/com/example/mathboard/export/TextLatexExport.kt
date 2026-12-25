package com.example.mathboard.export

/**
 * LaTeX from recognised/edited text (as opposed to [LatexExport], which
 * redraws the strokes as TikZ). Lines that look like equations become
 * display maths with symbol conversion; everything else is escaped prose.
 * Blank lines are paragraph breaks. Pure Kotlin, unit-tested; output
 * compiles with pdfLaTeX (amsmath + geometry + inputenc/fontenc for
 * French accents).
 */
object TextLatexExport {

    fun generate(title: String, dateLabel: String, text: String, languageTag: String = "fr-FR"): String {
        val babel = if (languageTag.startsWith("fr")) "french" else "english"
        val body = text.split('\n').joinToString("\n") { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> ""
                isMathLine(line) -> "\\[ ${convertMath(line)} \\]"
                else -> LatexExport.escape(line)
            }
        }.trim()
        return buildString {
            appendLine("\\documentclass[11pt,a4paper]{article}")
            appendLine("\\usepackage[utf8]{inputenc}")
            appendLine("\\usepackage[T1]{fontenc}")
            appendLine("\\usepackage[$babel]{babel}")
            appendLine("\\usepackage[margin=2.2cm]{geometry}")
            appendLine("\\usepackage{amsmath,amssymb}")
            appendLine("\\title{${LatexExport.escape(title)}}")
            appendLine("\\date{${LatexExport.escape(dateLabel)}}")
            appendLine("\\begin{document}")
            appendLine("\\maketitle")
            if (body.isNotEmpty()) appendLine(body)
            appendLine("\\end{document}")
        }
    }

    private val MATH_HINT = Regex(
        """(=|<=|>=|!=|≤|≥|≠|→|->|\^|_|\bsqrt\b|√|∫|∑|∏|∞|\bpi\b|π|[0-9]\s*[+\-*/x×]\s*[0-9a-zA-Z(]|[a-zA-Z]\s*[+\-]\s*[a-zA-Z0-9]\s*=)""",
    )

    /** Heuristic: equation-ish lines (operators/relations, few prose words). */
    fun isMathLine(line: String): Boolean {
        val t = line.trim()
        if (t.isEmpty()) return false
        if (!MATH_HINT.containsMatchIn(t)) return false
        // Long sentences mentioning a symbol stay prose.
        val words = t.split(Regex("\\s+")).filter { it.any(Char::isLetter) }
        val proseWords = words.count { it.length >= 4 && it.all(Char::isLetter) }
        return proseWords <= 2
    }

    private val GREEK_WORDS = mapOf(
        "alpha" to "\\alpha", "beta" to "\\beta", "gamma" to "\\gamma",
        "delta" to "\\delta", "epsilon" to "\\epsilon", "theta" to "\\theta",
        "lambda" to "\\lambda", "mu" to "\\mu", "pi" to "\\pi",
        "sigma" to "\\sigma", "phi" to "\\phi", "omega" to "\\omega",
        "infty" to "\\infty", "infinity" to "\\infty",
    )

    /** Converts one recognised equation line to LaTeX maths (no $…$ wrapper). */
    fun convertMath(line: String): String {
        var s = line.trim()
        // Unicode symbols first.
        s = s.replace("≤", "\\leq ").replace("≥", "\\geq ").replace("≠", "\\neq ")
            .replace("→", "\\rightarrow ").replace("∞", "\\infty ")
            .replace("×", "\\times ").replace("÷", "\\div ")
            .replace("−", "-").replace("π", "\\pi ").replace("θ", "\\theta ")
            .replace("α", "\\alpha ").replace("β", "\\beta ").replace("λ", "\\lambda ")
            .replace("Δ", "\\Delta ").replace("∫", "\\int ").replace("∑", "\\sum ")
        s = s.replace("<=", "\\leq ").replace(">=", "\\geq ").replace("!=", "\\neq ")
            .replace("->", "\\rightarrow ")
        // sqrt(x) / √(x) / sqrt x
        s = Regex("""(?:sqrt|√)\s*\(([^()]*)\)""").replace(s) { "\\sqrt{${convertMath(it.groupValues[1])}}" }
        s = Regex("""√\s*([0-9a-zA-Z]+)""").replace(s) { "\\sqrt{${it.groupValues[1]}}" }
        // Simple fractions a/b (single tokens only, so dates/prose survive).
        s = Regex("""(?<![0-9a-zA-Z}])([0-9]+|[a-zA-Z])\s*/\s*([0-9]+|[a-zA-Z])(?![0-9a-zA-Z])""")
            .replace(s) { "\\frac{${it.groupValues[1]}}{${it.groupValues[2]}}" }
        // Powers / subscripts: x^2, x^(n+1), x_1, x_(i,j)
        s = Regex("""\^\(([^()]*)\)""").replace(s) { "^{${convertMath(it.groupValues[1])}}" }
        s = Regex("""_\(([^()]*)\)""").replace(s) { "_{${convertMath(it.groupValues[1])}}" }
        s = Regex("""\^([0-9a-zA-Z]+)""").replace(s) { "^{${it.groupValues[1]}}" }
        s = Regex("""_([0-9a-zA-Z]+)""").replace(s) { "_{${it.groupValues[1]}}" }
        // Greek words and multiplication.
        for ((word, tex) in GREEK_WORDS) {
            s = Regex("""\b$word\b""").replace(s, tex.replace("\\", "\\\\") + " ")
        }
        s = s.replace("*", "\\cdot ")
        // Escape anything still special in maths mode.
        s = s.replace("%", "\\%").replace("#", "\\#").replace("&", "\\&")
        return s.replace(Regex("\\s+"), " ").trim()
    }
}
