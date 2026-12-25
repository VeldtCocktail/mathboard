package com.example.mathboard.recognition

import kotlin.math.max
import kotlin.math.min

/** Axis-aligned bounds of one stroke, in world coordinates. Pure data so
 *  grouping is unit-testable without Android/Compose types. */
data class StrokeBox(
    val index: Int,
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    val width: Double get() = max(0.0, right - left)
    val height: Double get() = max(0.0, bottom - top)
    val centerY: Double get() = (top + bottom) / 2.0
}

/** One visual line of handwriting: stroke indices left-to-right. */
data class LineGroup(
    val strokeIndices: List<Int>,
    val top: Double,
    val bottom: Double,
    val left: Double,
    val right: Double,
    /** True when a large vertical gap precedes this line (paragraph break). */
    val paragraphBreakBefore: Boolean = false,
) {
    val height: Double get() = max(1.0, bottom - top)
    val width: Double get() = max(1.0, right - left)
}

/**
 * Groups strokes into text lines by vertical overlap.
 *
 * Strokes are visited top-to-bottom (by centre). A stroke joins an existing
 * line when their vertical ranges overlap by at least 40% of the smaller
 * height, or when the stroke's centre falls inside the line's band expanded
 * by 25% — that keeps dots of i/j, accents and fraction bars with their
 * line. Otherwise it starts a new line. Lines come back top-to-bottom,
 * strokes within a line left-to-right. A gap larger than 1.8× the median
 * line height marks a paragraph break.
 */
object LineGrouping {

    fun group(boxes: List<StrokeBox>): List<LineGroup> {
        val usable = boxes.filter {
            it.left.isFinite() && it.top.isFinite() && it.right.isFinite() && it.bottom.isFinite()
        }
        if (usable.isEmpty()) return emptyList()

        // Tall strokes define lines first; small marks (i-dots, accents) are
        // assigned afterwards so a dot above the x-height cannot seed its
        // own line before the line it belongs to exists.
        val sortedHeights = usable.map { max(1.0, it.height) }.sorted()
        val medianStrokeHeight = sortedHeights[sortedHeights.size / 2]
        val (tall, small) = usable.partition { it.height >= 0.5 * medianStrokeHeight }

        val lines = mutableListOf<MutableList<StrokeBox>>()
        fun place(box: StrokeBox, createLine: Boolean) {
            val target = lines
                .filter { belongs(box, it) }
                .minByOrNull { line ->
                    val top = line.minOf { it.top }; val bottom = line.maxOf { it.bottom }
                    kotlin.math.abs((top + bottom) / 2.0 - box.centerY)
                }
            if (target != null) target += box
            else if (createLine) lines += mutableListOf(box)
            else lines += mutableListOf(box)
        }
        for (box in tall.sortedWith(compareBy({ it.centerY }, { it.left }))) place(box, true)
        for (box in small.sortedWith(compareBy({ it.centerY }, { it.left }))) place(box, false)

        val sorted = lines
            .map { line -> line.sortedBy { it.left } }
            .sortedBy { line -> line.minOf { it.top } }

        val heights = sorted.map { line ->
            max(1.0, line.maxOf { it.bottom } - line.minOf { it.top })
        }.sorted()
        val medianHeight = heights[heights.size / 2]

        var previousBottom: Double? = null
        return sorted.map { line ->
            val top = line.minOf { it.top }
            val bottom = line.maxOf { it.bottom }
            val gap = previousBottom?.let { top - it } ?: 0.0
            previousBottom = bottom
            LineGroup(
                strokeIndices = line.map { it.index },
                top = top,
                bottom = bottom,
                left = line.minOf { it.left },
                right = line.maxOf { it.right },
                paragraphBreakBefore = gap > 1.8 * medianHeight,
            )
        }
    }

    private fun belongs(box: StrokeBox, line: List<StrokeBox>): Boolean {
        val top = line.minOf { it.top }
        val bottom = line.maxOf { it.bottom }
        val lineHeight = max(1.0, bottom - top)
        val overlap = min(box.bottom, bottom) - max(box.top, top)
        if (overlap >= 0.4 * min(max(1.0, box.height), lineHeight)) return true
        val pad = 0.25 * lineHeight
        return box.centerY in (top - pad)..(bottom + pad) && box.height <= 1.6 * lineHeight
    }
}
