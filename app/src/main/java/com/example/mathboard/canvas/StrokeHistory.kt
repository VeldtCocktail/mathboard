package com.example.mathboard.canvas

/** A stroke together with where it sat in the z-order, so undo can put it back exactly. */
private class Removed(val index: Int, val stroke: Stroke)

/** One undoable step. */
private sealed interface Edit {
    class Add(val stroke: Stroke) : Edit

    /** One or more strokes removed together (an erase drag, or "clear canvas"). [removed] is in ascending index order. */
    class Remove(val removed: List<Removed>) : Edit
}

/**
 * The strokes on a board plus undo/redo for every change to them. Plain Kotlin with no
 * Android dependencies, so it is trivially unit-testable.
 *
 * Every change is an [Edit] that can be reverted and re-applied, which is how erasing and
 * clearing the canvas are undoable too.
 *
 * @param initial Strokes already on the board (e.g. loaded from disk). History starts empty.
 */
class StrokeHistory(initial: List<Stroke> = emptyList()) {
    /** Strokes currently on the board, oldest (bottom) first. */
    private val applied = ArrayList<Stroke>(initial)

    private val undoStack = ArrayList<Edit>()
    private val redoStack = ArrayList<Edit>()

    /** An immutable copy, safe to hand to the UI. */
    val strokes: List<Stroke> get() = applied.toList()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Adds a new stroke on top. */
    fun add(stroke: Stroke) {
        applied.add(stroke)
        record(Edit.Add(stroke))
    }

    /**
     * Removes the strokes with the given [ids] as ONE undoable step.
     * @return false if none of them were on the board.
     */
    fun remove(ids: Set<String>): Boolean {
        val removed = ArrayList<Removed>()
        for ((index, stroke) in applied.withIndex()) {
            if (stroke.id in ids) removed.add(Removed(index, stroke))
        }
        if (removed.isEmpty()) return false
        removeFromApplied(removed)
        record(Edit.Remove(removed))
        return true
    }

    /** Removes everything as one undoable step. @return false if the board was already empty. */
    fun clear(): Boolean = remove(applied.mapTo(HashSet()) { it.id })

    /** @return true if something was undone. */
    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        // removeAt(lastIndex) instead of removeLast(): the latter resolves to a JDK 21
        // method on newer compileSdk and crashes on older Android versions.
        val edit = undoStack.removeAt(undoStack.lastIndex)
        when (edit) {
            is Edit.Add -> applied.removeAll { it.id == edit.stroke.id }
            // Re-inserting in ascending index order restores the original positions.
            is Edit.Remove -> for (r in edit.removed) applied.add(r.index, r.stroke)
        }
        redoStack.add(edit)
        return true
    }

    /** @return true if something was redone. */
    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        val edit = redoStack.removeAt(redoStack.lastIndex)
        when (edit) {
            is Edit.Add -> applied.add(edit.stroke)
            is Edit.Remove -> removeFromApplied(edit.removed)
        }
        undoStack.add(edit)
        return true
    }

    /** Every new edit invalidates whatever could previously be redone. */
    private fun record(edit: Edit) {
        undoStack.add(edit)
        redoStack.clear()
    }

    private fun removeFromApplied(removed: List<Removed>) {
        val ids = removed.mapTo(HashSet()) { it.stroke.id }
        applied.removeAll { it.id in ids }
    }
}
