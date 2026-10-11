package com.example.mathboard.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeHistoryTest {

    private fun stroke(id: String) = Stroke(
        points = listOf(StrokePoint(0f, 0f, 0L)),
        colorArgb = 0xFF000000.toInt(),
        width = 3f,
        id = id,
    )

    @Test
    fun undoOnEmptyHistoryDoesNothing() {
        val history = StrokeHistory()
        assertFalse(history.undo())
        assertFalse(history.canUndo)
    }

    @Test
    fun undoThenRedoRestoresStroke() {
        val history = StrokeHistory()
        history.add(stroke("a"))

        assertTrue(history.undo())
        assertTrue(history.strokes.isEmpty())
        assertTrue(history.canRedo)

        assertTrue(history.redo())
        assertEquals(listOf("a"), history.strokes.map { it.id })
    }

    @Test
    fun drawingAfterUndoClearsRedo() {
        val history = StrokeHistory()
        history.add(stroke("a"))
        history.undo()
        history.add(stroke("b"))

        assertFalse(history.canRedo)
        assertEquals(listOf("b"), history.strokes.map { it.id })
    }
}
