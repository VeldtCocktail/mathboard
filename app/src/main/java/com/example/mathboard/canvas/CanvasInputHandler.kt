package com.example.mathboard.canvas

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import com.example.mathboard.tools.StrokeEraser
import com.example.mathboard.tools.ToolType
import kotlin.math.hypot

/**
 * Turns raw [MotionEvent]s into strokes, erasing and viewport changes.
 *
 * Rules:
 *  - A real stylus (and mouse, so desktop/ChromeOS testing works) always **draws**.
 *    The stylus's eraser end, if it has one, always erases.
 *  - What a *finger* does depends on [mode], which is read once at the start of each
 *    gesture (so toggling mid-gesture never changes the gesture in progress):
 *      - [InteractionMode.Draw]: the finger draws. This is how capacitive ball-tip pens
 *        work, since Android reports them as fingers. Only the first pointer draws;
 *        any additional touches (resting palm, extra fingers) are ignored.
 *      - [InteractionMode.Navigate]: 1 finger pans, 2+ fingers pan and pinch-zoom.
 *  - "Draws" means "uses the selected tool" ([tool]): pen, arrow or eraser. The tool is
 *    also latched at the start of the gesture.
 *  - Palm rejection for real styluses: while the stylus is down, finger touches are
 *    ignored. When the stylus lands, any pan in progress is abandoned. A finger that
 *    lands within [palmGraceMillis] after the stylus lifts is ignored for its whole
 *    lifetime, since palms linger. (A ball-tip pen can't be told apart from a palm by
 *    tool type, so this only applies to real styluses.)
 *
 * All callbacks run on the main thread. MotionEvents are recycled by the framework
 * after the call, so nothing here keeps a reference to one.
 */
class CanvasInputHandler(
    private val viewport: Viewport,
    private val liveStroke: LiveStroke,
    private val eraser: StrokeEraser,
    private val tool: () -> ToolType,
    private val curvedArrows: () -> Boolean,
    private val mode: () -> InteractionMode,
    private val penColorArgb: () -> Int,
    private val penWidthPx: () -> Float,
    private val eraserRadiusPx: Float,
    private val strokes: () -> List<Stroke>,
    private val onStrokeCompleted: (Stroke) -> Unit,
    private val onStrokesErased: (Set<String>) -> Unit,
    private val palmGraceMillis: Long = 300L,
) {
    /** True if fingers draw for the gesture in progress (latched at ACTION_DOWN). */
    private var fingerDraws = false

    /** Pointer id currently drawing (stylus, mouse or, in Draw mode, a finger). */
    private var drawPointerId = NO_POINTER

    /** Whether that pointer is a real stylus/mouse (true) or a finger / ball-tip pen (false). */
    private var drawerIsRealStylus = false

    /** The tool in use for the current stroke (latched when the stroke begins). */
    private var activeTool = ToolType.Pen

    /** Previous eraser position, so each sample sweeps a segment and can't skip strokes. */
    private var lastEraseWorld: Offset? = null

    /**
     * Bitmask of pointer ids currently driving pan/zoom. A Long, because
     * `1 shl 31` is negative and `1 shl 32` wraps to 1 in Kotlin/JVM, which
     * would alias two different pointers onto the same bit.
     */
    private var fingerMask = 0L

    private var lastStylusUpTime = -1_000_000L

    // Previous gesture sample, used to compute per-event deltas.
    private var baselineValid = false
    private var baseCount = 0
    private var baseCx = 0f
    private var baseCy = 0f
    private var baseSpread = 0f

    // Scratch output of sampleFingers().
    private var sampleCount = 0
    private var sampleCx = 0f
    private var sampleCy = 0f
    private var sampleSpread = 0f

    /** Always returns true so we keep receiving the whole gesture. */
    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                reset() // a new gesture starts clean, even if a previous one never ended
                fingerDraws = mode() == InteractionMode.Draw
                onPointerDown(event, event.actionIndex)
            }
            MotionEvent.ACTION_POINTER_DOWN -> onPointerDown(event, event.actionIndex)
            MotionEvent.ACTION_MOVE -> onMove(event)
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP -> onPointerUp(event, event.actionIndex)
            MotionEvent.ACTION_CANCEL -> {
                // A cancelled stylus gesture still leaves a palm behind.
                if (drawerIsRealStylus && drawPointerId != NO_POINTER) {
                    lastStylusUpTime = event.eventTime
                }
                reset()
            }
        }
        return true
    }

    // ---------------------------------------------------------------- pointer down

    private fun onPointerDown(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        val toolType = event.getToolType(index)

        when {
            isDrawingTool(event, index) -> {
                // A real stylus/mouse preempts a finger that started drawing
                // first (that "finger" is usually the palm): drop its stroke.
                val preemptsFinger = drawPointerId != NO_POINTER && !drawerIsRealStylus &&
                    toolType != MotionEvent.TOOL_TYPE_FINGER
                if (preemptsFinger) {
                    liveStroke.discard()
                    eraser.cancel()
                    lastEraseWorld = null
                    drawPointerId = NO_POINTER
                }
                if (drawPointerId == NO_POINTER) beginStroke(event, index, id)
            }

            toolType == MotionEvent.TOOL_TYPE_FINGER -> {
                val palm = drawPointerId != NO_POINTER ||
                    event.eventTime - lastStylusUpTime < palmGraceMillis
                if (!palm && id in 0..62) {
                    fingerMask = fingerMask or (1L shl id)
                    resetBaseline(event, excludeIndex = NO_INDEX)
                }
            }
            // TOOL_TYPE_UNKNOWN: ignored.
        }
    }

    private fun isDrawingTool(event: MotionEvent, index: Int): Boolean {
        val toolType = event.getToolType(index)
        return toolType == MotionEvent.TOOL_TYPE_STYLUS ||
            // Only the primary mouse button draws; right/middle clicks are not ink.
            (toolType == MotionEvent.TOOL_TYPE_MOUSE &&
                event.buttonState and MotionEvent.BUTTON_PRIMARY != 0) ||
            toolType == MotionEvent.TOOL_TYPE_ERASER ||
            (fingerDraws && toolType == MotionEvent.TOOL_TYPE_FINGER)
    }

    private fun beginStroke(event: MotionEvent, index: Int, id: Int) {
        val toolType = event.getToolType(index)
        drawPointerId = id
        drawerIsRealStylus = toolType != MotionEvent.TOOL_TYPE_FINGER

        // Stylus wins: abandon any pan/zoom so resting palms can't move the canvas.
        fingerMask = 0L
        baselineValid = false

        activeTool = if (toolType == MotionEvent.TOOL_TYPE_ERASER) ToolType.Eraser else tool()
        lastEraseWorld = null

        // Keep the on-screen width constant regardless of the zoom at draw time.
        val widthWorld = penWidthPx() / viewport.scale
        when (activeTool) {
            ToolType.Pen -> liveStroke.begin(StrokeKind.Freehand, penColorArgb(), widthWorld)
            ToolType.Arrow ->
                liveStroke.begin(StrokeKind.Arrow, penColorArgb(), widthWorld, curved = curvedArrows())
            ToolType.Eraser -> eraser.begin()
        }
        appendPoint(event.getX(index), event.getY(index), event.eventTime, event.getPressure(index))
    }

    // ------------------------------------------------------------------- move

    private fun onMove(event: MotionEvent) {
        if (drawPointerId != NO_POINTER) {
            val index = event.findPointerIndex(drawPointerId)
            if (index < 0) return

            // The system batches samples between frames. Historical samples are the
            // extra points that keep fast strokes smooth instead of polygonal.
            for (h in 0 until event.historySize) {
                appendPoint(
                    event.getHistoricalX(index, h),
                    event.getHistoricalY(index, h),
                    event.getHistoricalEventTime(h),
                    event.getHistoricalPressure(index, h),
                )
            }
            appendPoint(event.getX(index), event.getY(index), event.eventTime, event.getPressure(index))
        } else if (fingerMask != 0L) {
            updateGesture(event)
        }
    }

    private fun appendPoint(x: Float, y: Float, time: Long, pressure: Float) {
        val world = viewport.screenToWorld(x, y)
        if (activeTool == ToolType.Eraser) {
            val radiusWorld = eraserRadiusPx / viewport.scale
            eraser.eraseAlong(strokes(), lastEraseWorld ?: world, world, radiusWorld)
            lastEraseWorld = world
        } else {
            liveStroke.add(StrokePoint(world.x, world.y, time, pressure))
        }
    }

    // --------------------------------------------------------------- pointer up

    private fun onPointerUp(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)

        if (id == drawPointerId) {
            appendPoint(event.getX(index), event.getY(index), event.eventTime, event.getPressure(index))
            finishDrawing()
            drawPointerId = NO_POINTER
            // Only a real stylus leaves a palm behind; a ball-tip pen IS the finger.
            if (drawerIsRealStylus) lastStylusUpTime = event.eventTime
        } else if (id in 0..62 && fingerMask and (1L shl id) != 0L) {
            fingerMask = fingerMask and (1L shl id).inv()
            // Re-baseline from the fingers that remain so the canvas doesn't jump.
            resetBaseline(event, excludeIndex = index)
        }
    }

    private fun finishDrawing() {
        if (activeTool == ToolType.Eraser) {
            val ids = eraser.finish()
            lastEraseWorld = null
            if (ids.isNotEmpty()) onStrokesErased(ids)
        } else {
            liveStroke.finish()?.let(onStrokeCompleted)
        }
    }

    // -------------------------------------------------------------- pan / zoom

    private fun updateGesture(event: MotionEvent) {
        sampleFingers(event, excludeIndex = NO_INDEX)
        if (sampleCount == 0) return

        if (baselineValid && sampleCount == baseCount) {
            // Pinch zoom only makes sense with two or more fingers.
            val zoom = if (sampleCount >= 2 && baseSpread > MIN_SPREAD_PX) {
                sampleSpread / baseSpread
            } else {
                1f
            }
            viewport.transformBy(
                fromFocal = Offset(baseCx, baseCy),
                toFocal = Offset(sampleCx, sampleCy),
                zoom = zoom,
            )
        }
        storeBaseline()
    }

    private fun resetBaseline(event: MotionEvent, excludeIndex: Int) {
        sampleFingers(event, excludeIndex)
        if (sampleCount == 0) {
            baselineValid = false
        } else {
            storeBaseline()
        }
    }

    private fun storeBaseline() {
        baseCount = sampleCount
        baseCx = sampleCx
        baseCy = sampleCy
        baseSpread = sampleSpread
        baselineValid = true
    }

    /**
     * Computes the centroid and average distance from it ("spread") of the active
     * fingers, skipping [excludeIndex] (the pointer that is lifting in POINTER_UP,
     * which is still present in that event). Results land in the sample* fields.
     */
    private fun sampleFingers(event: MotionEvent, excludeIndex: Int) {
        var count = 0
        var sumX = 0f
        var sumY = 0f
        for (i in 0 until event.pointerCount) {
            if (i == excludeIndex || !isActiveFinger(event.getPointerId(i))) continue
            sumX += event.getX(i)
            sumY += event.getY(i)
            count++
        }
        sampleCount = count
        if (count == 0) return

        sampleCx = sumX / count
        sampleCy = sumY / count

        var distance = 0f
        for (i in 0 until event.pointerCount) {
            if (i == excludeIndex || !isActiveFinger(event.getPointerId(i))) continue
            distance += hypot(event.getX(i) - sampleCx, event.getY(i) - sampleCy)
        }
        sampleSpread = distance / count
    }

    private fun isActiveFinger(id: Int) = id in 0..62 && fingerMask and (1L shl id) != 0L

    // ------------------------------------------------------------------ reset

    /** Clears all gesture state and discards any stroke or erase in progress. */
    private fun reset() {
        liveStroke.discard()
        eraser.cancel()
        lastEraseWorld = null
        drawPointerId = NO_POINTER
        fingerMask = 0L
        baselineValid = false
    }

    private companion object {
        const val NO_POINTER = -1
        const val NO_INDEX = -1

        /** Below this finger spread, a zoom ratio would be dominated by noise. */
        const val MIN_SPREAD_PX = 1f
    }
}
