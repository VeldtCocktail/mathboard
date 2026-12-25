package com.example.mathboard.canvas

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.example.mathboard.tools.StrokeEraser
import com.example.mathboard.tools.ToolSettings
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke

/** Radius of the eraser on screen. Converted to world units per gesture. */
private val ERASER_RADIUS = 14.dp

/**
 * Full-size infinite whiteboard.
 *
 * Stateless with respect to the document: the caller owns [strokes] and receives new
 * ones through [onStrokeCompleted] and erased ones through [onStrokesErased]. The
 * pan/zoom camera is [viewport]; the tool in use comes from [settings]. The stroke being
 * drawn (or the erase in progress) is private to this composable.
 *
 * Pan/zoom, in-progress drawing and erasing only invalidate the *draw* phase, so there is
 * no recomposition while the user writes.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WhiteboardCanvas(
    strokes: List<Stroke>,
    viewport: Viewport,
    settings: ToolSettings,
    onStrokeCompleted: (Stroke) -> Unit,
    onStrokesErased: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    // Light "paper" (gui-design light bg/border tokens) in both themes:
    // boards are mostly black ink and would vanish on a dark board.
    paperColor: Color = Color(0xFFF4F5F7),
    gridColor: Color = Color(0xFFD8DBE2),
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val liveStroke = remember { LiveStroke() }
    val eraser = remember { StrokeEraser() }
    val eraserRadiusPx = with(density) { ERASER_RADIUS.toPx() }

    // The input handler outlives recompositions, so give it "always current" readers
    // instead of recreating it whenever a parameter changes mid-gesture.
    val currentDensity = rememberUpdatedState(density.density)
    val currentStrokes = rememberUpdatedState(strokes)
    val currentOnCompleted = rememberUpdatedState(onStrokeCompleted)
    val currentOnErased = rememberUpdatedState(onStrokesErased)

    val handler = remember(viewport, liveStroke, eraser, settings, eraserRadiusPx) {
        CanvasInputHandler(
            viewport = viewport,
            liveStroke = liveStroke,
            eraser = eraser,
            // ToolSettings is snapshot state; reading it here always gives the latest value.
            tool = { settings.tool },
            curvedArrows = { settings.curvedArrows },
            mode = { settings.mode },
            penColorArgb = { settings.colorArgb },
            penWidthPx = { settings.widthDp * currentDensity.value },
            eraserRadiusPx = eraserRadiusPx,
            strokes = { currentStrokes.value },
            onStrokeCompleted = { currentOnCompleted.value(it) },
            onStrokesErased = { currentOnErased.value(it) },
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
        val erasing = eraser.pending // also subscribes this scope to eraser updates

        drawIntoCanvas { canvas ->
            canvas.save()
            // From here on we draw in world coordinates; the matrix does pan and zoom.
            canvas.nativeCanvas.concat(viewport.matrix)

            for (stroke in strokes) {
                if (stroke.id in erasing) continue // touched by the eraser: hide immediately
                if (!stroke.bounds.overlaps(visible)) continue // off-screen: skip
                paint.color = Color(stroke.colorArgb)
                paint.strokeWidth = stroke.width
                canvas.drawPath(stroke.path, paint)
            }

            val live = liveStroke.points // also subscribes this scope to live updates
            if (live.isNotEmpty()) {
                livePath.rewind()
                when (liveStroke.kind) {
                    StrokeKind.Freehand -> livePath.addSmoothedStroke(live)
                    StrokeKind.Arrow -> liveStroke.arrowPreview()?.let {
                        livePath.addArrow(it, liveStroke.width)
                    }
                }
                paint.color = Color(liveStroke.colorArgb)
                paint.strokeWidth = liveStroke.width
                canvas.drawPath(livePath, paint)
            }

            canvas.restore()
        }

        // Eraser ring, in screen space so it keeps its size at any zoom.
        eraser.cursor?.let { world ->
            val center = viewport.worldToScreen(world.x, world.y)
            drawCircle(
                color = Color(0xCC4F6BED), // light-theme accent, visible on paper
                radius = eraserRadiusPx,
                center = center,
                style = DrawStroke(width = 2f),
            )
        }
    }
}
