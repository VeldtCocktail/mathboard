package com.example.mathboard.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import com.example.mathboard.canvas.ArrowShape
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.example.mathboard.canvas.addArrow
import com.example.mathboard.canvas.addSmoothedStroke
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Background of an exported image. */
enum class ImageBackground {
    White,

    /** Keeps the alpha channel, so the PNG can be placed on any colour. */
    Transparent,
}

/**
 * Where and how big the exported image is: the world rectangle that is rendered (all strokes
 * plus a margin) and the factor that turns world units into pixels.
 *
 * @param left World x of the image's left edge.
 * @param top World y of the image's top edge.
 */
data class RenderPlan(
    val left: Float,
    val top: Float,
    val scale: Float,
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * Renders a board to a [Bitmap] covering the **full extent of its strokes**, not just what is
 * on screen, using the same stroke geometry as the on-screen canvas so the two look identical.
 */
object BoardImageRenderer {
    /** Empty space around the content, in world units (before scaling). */
    const val MARGIN = 24f

    /** Small boards are enlarged until their longer side is at least this many pixels. */
    const val MIN_LONG_SIDE_PX = 1024f

    /** Huge boards are shrunk so the longer side is at most this many pixels... */
    const val MAX_LONG_SIDE_PX = 8192f

    /** ...and the whole image has at most this many pixels (16 MP = 64 MB as ARGB_8888). */
    const val MAX_PIXELS = 16_000_000f

    /**
     * Works out the image rectangle and size for [strokes], or null if there are none.
     *
     * 1 world unit = 1 pixel is the natural size (what you saw at 100% zoom). Because strokes
     * are vectors, a small drawing is scaled up to [MIN_LONG_SIDE_PX] so it isn't a thumbnail,
     * and a huge one is scaled down to stay under [MAX_LONG_SIDE_PX] / [MAX_PIXELS] so the
     * bitmap fits in memory.
     */
    fun plan(strokes: List<Stroke>): RenderPlan? {
        if (strokes.isEmpty()) return null

        var left = Float.POSITIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (stroke in strokes) {
            // bounds already include half the line width (and the arrowhead for arrows).
            val box = stroke.bounds
            left = min(left, box.left)
            top = min(top, box.top)
            right = max(right, box.right)
            bottom = max(bottom, box.bottom)
        }
        left -= MARGIN
        top -= MARGIN
        right += MARGIN
        bottom += MARGIN

        val width = right - left
        val height = bottom - top
        // Extreme coordinates can overflow to Infinity here; there is no sane
        // bitmap for that, so report "nothing exportable" instead of a 1x1 plan.
        if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null
        val longSide = max(width, height)

        var scale = 1f
        if (longSide < MIN_LONG_SIDE_PX) scale = MIN_LONG_SIDE_PX / longSide
        if (longSide * scale > MAX_LONG_SIDE_PX) scale = MAX_LONG_SIDE_PX / longSide
        val pixels = width * height * scale * scale
        if (pixels > MAX_PIXELS) scale *= sqrt(MAX_PIXELS / pixels)

        return RenderPlan(
            left = left,
            top = top,
            scale = scale,
            widthPx = (width * scale).roundToInt().coerceAtLeast(1),
            heightPx = (height * scale).roundToInt().coerceAtLeast(1),
        )
    }

    /**
     * Draws all [strokes] into a new bitmap. Safe to call off the main thread; it builds its own
     * paths rather than using the strokes' cached ones (which belong to the UI thread).
     * The caller owns the result and should recycle it.
     *
     * @throws IllegalArgumentException if there are no strokes.
     * @throws OutOfMemoryError if the bitmap can't be allocated.
     */
    fun render(strokes: List<Stroke>, background: ImageBackground): Bitmap {
        val plan = requireNotNull(plan(strokes)) { "Nothing to export" }

        val bitmap = Bitmap.createBitmap(plan.widthPx, plan.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (background == ImageBackground.White) canvas.drawColor(Color.WHITE)

        // World -> pixels: shift the world so `left/top` is the origin, then scale.
        canvas.scale(plan.scale, plan.scale)
        canvas.translate(-plan.left, -plan.top)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path() // reused for every stroke
        for (stroke in strokes) {
            path.rewind()
            if (stroke.kind == StrokeKind.Arrow) {
                path.addArrow(ArrowShape.fromPoints(stroke.points), stroke.width)
            } else {
                path.addSmoothedStroke(stroke.points)
            }
            paint.color = stroke.colorArgb
            paint.strokeWidth = stroke.width
            canvas.drawPath(path.asAndroidPath(), paint)
        }
        return bitmap
    }
}
