package com.example.mathboard.canvas

/**
 * Undo/redo stacks for strokes. Plain Kotlin with no Android dependencies, so it is
 * trivially unit-testable.
 *
 * Phase 1 only needs "add a stroke". When the eraser and selection tools arrive this
 * will be generalized into reversible commands.
 */
class StrokeHistory {
    /** Strokes currently on the board, oldest first. */
    private val applied = ArrayList<Stroke>()

    /** Undone strokes; the most recently undone is last. */
    private val undone = ArrayList<Stroke>()

    /** An immutable copy, safe to hand to the UI. */
    val strokes: List<Stroke> get() = applied.toList()

    val canUndo: Boolean get() = applied.isNotEmpty()
    val canRedo: Boolean get() = undone.isNotEmpty()

    /** Adds a new stroke. Drawing something new invalidates the redo stack. */
    fun add(stroke: Stroke) {
        applied.add(stroke)
        undone.clear()
    }

    /** @return true if something was undone. */
    fun undo(): Boolean {
        if (applied.isEmpty()) return false
        // removeAt(lastIndex) instead of removeLast(): the latter resolves to a JDK 21
        // method on newer compileSdk and crashes on older Android versions.
        undone.add(applied.removeAt(applied.lastIndex))
        return true
    }

    /** @return true if something was redone. */
    fun redo(): Boolean {
        if (undone.isEmpty()) return false
        applied.add(undone.removeAt(undone.lastIndex))
        return true
    }
}
