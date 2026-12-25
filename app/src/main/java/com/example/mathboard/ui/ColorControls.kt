package com.example.mathboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mathboard.R
import com.example.mathboard.tools.PenPalette
import com.example.mathboard.tools.ToolSettings

/**
 * Toolbar button showing the current color. Opens a menu with the four preset colors, the
 * custom color, and an "Edit custom color…" button.
 */
@Composable
fun ColorButton(settings: ToolSettings) {
    var open by remember { mutableStateOf(false) }
    var editingCustom by remember { mutableStateOf(false) }

    val colorLabel = stringResource(R.string.pen_color)
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = colorLabel },
        ) {
            ColorDot(argb = settings.colorArgb, size = 28.dp, selected = false)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (argb in PenPalette.presets) {
                        ColorDot(
                            argb = argb,
                            size = 36.dp,
                            selected = settings.colorArgb == argb,
                            label = stringResource(presetLabel(argb)),
                            onClick = { settings.colorArgb = argb; open = false },
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ColorDot(
                        argb = settings.customColorArgb,
                        size = 36.dp,
                        selected = settings.colorArgb == settings.customColorArgb,
                        label = stringResource(R.string.color_custom),
                        onClick = { settings.colorArgb = settings.customColorArgb; open = false },
                    )
                    TextButton(onClick = { open = false; editingCustom = true }) {
                        Text(stringResource(R.string.edit_custom_color))
                    }
                }
            }
        }
    }

    if (editingCustom) {
        CustomColorDialog(
            initialArgb = settings.customColorArgb,
            onConfirm = { argb ->
                settings.customColorArgb = argb
                settings.colorArgb = argb // using the custom color right away is what people expect
                editingCustom = false
            },
            onDismiss = { editingCustom = false },
        )
    }
}

private fun presetLabel(argb: Int): Int = when (argb) {
    PenPalette.BLACK -> R.string.color_black
    PenPalette.BLUE -> R.string.color_blue
    PenPalette.RED -> R.string.color_red
    PenPalette.GREEN -> R.string.color_green
    else -> R.string.color_custom
}

/** A round color swatch; with [onClick] it is a button. [selected] draws a thick ring. */
@Composable
private fun ColorDot(
    argb: Int,
    size: Dp,
    selected: Boolean,
    label: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val dot = Modifier
        .size(size)
        .clip(CircleShape)
        .background(Color(argb))
        .border(if (selected) 3.dp else 1.dp, ring, CircleShape)
    if (onClick == null) {
        Box(modifier = dot)
    } else {
        // 48dp touch target around the swatch, exposed as a selectable
        // radio-style control so screen readers announce name + state.
        Box(
            modifier = Modifier
                .size(48.dp)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { if (label != null) contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Box(modifier = dot)
        }
    }
}

/** Pick any color with hue / saturation / brightness sliders and a live preview. */
@Composable
private fun CustomColorDialog(
    initialArgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = remember(initialArgb) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialArgb, it) }
    }
    var hue by remember { mutableFloatStateOf(initial[0]) }
    var saturation by remember { mutableFloatStateOf(initial[1]) }
    var brightness by remember { mutableFloatStateOf(initial[2]) }
    val color = Color.hsv(hue, saturation, brightness)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_color_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(color),
                )
                LabeledSlider(stringResource(R.string.hue), hue, 0f..360f) { hue = it }
                LabeledSlider(stringResource(R.string.saturation), saturation, 0f..1f) { saturation = it }
                LabeledSlider(stringResource(R.string.brightness), brightness, 0f..1f) { brightness = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(color.toArgb()) }) {
                Text(stringResource(R.string.use_color))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
