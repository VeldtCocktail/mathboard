package com.example.mathboard.export

import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.example.mathboard.canvas.StrokePoint
import com.example.mathboard.canvas.ViewState
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The file isn't a MathBoard board, is corrupt, or was written by a newer app version. */
class BoardFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reads and writes the board JSON format (see docs/FILE_FORMAT.md).
 *
 * The whole file is one valid JSON object, but it is laid out so that **all metadata sits on
 * the first line** and the (potentially large) stroke array starts on the second. The board
 * list therefore reads just one line per file ([decodeInfo]) instead of parsing every stroke.
 *
 * Points are stored as a flat array `[x, y, dt, pressure, x, y, ...]` and rounded (0.01
 * world units, 0.001 pressure), which keeps files several times smaller than one object per
 * point. `dt` is milliseconds since the stroke's `t0`.
 *
 * Uses `org.json`, which ships with Android, so there is no extra dependency.
 */
object BoardJson {
    const val FORMAT = "mathboard"
    const val VERSION = 1

    private const val STRIDE = 4

    /** Writes [doc] to [out]. Streams stroke by stroke so big boards don't need a second giant string. */
    fun write(doc: BoardDocument, out: Appendable) {
        // --- first line: metadata, ends with a comma and a newline
        out.append("{\"format\":").append(JSONObject.quote(FORMAT))
        out.append(",\"version\":").append(VERSION.toString())
        out.append(",\"id\":").append(JSONObject.quote(doc.id))
        out.append(",\"name\":").append(JSONObject.quote(doc.name))
        out.append(",\"createdAt\":").append(doc.createdAt.toString())
        out.append(",\"modifiedAt\":").append(doc.modifiedAt.toString())
        out.append(",\"view\":[")
            .append(number(doc.view.scale)).append(',')
            .append(number(doc.view.translateX)).append(',')
            .append(number(doc.view.translateY)).append(']')
        out.append(",\"strokeCount\":").append(doc.strokes.size.toString())
        out.append(",\n")

        // --- the rest: strokes, one per line
        out.append("\"strokes\":[")
        for ((i, stroke) in doc.strokes.withIndex()) {
            if (i > 0) out.append(',')
            out.append('\n').append(strokeToJson(stroke).toString())
        }
        out.append("\n]}\n")
    }

    fun encode(doc: BoardDocument): String = StringBuilder().also { write(doc, it) }.toString()

    /** Parses a whole board file. @throws BoardFormatException if it can't be read. */
    fun decode(text: String): BoardDocument {
        try {
            val root = JSONObject(text)
            checkHeader(root)
            val array = root.getJSONArray("strokes")
            val strokes = ArrayList<Stroke>(array.length())
            val seenIds = HashSet<String>()
            for (i in 0 until array.length()) {
                // Duplicate ids would make erase/undo remove several strokes at once,
                // so keep only the first stroke with each id.
                val stroke = strokeFromJson(array.optJSONObject(i)) ?: continue
                if (seenIds.add(stroke.id)) strokes.add(stroke)
            }
            return BoardDocument(
                id = root.getString("id"),
                name = root.getString("name"),
                createdAt = root.getLong("createdAt"),
                modifiedAt = root.getLong("modifiedAt"),
                view = viewFrom(root),
                strokes = strokes,
            )
        } catch (e: JSONException) {
            throw BoardFormatException("Unreadable board file", e)
        }
    }

    /**
     * Parses only the metadata, given the file's **first line**. The first line is an unfinished
     * JSON object (it ends with a comma), so it is closed before parsing.
     */
    fun decodeInfo(firstLine: String): BoardInfo {
        try {
            val root = JSONObject(firstLine.trimEnd().removeSuffix(",") + "}")
            checkHeader(root)
            return BoardInfo(
                id = root.getString("id"),
                name = root.getString("name"),
                createdAt = root.getLong("createdAt"),
                modifiedAt = root.getLong("modifiedAt"),
                strokeCount = root.optInt("strokeCount", 0).coerceAtLeast(0),
            )
        } catch (e: JSONException) {
            throw BoardFormatException("Unreadable board header", e)
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun checkHeader(root: JSONObject) {
        if (root.optString("format") != FORMAT) throw BoardFormatException("Not a MathBoard file")
        val version = root.optInt("version", 0)
        if (version < 1 || version > VERSION) {
            throw BoardFormatException("Unsupported board version $version")
        }
    }

    private fun viewFrom(root: JSONObject): ViewState {
        val v = root.optJSONArray("view") ?: return ViewState.Identity
        if (v.length() < 3) return ViewState.Identity
        val view = ViewState(v.getDouble(0).toFloat(), v.getDouble(1).toFloat(), v.getDouble(2).toFloat())
        val finite = view.scale.isFinite() && view.translateX.isFinite() && view.translateY.isFinite()
        return if (finite) view else ViewState.Identity
    }

    private fun strokeToJson(stroke: Stroke): JSONObject {
        val t0 = stroke.points.first().timestamp
        val pts = JSONArray()
        for (p in stroke.points) {
            pts.put(round(p.x, 100))
            pts.put(round(p.y, 100))
            pts.put(p.timestamp - t0)
            pts.put(round(p.pressure, 1000))
        }
        return JSONObject()
            .put("id", stroke.id)
            .put("kind", kindName(stroke.kind))
            .put("color", stroke.colorArgb)
            .put("width", round(stroke.width, 1000))
            .put("t0", t0)
            .put("pts", pts)
    }

    /** Returns null for strokes we can't understand, so one bad stroke doesn't lose the board. */
    private fun strokeFromJson(json: JSONObject?): Stroke? {
        if (json == null) return null
        // Everything is inside the try: a stroke missing "t0"/"pts"/"color" (or with
        // non-finite numbers, which Stroke rejects) is skipped, not fatal to the board.
        return try {
            strokeFromJsonChecked(json)
        } catch (e: JSONException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun strokeFromJsonChecked(json: JSONObject): Stroke? {
        val kind = kindFromName(json.optString("kind")) ?: return null
        val id = json.getString("id")
        if (id.isBlank()) return null
        val t0 = json.getLong("t0")
        val pts = json.getJSONArray("pts")
        val points = ArrayList<StrokePoint>(pts.length() / STRIDE)
        var i = 0
        while (i + STRIDE <= pts.length()) {
            points.add(
                StrokePoint(
                    x = pts.getDouble(i).toFloat(),
                    y = pts.getDouble(i + 1).toFloat(),
                    timestamp = t0 + pts.getLong(i + 2),
                    pressure = pts.getDouble(i + 3).toFloat(),
                ),
            )
            i += STRIDE
        }
        return Stroke(
            points = points,
            colorArgb = json.getInt("color"),
            width = json.getDouble("width").toFloat(),
            id = id,
            kind = kind,
        )
    }

    private fun kindName(kind: StrokeKind) = when (kind) {
        StrokeKind.Freehand -> "freehand"
        StrokeKind.Arrow -> "arrow"
    }

    private fun kindFromName(name: String): StrokeKind? = when (name) {
        "freehand" -> StrokeKind.Freehand
        "arrow" -> StrokeKind.Arrow
        else -> null
    }

    private fun round(value: Float, factor: Int): Double =
        Math.round(value.toDouble() * factor).toDouble() / factor

    /** Float -> JSON number text; JSON has no NaN or Infinity. */
    private fun number(value: Float): String = if (value.isFinite()) value.toString() else "0"
}
