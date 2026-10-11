package com.example.mathboard.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeHistory
import com.example.mathboard.canvas.Viewport
import com.example.mathboard.export.BoardDocument

/** Everything the screen needs to render the board. */
@Immutable
data class BoardState(
    val strokes: List<Stroke> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

/**
 * One open board: its strokes, undo history and camera.
 *
 * Created from a [BoardDocument] (new or loaded from disk) and turned back into one for
 * saving. [onEdited] is called after every change to the strokes so the owner can schedule
 * a save; [revision] counts those changes so it can tell whether anything needs saving.
 */
@Stable
class BoardSession(
    document: BoardDocument,
    private val onEdited: () -> Unit,
) {
    val id: String = document.id
    /** The board's display name; also used to name exported images. */
    val name: String = document.name
    private val createdAt: Long = document.createdAt
    private var lastEditedAt: Long = document.modifiedAt

    private val history = StrokeHistory(document.strokes)

    val viewport = Viewport().also { it.restore(document.view) }

    /**
     * Compose state rather than a StateFlow on purpose: the canvas clears its live stroke
     * in the same event handler that commits it here. Snapshot state applies both
     * writes in one frame, so the stroke never disappears for a frame in between.
     */
    var board by mutableStateOf(snapshot())
        private set

    /** Number of edits since the board was opened. */
    var revision = 0
        private set

    fun onStrokeCompleted(stroke: Stroke) {
        history.add(stroke)
        changed()
    }

    /** Called by the eraser when a drag ends; one call = one undo step. */
    fun onStrokesErased(ids: Set<String>) {
        if (history.remove(ids)) changed()
    }

    /** Removes everything (still undoable). */
    fun clear() {
        if (history.clear()) changed()
    }

    fun undo() {
        if (history.undo()) changed()
    }

    fun redo() {
        if (history.redo()) changed()
    }

    /** A snapshot of the current state for saving. */
    fun toDocument(): BoardDocument = BoardDocument(
        id = id,
        name = name,
        createdAt = createdAt,
        modifiedAt = lastEditedAt,
        view = viewport.snapshot(),
        strokes = history.strokes,
    )

    private fun changed() {
        revision++
        lastEditedAt = System.currentTimeMillis()
        board = snapshot()
        onEdited()
    }

    private fun snapshot() = BoardState(
        strokes = history.strokes,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
    )
}
