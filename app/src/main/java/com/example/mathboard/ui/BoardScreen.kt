package com.example.mathboard.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.mathboard.R
import com.example.mathboard.canvas.InteractionMode
import com.example.mathboard.canvas.WhiteboardCanvas
import com.example.mathboard.export.ExportFormat
import com.example.mathboard.tools.ToolSettings

/**
 * The whiteboard with a floating top bar (back, Draw checkbox, undo, redo, more) and a
 * floating bottom toolbar (tools, color, width). "More" holds Export (PNG/PDF/LaTeX)
 * and Clear canvas.
 */
@Composable
fun BoardScreen(
    session: BoardSession,
    settings: ToolSettings,
    exporter: ExportController,
    saveFailed: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val board = session.board
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }

    // Android 8 and 9 need a runtime permission to save to the gallery/Downloads;
    // 10+ needs none. When it has to be asked for, remember the chosen export meanwhile.
    var pendingSave by remember { mutableStateOf<ExportChoice?>(null) }

    fun saveExport(choice: ExportChoice) {
        if (choice.kind.isText) {
            exporter.startTextExport(board.strokes, session.name, choice, share = false)
            return
        }
        when (choice.format) {
            ExportFormat.Png ->
                exporter.saveToGallery(board.strokes, session.name, choice.background)
            ExportFormat.Pdf, ExportFormat.Tex -> exporter.saveDocument(
                board.strokes, session.name, choice.format, choice.includeGrid,
            )
        }
    }

    fun shareExport(choice: ExportChoice) {
        if (choice.kind.isText) {
            exporter.startTextExport(board.strokes, session.name, choice, share = true)
            return
        }
        when (choice.format) {
            ExportFormat.Png ->
                exporter.shareImage(board.strokes, session.name, choice.background)
            ExportFormat.Pdf, ExportFormat.Tex -> exporter.shareDocument(
                board.strokes, session.name, choice.format, choice.includeGrid,
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val choice = pendingSave
        pendingSave = null
        if (granted && choice != null) {
            saveExport(choice)
        } else if (!granted) {
            Toast.makeText(context, R.string.export_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    fun requestSave(choice: ExportChoice) {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingSave = choice
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            saveExport(choice)
        }
    }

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
            hasStrokes = board.strokes.isNotEmpty(),
            saveFailed = saveFailed,
            onBack = onBack,
            onUndo = session::undo,
            onRedo = session::redo,
            onExport = { showExport = true },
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

        if (exporter.busy) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
    }

    if (showExport) {
        ExportDialog(
            strokes = board.strokes,
            onSave = { showExport = false; requestSave(it) },
            onShare = { showExport = false; shareExport(it) },
            onDismiss = { showExport = false },
        )
    }

    exporter.textPreview?.let { preview ->
        TextPreviewDialog(
            initialText = preview.text,
            share = preview.share,
            onConfirm = { exporter.confirmTextExport(it) },
            onDismiss = { exporter.dismissTextPreview() },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_title)) },
            text = { Text(stringResource(R.string.clear_message)) },
            confirmButton = {
                TextButton(onClick = { session.clear(); confirmClear = false }) {
                    Text(
                        stringResource(R.string.clear_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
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
    hasStrokes: Boolean,
    saveFailed: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onExport: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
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
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.undo))
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(painterResource(R.drawable.ic_redo), stringResource(R.string.redo))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more_actions))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    // Both need something on the board to act on.
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_menu)) },
                        enabled = hasStrokes,
                        onClick = { menuOpen = false; onExport() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.clear_canvas)) },
                        enabled = hasStrokes,
                        onClick = { menuOpen = false; onClear() },
                    )
                }
            }
        }
    }
}
