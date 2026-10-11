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

    private fun StrokeHistory.ids() = strokes.map { it.id }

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
        assertEquals(listOf("a"), history.ids())
    }

    @Test
    fun drawingAfterUndoClearsRedo() {
        val history = StrokeHistory()
        history.add(stroke("a"))
        history.undo()
        history.add(stroke("b"))

        assertFalse(history.canRedo)
        assertEquals(listOf("b"), history.ids())
    }

    @Test
    fun removeIsOneUndoStepAndRestoresOriginalOrder() {
        val history = StrokeHistory()
        listOf("a", "b", "c", "d").forEach { history.add(stroke(it)) }

        assertTrue(history.remove(setOf("b", "d")))
        assertEquals(listOf("a", "c"), history.ids())

        assertTrue(history.undo())
        assertEquals(listOf("a", "b", "c", "d"), history.ids())

        assertTrue(history.redo())
        assertEquals(listOf("a", "c"), history.ids())
    }

    @Test
    fun removingUnknownIdsChangesNothing() {
        val history = StrokeHistory()
        history.add(stroke("a"))
        history.undo()
        history.redo()

        assertFalse(history.remove(setOf("zzz")))
        assertEquals(listOf("a"), history.ids())
        assertFalse(history.canRedo)
    }

    @Test
    fun clearIsUndoable() {
        val history = StrokeHistory()
        history.add(stroke("a"))
        history.add(stroke("b"))

        assertTrue(history.clear())
        assertTrue(history.strokes.isEmpty())
        assertFalse(history.clear()) // already empty

        assertTrue(history.undo())
        assertEquals(listOf("a", "b"), history.ids())
    }

    @Test
    fun loadedStrokesStartWithEmptyHistory() {
        val history = StrokeHistory(listOf(stroke("a"), stroke("b")))
        assertEquals(listOf("a", "b"), history.ids())
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }

    @Test
    fun undoAfterEraseThenAddKeepsEditsIndependent() {
        val history = StrokeHistory()
        history.add(stroke("a"))
        history.remove(setOf("a"))
        history.add(stroke("b"))

        history.undo() // removes b
        history.undo() // brings a back
        assertEquals(listOf("a"), history.ids())
    }
}
