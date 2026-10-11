package com.example.mathboard.canvas

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

/**
 * Turns raw [MotionEvent]s into strokes and viewport changes.
 *
 * Rules:
 *  - A real stylus (and mouse, so desktop/ChromeOS testing works) always **draws**.
 *  - What a *finger* does depends on [mode], which is read once at the start of each
 *    gesture (so toggling mid-gesture never changes the gesture in progress):
 *      - [InteractionMode.Draw]: the finger draws. This is how capacitive ball-tip pens
 *        work, since Android reports them as fingers. Only the first pointer draws;
 *        any additional touches (resting palm, extra fingers) are ignored.
 *      - [InteractionMode.Navigate]: 1 finger pans, 2+ fingers pan and pinch-zoom.
 *  - Palm rejection for real styluses: while the stylus is down, finger touches are
 *    ignored. When the stylus lands, any pan in progress is abandoned. A finger that
 *    lands within [palmGraceMillis] after the stylus lifts is ignored for its whole
 *    lifetime, since palms linger. (A ball-tip pen can't be told apart from a palm by
 *    tool type, so this only applies to real styluses.)
 *  - Eraser/unknown tool types are ignored until the tools phase.
 *
 * All callbacks run on the main thread. MotionEvents are recycled by the framework
 * after the call, so nothing here keeps a reference to one.
 *
 * @param mode Current finger behaviour; read at ACTION_DOWN.
 */
class CanvasInputHandler(
    private val viewport: Viewport,
    private val liveStroke: LiveStroke,
    private val penColorArgb: () -> Int,
    private val penWidthPx: () -> Float,
    private val onStrokeCompleted: (Stroke) -> Unit,
    private val mode: () -> InteractionMode,
    private val palmGraceMillis: Long = 300L,
) {
    /** True if fingers draw for the gesture in progress (latched at ACTION_DOWN). */
    private var fingerDraws = false

    /** Pointer id currently drawing (stylus, mouse or, in Draw mode, a finger). */
    private var stylusPointerId = NO_POINTER

    /** Bitmask of pointer ids currently driving pan/zoom. Android ids are 0..31. */
    private var fingerMask = 0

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
            MotionEvent.ACTION_CANCEL -> reset()
        }
        return true
    }

    // ---------------------------------------------------------------- pointer down

    private fun onPointerDown(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)
        val tool = event.getToolType(index)

        when {
            isDrawingTool(tool) -> if (stylusPointerId == NO_POINTER) beginStroke(event, index, id)

            tool == MotionEvent.TOOL_TYPE_FINGER -> {
                val palm = stylusPointerId != NO_POINTER ||
                    event.eventTime - lastStylusUpTime < palmGraceMillis
                if (!palm) {
                    fingerMask = fingerMask or (1 shl id)
                    resetBaseline(event, excludeIndex = NO_INDEX)
                }
            }
            // TOOL_TYPE_ERASER / UNKNOWN: ignored for now.
        }
    }

    private fun isDrawingTool(tool: Int): Boolean =
        tool == MotionEvent.TOOL_TYPE_STYLUS ||
            tool == MotionEvent.TOOL_TYPE_MOUSE ||
            (fingerDraws && tool == MotionEvent.TOOL_TYPE_FINGER)

    private fun beginStroke(event: MotionEvent, index: Int, id: Int) {
        stylusPointerId = id

        // Stylus wins: abandon any pan/zoom so resting palms can't move the canvas.
        fingerMask = 0
        baselineValid = false

        // Keep the on-screen width constant regardless of the zoom at draw time.
        liveStroke.begin(penColorArgb(), penWidthPx() / viewport.scale)
        appendPoint(event.getX(index), event.getY(index), event.eventTime, event.getPressure(index))
    }

    // ------------------------------------------------------------------- move

    private fun onMove(event: MotionEvent) {
        if (stylusPointerId != NO_POINTER) {
            val index = event.findPointerIndex(stylusPointerId)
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
        } else if (fingerMask != 0) {
            updateGesture(event)
        }
    }

    private fun appendPoint(x: Float, y: Float, time: Long, pressure: Float) {
        val world = viewport.screenToWorld(x, y)
        liveStroke.add(StrokePoint(world.x, world.y, time, pressure))
    }

    // --------------------------------------------------------------- pointer up

    private fun onPointerUp(event: MotionEvent, index: Int) {
        val id = event.getPointerId(index)

        if (id == stylusPointerId) {
            appendPoint(event.getX(index), event.getY(index), event.eventTime, event.getPressure(index))
            liveStroke.finish()?.let(onStrokeCompleted)
            stylusPointerId = NO_POINTER
            lastStylusUpTime = event.eventTime
        } else if (fingerMask and (1 shl id) != 0) {
            fingerMask = fingerMask and (1 shl id).inv()
            // Re-baseline from the fingers that remain so the canvas doesn't jump.
            resetBaseline(event, excludeIndex = index)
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

    private fun isActiveFinger(id: Int) = fingerMask and (1 shl id) != 0

    // ------------------------------------------------------------------ reset

    /** Clears all gesture state and discards any stroke in progress. */
    private fun reset() {
        liveStroke.discard()
        stylusPointerId = NO_POINTER
        fingerMask = 0
        baselineValid = false
    }

    private companion object {
        const val NO_POINTER = -1
        const val NO_INDEX = -1

        /** Below this finger spread, a zoom ratio would be dominated by noise. */
        const val MIN_SPREAD_PX = 1f
    }
}
