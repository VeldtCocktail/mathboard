package com.example.mathboard.canvas

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Full-size infinite whiteboard.
 *
 * Stateless with respect to the document: the caller owns [strokes] and receives new
 * ones through [onStrokeCompleted]. The pan/zoom camera is [viewport]; the stroke being
 * drawn right now is private to this composable.
 *
 * Pan/zoom and in-progress drawing only invalidate the *draw* phase, so there is no
 * recomposition while the user writes.
 *
 * @param penWidth Width on screen at the moment of drawing. The stored width is scaled
 *   into world units, so lines don't get fatter just because you were zoomed in.
 * @param mode Whether finger / ball-tip-pen touches draw or navigate the canvas.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WhiteboardCanvas(
    strokes: List<Stroke>,
    viewport: Viewport,
    onStrokeCompleted: (Stroke) -> Unit,
    modifier: Modifier = Modifier,
    penColor: Color = Color.Black,
    penWidth: Dp = 3.dp,
    paperColor: Color = Color.White,
    gridColor: Color = Color(0xFFE3E6EA),
    mode: InteractionMode = InteractionMode.Draw,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val liveStroke = remember { LiveStroke() }

    // The input handler outlives recompositions, so give it "always current" readers
    // instead of recreating it whenever a parameter changes mid-gesture.
    val currentColor = rememberUpdatedState(penColor.toArgb())
    val currentWidthPx = rememberUpdatedState(with(density) { penWidth.toPx() })
    val currentOnCompleted = rememberUpdatedState(onStrokeCompleted)
    val currentMode = rememberUpdatedState(mode)

    val handler = remember(viewport, liveStroke) {
        CanvasInputHandler(
            viewport = viewport,
            liveStroke = liveStroke,
            penColorArgb = { currentColor.value },
            penWidthPx = { currentWidthPx.value },
            onStrokeCompleted = { currentOnCompleted.value(it) },
            mode = { currentMode.value },
        )
    }

    // Reused across frames to avoid allocating in the draw loop.
    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
            strokeJoin = StrokeJoin.Round
        }
    }
    val livePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInteropFilter { event ->
                // Ask for events as they arrive instead of being aligned to vsync.
                // Must be requested while handling ACTION_DOWN; it lasts for the gesture.
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    view.requestUnbufferedDispatch(event)
                }
                handler.onTouchEvent(event)
            },
    ) {
        drawRect(paperColor)
        drawGrid(viewport, gridColor)

        val visible = viewport.visibleWorldRect(size.width, size.height)

        drawIntoCanvas { canvas ->
            canvas.save()
            // From here on we draw in world coordinates; the matrix does pan and zoom.
            canvas.nativeCanvas.concat(viewport.matrix)

            for (stroke in strokes) {
                if (!stroke.bounds.overlaps(visible)) continue // off-screen: skip
                paint.color = Color(stroke.colorArgb)
                paint.strokeWidth = stroke.width
                canvas.drawPath(stroke.path, paint)
            }

            val live = liveStroke.points // also subscribes this scope to live updates
            if (live.isNotEmpty()) {
                livePath.rewind()
                livePath.addSmoothedStroke(live)
                paint.color = Color(liveStroke.colorArgb)
                paint.strokeWidth = liveStroke.width
                canvas.drawPath(livePath, paint)
            }

            canvas.restore()
        }
    }
}
