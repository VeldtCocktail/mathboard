package com.example.mathboard.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.mathboard.R
import com.example.mathboard.canvas.InteractionMode
import com.example.mathboard.canvas.WhiteboardCanvas
import com.example.mathboard.tools.ToolSettings

/**
 * The whiteboard with a floating top bar (back, Draw checkbox, undo, redo, clear) and a
 * floating bottom toolbar (tools, color, width).
 */
@Composable
fun BoardScreen(
    session: BoardSession,
    settings: ToolSettings,
    saveFailed: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = session.board
    var confirmClear by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        WhiteboardCanvas(
            strokes = board.strokes,
            viewport = session.viewport,
            settings = settings,
            onStrokeCompleted = session::onStrokeCompleted,
            onStrokesErased = session::onStrokesErased,
        )

        BoardTopBar(
            drawing = settings.mode == InteractionMode.Draw,
            onDrawingChange = {
                settings.mode = if (it) InteractionMode.Draw else InteractionMode.Navigate
            },
            canUndo = board.canUndo,
            canRedo = board.canRedo,
            canClear = board.strokes.isNotEmpty(),
            saveFailed = saveFailed,
            onBack = onBack,
            onUndo = session::undo,
            onRedo = session::redo,
            onClear = { confirmClear = true },
            modifier = Modifier
                .align(Alignment.TopCenter)
                // The canvas draws edge to edge; keep the controls out of system bars/cutouts.
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp),
        )

        BoardToolbar(
            settings = settings,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_title)) },
            text = { Text(stringResource(R.string.clear_message)) },
            confirmButton = {
                TextButton(onClick = { session.clear(); confirmClear = false }) {
                    Text(stringResource(R.string.clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun BoardTopBar(
    drawing: Boolean,
    onDrawingChange: (Boolean) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    canClear: Boolean,
    saveFailed: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back_to_boards))
            }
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
            Spacer(Modifier.weight(1f))
            if (saveFailed) {
                Text(
                    text = stringResource(R.string.save_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo))
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo))
            }
            IconButton(onClick = onClear, enabled = canClear) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.clear_canvas))
            }
        }
    }
}
