package com.example.mathboard.export

import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.example.mathboard.canvas.StrokePoint
import com.example.mathboard.canvas.ViewState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardJsonTest {

    private val freehand = Stroke(
        points = listOf(
            StrokePoint(10.5f, 20.25f, 1_000L, 0.5f),
            StrokePoint(11.5f, 21.75f, 1_016L, 0.75f),
            StrokePoint(13f, 25f, 1_032L, 1f),
        ),
        colorArgb = 0xFFD32F2F.toInt(),
        width = 3f,
        id = "stroke-1",
    )

    private val arrow = Stroke(
        points = listOf(
            StrokePoint(0f, 0f, 2_000L),
            StrokePoint(50f, -40f, 2_050L),
            StrokePoint(100f, 0f, 2_100L),
        ),
        colorArgb = 0xFF000000.toInt(),
        width = 2.5f,
        id = "stroke-2",
        kind = StrokeKind.Arrow,
    )

    private val doc = BoardDocument(
        id = "board-1",
        name = "Calculus \"quiz\" – sheet 1\nline two",
        createdAt = 1_700_000_000_000L,
        modifiedAt = 1_700_000_500_000L,
        view = ViewState(1.5f, -120.5f, 64f),
        strokes = listOf(freehand, arrow),
    )

    @Test
    fun roundTripPreservesEverything() {
        val decoded = BoardJson.decode(BoardJson.encode(doc))
        assertEquals(doc, decoded)
    }

    @Test
    fun emptyBoardRoundTrips() {
        val empty = doc.copy(strokes = emptyList(), view = ViewState.Identity)
        assertEquals(empty, BoardJson.decode(BoardJson.encode(empty)))
    }

    @Test
    fun metadataIsReadableFromTheFirstLineAlone() {
        val firstLine = BoardJson.encode(doc).lineSequence().first()
        val info = BoardJson.decodeInfo(firstLine)
        assertEquals("board-1", info.id)
        assertEquals(doc.name, info.name) // the newline in the name is escaped, not raw
        assertEquals(doc.modifiedAt, info.modifiedAt)
        assertEquals(2, info.strokeCount)
    }

    @Test
    fun unknownStrokeKindsAreSkippedNotFatal() {
        val text = BoardJson.encode(doc).replace("\"kind\":\"arrow\"", "\"kind\":\"hologram\"")
        val decoded = BoardJson.decode(text)
        assertEquals(listOf("stroke-1"), decoded.strokes.map { it.id })
    }

    @Test
    fun corruptStrokeIsSkippedNotFatal() {
        // A stroke missing "pts" used to throw out of decode() and lose the
        // whole board, despite the "one bad stroke" promise.
        val text = BoardJson.encode(doc)
            .replaceFirst(Regex("\"pts\":\\[[^]]*]"), "\"pts\":null")
        val decoded = BoardJson.decode(text)
        assertEquals(listOf("stroke-2"), decoded.strokes.map { it.id })
    }

    @Test
    fun duplicateStrokeIdsKeepOnlyTheFirst() {
        val dup = doc.copy(strokes = listOf(freehand, freehand.copy(width = 9f)))
        val decoded = BoardJson.decode(BoardJson.encode(dup))
        assertEquals(1, decoded.strokes.size)
        assertEquals(3f, decoded.strokes.single().width, 0f)
    }

    @Test
    fun nonFiniteStrokeWidthIsSkipped() {
        val text = BoardJson.encode(doc)
            .replaceFirst(Regex("\"width\":3(\\.0)?\\b"), "\"width\":1e999")
        val decoded = BoardJson.decode(text)
        assertEquals(listOf("stroke-2"), decoded.strokes.map { it.id })
    }

    @Test
    fun newerFormatVersionIsRejected() {
        val text = BoardJson.encode(doc).replace("\"version\":1", "\"version\":99")
        assertThrows(BoardFormatException::class.java) { BoardJson.decode(text) }
    }

    @Test
    fun garbageIsRejected() {
        assertThrows(BoardFormatException::class.java) { BoardJson.decode("not json") }
        assertThrows(BoardFormatException::class.java) { BoardJson.decode("{\"hello\":1}") }
    }

    @Test
    fun wholeFileIsOneJsonObject() {
        val text = BoardJson.encode(doc)
        assertTrue(text.trimStart().startsWith("{"))
        assertTrue(text.trimEnd().endsWith("}"))
    }
}
