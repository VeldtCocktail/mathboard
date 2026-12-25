package com.example.mathboard.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextExportTest {

    @Test fun wrapWordsAndParagraphs() {
        val measure = { s: String -> s.length.toDouble() }
        assertEquals(
            listOf("hello", "world", "", "again"),
            TextLayout.wrap("hello world\n\nagain", 5.0, measure),
        )
        assertEquals(listOf("abc", "def"), TextLayout.wrap("abcdef", 3.0, measure))
        assertEquals(emptyList<String>(), TextLayout.wrap("  \n ", 5.0, measure))
    }

    @Test fun paginate() {
        assertEquals(3, TextLayout.paginate((1..25).map { "$it" }, 10).size)
        assertEquals(listOf(emptyList<String>()), TextLayout.paginate(emptyList(), 10))
    }

    @Test fun mathDetection() {
        assertTrue(TextLatexExport.isMathLine("x^2 + 2x + 1 = 0"))
        assertTrue(TextLatexExport.isMathLine("sqrt(2) <= 1.5"))
        assertFalse(TextLatexExport.isMathLine("Bonjour tout le monde, ceci est une phrase"))
        assertFalse(TextLatexExport.isMathLine("Résultat final"))
    }

    @Test fun mathConversion() {
        assertEquals("x^{2} + 1 = 0", TextLatexExport.convertMath("x^2 + 1 = 0"))
        assertEquals("\\sqrt{2} \\leq 1.5", TextLatexExport.convertMath("sqrt(2) <= 1.5"))
        assertEquals("\\frac{1}{2} + \\pi", TextLatexExport.convertMath("1/2 + pi"))
        assertEquals("a_{1} \\cdot b", TextLatexExport.convertMath("a_1 * b"))
        assertEquals("x^{n+1}", TextLatexExport.convertMath("x^(n+1)"))
    }

    @Test fun documentEscapesProseAndTypesetsMath() {
        val tex = TextLatexExport.generate(
            "Cours & maths", "25 décembre 2026",
            "Théorème : 50% des cas\nx^2 = 4\n\nConclusion",
        )
        assertTrue(tex.contains("\\usepackage[french]{babel}"))
        assertTrue(tex.contains("Cours \\& maths"))
        assertTrue(tex.contains("50\\%"))
        assertTrue(tex.contains("\\[ x^{2} = 4 \\]"))
        assertTrue(tex.contains("\\end{document}"))
    }
}
