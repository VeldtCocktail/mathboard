package com.example.mathboard.export

/**
 * Pure text wrapping/pagination for the typeset (recognised-text) PDF.
 * Widths come from a caller-supplied measurer so this stays unit-testable
 * without Android Paint.
 */
object TextLayout {

    /**
     * Wraps [text] to lines no wider than [maxWidth] (same units as
     * [measure]). Words longer than a line are hard-split. Blank input
     * lines are preserved as a single empty line (paragraph spacing).
     */
    fun wrap(text: String, maxWidth: Double, measure: (String) -> Double): List<String> {
        require(maxWidth > 0) { "maxWidth must be positive" }
        val out = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) {
                out += ""
                continue
            }
            var current = ""
            for (word in trimmed.split(Regex("\\s+"))) {
                var rest = word
                while (rest.isNotEmpty() && measure(rest) > maxWidth) {
                    // Hard-split an over-long word, filling the current line first.
                    val prefix = if (current.isEmpty()) "" else "$current "
                    val room = maxWidth - measure(prefix)
                    val take = fitCount(rest, room, measure).coerceAtLeast(1)
                    out += prefix + rest.substring(0, take)
                    rest = rest.substring(take)
                    current = ""
                }
                if (rest.isEmpty()) continue
                val candidate = if (current.isEmpty()) rest else "$current $rest"
                if (measure(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    out += current
                    current = rest
                }
            }
            if (current.isNotEmpty()) out += current
        }
        // Collapse leading/trailing blank lines, keep interior ones.
        return out.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
    }

    /** Largest prefix of [s] measuring at most [maxWidth] (at least 0). */
    private fun fitCount(s: String, maxWidth: Double, measure: (String) -> Double): Int {
        var lo = 0
        var hi = s.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (measure(s.substring(0, mid)) <= maxWidth) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Splits wrapped [lines] into pages of at most [linesPerPage]. */
    fun paginate(lines: List<String>, linesPerPage: Int): List<List<String>> {
        require(linesPerPage > 0) { "linesPerPage must be positive" }
        if (lines.isEmpty()) return listOf(emptyList())
        return lines.chunked(linesPerPage)
    }
}
