package com.example.mathboard.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.mathboard.R
import com.example.mathboard.canvas.Stroke
import com.example.mathboard.export.BoardImageRenderer
import com.example.mathboard.export.ExportNames
import com.example.mathboard.export.ImageBackground
import com.example.mathboard.export.ImageSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Runs image exports in the background and reports the outcome through observable state.
 *
 * Owned by [AppViewModel], so an export keeps going if you leave the board and its result is
 * still reported. The strokes passed in are an immutable snapshot taken when you tap the
 * button, so drawing while it renders can't affect the image.
 *
 * Rendering runs on [Dispatchers.Default] and file/MediaStore work on [Dispatchers.IO];
 * state is only ever written on the main thread.
 */
class ExportController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    /** True while an export is running. A second export can't start until it finishes. */
    var busy by mutableStateOf(false)
        private set

    /** Text for a one-off message (success or failure), cleared by [consumeMessage]. */
    var message by mutableStateOf<String?>(null)
        private set

    /** A finished image waiting to be handed to the share sheet; cleared by [consumeShare]. */
    var shareUri by mutableStateOf<Uri?>(null)
        private set

    /** Renders the board and saves it to the gallery. */
    fun saveToGallery(strokes: List<Stroke>, boardName: String, background: ImageBackground) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bitmap = render(strokes, background)
            try {
                withContext(Dispatchers.IO) { ImageSaver.saveToGallery(context, bitmap, name) }
            } finally {
                bitmap.recycle()
            }
            message = context.getString(R.string.export_saved)
        }
    }

    /** Renders the board, writes it to the cache and asks the UI to open the share sheet. */
    fun share(strokes: List<Stroke>, boardName: String, background: ImageBackground) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bitmap = render(strokes, background)
            val uri = try {
                withContext(Dispatchers.IO) { ImageSaver.writeToCache(context, bitmap, name) }
            } finally {
                bitmap.recycle()
            }
            shareUri = uri
        }
    }

    fun consumeMessage() {
        message = null
    }

    fun consumeShare() {
        shareUri = null
    }

    private suspend fun render(strokes: List<Stroke>, background: ImageBackground) =
        withContext(Dispatchers.Default) { BoardImageRenderer.render(strokes, background) }

    private fun launchExport(block: suspend () -> Unit) {
        if (busy) {
            message = context.getString(R.string.export_in_progress)
            return
        }
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "Export ran out of memory", e)
                message = context.getString(R.string.export_too_large)
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                message = context.getString(R.string.export_failed)
            } finally {
                busy = false
            }
        }
    }

    private companion object {
        const val TAG = "ExportController"
    }
}
