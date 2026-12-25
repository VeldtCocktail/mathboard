package com.example.mathboard.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.mathboard.R
import com.example.mathboard.tools.ToolSettings
import com.example.mathboard.tools.ToolType
import kotlin.math.roundToInt

/** Floating bottom toolbar: pen / eraser / arrow (+ curved toggle), color, and width. */
@Composable
fun BoardToolbar(
    settings: ToolSettings,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        // Scrolls sideways instead of overflowing on narrow screens.
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolToggle(
                checked = settings.tool == ToolType.Pen,
                onClick = { settings.tool = ToolType.Pen },
                iconRes = R.drawable.ic_pen,
                labelRes = R.string.tool_pen,
            )
            ToolToggle(
                checked = settings.tool == ToolType.Eraser,
                onClick = { settings.tool = ToolType.Eraser },
                iconRes = R.drawable.ic_eraser,
                labelRes = R.string.tool_eraser,
            )
            ToolToggle(
                checked = settings.tool == ToolType.Arrow,
                onClick = { settings.tool = ToolType.Arrow },
                iconRes = R.drawable.ic_arrow,
                labelRes = R.string.tool_arrow,
            )
            if (settings.tool == ToolType.Arrow) {
                // Option of the arrow tool: fit a curve to the drag instead of a straight line.
                ToolToggle(
                    checked = settings.curvedArrows,
                    onClick = { settings.curvedArrows = !settings.curvedArrows },
                    iconRes = R.drawable.ic_curved_arrow,
                    labelRes = R.string.curved_arrow,
                )
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(24.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )

            ColorButton(settings)
            WidthButton(settings)
        }
    }
}

@Composable
private fun ToolToggle(
    checked: Boolean,
    onClick: () -> Unit,
    iconRes: Int,
    labelRes: Int,
) {
    IconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        colors = IconButtonDefaults.iconToggleButtonColors(
            // Selected = accent at ~15% with accent icon, per the skill.
            checkedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            checkedContentColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(painterResource(iconRes), stringResource(labelRes))
    }
}

/** Button showing the current width as a dot; opens a menu with a slider and a live preview. */
@Composable
private fun WidthButton(settings: ToolSettings) {
    var open by remember { mutableStateOf(false) }

    val widthLabel = stringResource(R.string.stroke_width)
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.semantics { contentDescription = widthLabel },
        ) {
            // Dot diameter = stroke width, clamped so it always fits the 24dp icon area.
            Box(
                modifier = Modifier
                    .size(settings.widthDp.coerceIn(2f, 24f).dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(
                modifier = Modifier
                    .width(240.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    stringResource(R.string.stroke_width_value, settings.widthDp.roundToInt()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = settings.widthDp,
                    onValueChange = { settings.widthDp = it },
                    valueRange = ToolSettings.MIN_WIDTH_DP..ToolSettings.MAX_WIDTH_DP,
                )
                // Preview of the line in the current color and width.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(settings.widthDp.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(settings.colorArgb)),
                    )
                }
            }
        }
    }
}
