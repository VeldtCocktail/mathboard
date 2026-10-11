package com.example.mathboard.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.mathboard.canvas.InteractionMode
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeHistory
import com.example.mathboard.canvas.Viewport

/** Everything the screen needs to render the board. */
@Immutable
data class BoardState(
    val strokes: List<Stroke> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

/**
 * Owns the document (strokes + undo history) and the camera, so both survive rotation.
 * Neither survives process death yet; persistence is a later phase.
 */
class BoardViewModel : ViewModel() {

    private val history = StrokeHistory()

    val viewport = Viewport()

    /**
     * Compose state rather than a StateFlow on purpose: the canvas clears its live stroke
     * in the same event handler that commits it here. Snapshot state applies both
     * writes in one frame, so the stroke never disappears for a frame in between.
     */
    var board by mutableStateOf(BoardState())
        private set

    /** Draw vs. move/zoom for finger and ball-tip-pen touches. Survives rotation. */
    var mode by mutableStateOf(InteractionMode.Draw)
        private set

    fun setDrawing(drawing: Boolean) {
        mode = if (drawing) InteractionMode.Draw else InteractionMode.Navigate
    }

    fun onStrokeCompleted(stroke: Stroke) {
        history.add(stroke)
        publish()
    }

    fun undo() {
        if (history.undo()) publish()
    }

    fun redo() {
        if (history.redo()) publish()
    }

    private fun publish() {
        board = BoardState(
            strokes = history.strokes,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
        )
    }
}
