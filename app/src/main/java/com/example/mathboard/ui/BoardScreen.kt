package com.example.mathboard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mathboard.R
import com.example.mathboard.canvas.InteractionMode
import com.example.mathboard.canvas.WhiteboardCanvas

/** The whiteboard with a floating bar: Draw checkbox, undo, redo. */
@Composable
fun BoardScreen(
    modifier: Modifier = Modifier,
    viewModel: BoardViewModel = viewModel(),
) {
    val board = viewModel.board

    Box(modifier = modifier.fillMaxSize()) {
        WhiteboardCanvas(
            strokes = board.strokes,
            viewport = viewModel.viewport,
            onStrokeCompleted = viewModel::onStrokeCompleted,
            mode = viewModel.mode,
        )

        BoardToolbar(
            drawing = viewModel.mode == InteractionMode.Draw,
            onDrawingChange = viewModel::setDrawing,
            canUndo = board.canUndo,
            canRedo = board.canRedo,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            modifier = Modifier
                .align(Alignment.TopEnd)
                // The canvas draws edge to edge; keep the controls out of system bars/cutouts.
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp),
        )
    }
}

@Composable
private fun BoardToolbar(
    drawing: Boolean,
    onDrawingChange: (Boolean) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Checked = pen/finger draws. Unchecked = pen/finger pans and pinch-zooms.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable(role = Role.Checkbox) { onDrawingChange(!drawing) }
                    .padding(start = 8.dp, end = 12.dp),
            ) {
                // The row handles the click, so the checkbox itself needs no handler.
                Checkbox(checked = drawing, onCheckedChange = null)
                Text(stringResource(R.string.draw_mode), modifier = Modifier.padding(start = 8.dp))
            }
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo))
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo))
            }
        }
    }
}
