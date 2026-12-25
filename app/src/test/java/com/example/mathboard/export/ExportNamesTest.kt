package com.example.mathboard.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportNamesTest {

    @Test
    fun plainNamesPassThrough() {
        assertEquals("Calculus-notes", ExportNames.sanitize("Calculus-notes"))
    }

    @Test
    fun whitespaceBecomesOneUnderscore() {
        assertEquals("Board_1", ExportNames.sanitize("  Board    1 "))
    }

    @Test
    fun pathSeparatorsAndSpecialsAreRemoved() {
        val cleaned = ExportNames.sanitize("../etc/passwd:*?\"<>|")
        assertTrue(!cleaned.contains('/') && !cleaned.contains('\\') && !cleaned.startsWith("."))
        assertTrue(cleaned.isNotEmpty())
    }

    @Test
    fun nonLatinLettersAreKept() {
        assertEquals("Mathématiques_π", ExportNames.sanitize("Mathématiques π"))
    }

    @Test
    fun unusableNamesFallBack() {
        assertEquals("MathBoard", ExportNames.sanitize(""))
        assertEquals("MathBoard", ExportNames.sanitize("///***"))
    }

    @Test
    fun longNamesAreCut() {
        assertTrue(ExportNames.sanitize("a".repeat(500)).length <= 60)
    }

    @Test
    fun truncationDoesNotSplitSurrogatePairs() {
        // 59 letters + an astral-plane letter (2 UTF-16 units) + more:
        // cutting at 60 units must not leave a lone high surrogate.
        val name = "a".repeat(59) + "\uD835\uDD18" + "b".repeat(20)
        val cleaned = ExportNames.sanitize(name)
        assertTrue(cleaned.length <= 60)
        assertTrue(cleaned.none { it.isHighSurrogate() })
    }

    @Test
    fun fileNameHasATimestampSuffix() {
        val name = ExportNames.fileName("My board", 0L)
        assertTrue(name.startsWith("My_board-"))
        assertTrue(Regex("My_board-\\d{8}-\\d{6}").matches(name))
    }
}
