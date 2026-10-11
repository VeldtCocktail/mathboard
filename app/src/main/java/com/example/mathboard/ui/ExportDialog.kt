package com.example.mathboard.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.mathboard.R
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.export.BoardImageRenderer
import com.example.mathboard.export.ImageBackground

/**
 * "Export as image" options: background (white or transparent), the resulting image size,
 * and the two ways to get the PNG out: save to gallery or share.
 */
@Composable
fun ExportDialog(
    strokes: List<Stroke>,
    onSave: (ImageBackground) -> Unit,
    onShare: (ImageBackground) -> Unit,
    onDismiss: () -> Unit,
) {
    var background by remember { mutableStateOf(ImageBackground.White) }
    val plan = remember(strokes) { BoardImageRenderer.plan(strokes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                if (plan != null) {
                    Text(
                        text = stringResource(R.string.export_size, plan.widthPx, plan.heightPx),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                BackgroundOption(
                    selected = background == ImageBackground.White,
                    label = stringResource(R.string.export_white),
                    onClick = { background = ImageBackground.White },
                )
                BackgroundOption(
                    selected = background == ImageBackground.Transparent,
                    label = stringResource(R.string.export_transparent),
                    onClick = { background = ImageBackground.Transparent },
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onShare(background) }) {
                    Text(stringResource(R.string.export_share))
                }
                TextButton(onClick = { onSave(background) }) {
                    Text(stringResource(R.string.export_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun BackgroundOption(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        // The row handles the click, so the radio button itself needs no handler.
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}
