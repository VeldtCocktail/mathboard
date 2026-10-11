package com.example.mathboard.export

import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.ViewState

/**
 * Everything saved for one board: its metadata, where the camera was, and every stroke.
 * This is the unit that gets written to / read from a JSON file.
 *
 * @param modifiedAt Time of the last *edit* (not of the last view change), epoch millis.
 */
data class BoardDocument(
    val id: String,
    val name: String,
    val createdAt: Long,
    val modifiedAt: Long,
    val view: ViewState,
    val strokes: List<Stroke>,
)

/** The lightweight summary shown in the board list; cheap to read without loading strokes. */
data class BoardInfo(
    val id: String,
    val name: String,
    val createdAt: Long,
    val modifiedAt: Long,
    val strokeCount: Int,
)
