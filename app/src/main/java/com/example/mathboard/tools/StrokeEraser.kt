package com.example.mathboard.tools

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.mathboard.canvas.Stroke
import kotlin.math.max
import kotlin.math.min

/**
 * State of one stroke-eraser drag.
 *
 * While the eraser moves, strokes it touches are collected in [pending] (the canvas hides
 * them straight away for feedback). Nothing is removed from the document until the drag
 * ends and [finish] hands the ids over, so one drag becomes exactly one undo step.
 *
 * Like [com.example.mathboard.canvas.LiveStroke], this is read in the draw phase only, so
 * erasing never triggers recomposition.
 */
@Stable
class StrokeEraser {
    private val hit = HashSet<String>()

    /** Bumped when [hit] changes so draw scopes reading [pending] are invalidated. */
    private var revision by mutableIntStateOf(0)

    /** Eraser position in world coordinates, or null when not erasing. Drawn as a ring. */
    var cursor by mutableStateOf<Offset?>(null)
        private set

    /** Ids of strokes touched so far in this drag. */
    @Suppress("UNUSED_EXPRESSION")
    val pending: Set<String>
        get() {
            revision // snapshot read: subscribes the draw scope
            return hit
        }

    fun begin() {
        hit.clear()
        cursor = null
        revision++
    }

    /**
     * Sweeps a circle of [radius] (world units) along the segment [from]→[to] and marks every
     * stroke it touches. Sweeping the segment, not just the end point, means fast drags
     * can't skip over thin strokes between two touch samples.
     */
    fun eraseAlong(strokes: List<Stroke>, from: Offset, to: Offset, radius: Float) {
        cursor = to
        // Cheap reject: the swept area's bounding box, grown by the radius.
        val area = Rect(
            min(from.x, to.x) - radius,
            min(from.y, to.y) - radius,
            max(from.x, to.x) + radius,
            max(from.y, to.y) + radius,
        )
        var changed = false
        for (stroke in strokes) {
            if (stroke.id in hit || !stroke.bounds.overlaps(area)) continue
            if (touches(stroke, from, to, radius + stroke.width / 2f)) {
                hit.add(stroke.id)
                changed = true
            }
        }
        if (changed) revision++
    }

    /** Ends the drag and returns the ids to delete (empty if nothing was touched). */
    fun finish(): Set<String> {
        val result = HashSet(hit)
        cancel()
        return result
    }

    /** Ends the drag without deleting anything. */
    fun cancel() {
        hit.clear()
        cursor = null
        revision++
    }

    private fun touches(stroke: Stroke, a: Offset, b: Offset, reach: Float): Boolean {
        for (line in stroke.hitPolylines) {
            if (line.size == 1) {
                if (distancePointToSegment(line[0], a, b) <= reach) return true
                continue
            }
            for (i in 0 until line.size - 1) {
                if (distanceSegmentToSegment(a, b, line[i], line[i + 1]) <= reach) return true
            }
        }
        return false
    }
}
