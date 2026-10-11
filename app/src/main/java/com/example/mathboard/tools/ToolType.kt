package com.example.mathboard.tools

/** The drawing tools available in the toolbar. */
enum class ToolType {
    /** Freehand ink. */
    Pen,

    /** Stroke eraser: removes whole strokes that the eraser touches. */
    Eraser,

    /** Drag from a start point to an end point; draws a line with an arrowhead. */
    Arrow,
}
