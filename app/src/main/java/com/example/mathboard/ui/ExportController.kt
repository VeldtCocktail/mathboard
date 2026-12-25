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
import com.example.mathboard.export.BoardPdfRenderer
import com.example.mathboard.export.ExportFiles
import com.example.mathboard.export.ExportFormat
import com.example.mathboard.export.ExportNames
import com.example.mathboard.export.ImageBackground
import com.example.mathboard.export.ImageSaver
import com.example.mathboard.export.LatexExport
import com.example.mathboard.export.LatexOptions
import com.example.mathboard.export.TextLatexExport
import com.example.mathboard.export.TextPdfRenderer
import com.example.mathboard.export.toExportStrokes
import com.example.mathboard.recognition.InkRecognizer
import com.example.mathboard.recognition.ModelUnavailableException
import com.example.mathboard.recognition.RecognitionLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** A finished export waiting to be handed to the share sheet. */
data class ShareRequest(val uri: Uri, val format: ExportFormat)

/**
 * Runs exports (PNG image, PDF document, LaTeX source) in the background and
 * reports the outcome through observable state.
 *
 * Owned by [AppViewModel], so an export keeps going if you leave the board and its result is
 * still reported. The strokes passed in are an immutable snapshot taken when you tap the
 * button, so drawing while it renders can't affect the result.
 *
 * Rendering/generation runs on [Dispatchers.Default] and file/MediaStore work on
 * [Dispatchers.IO]; state is only ever written on the main thread.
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

    /** A finished export waiting for the share sheet; cleared by [consumeShare]. */
    var shareRequest by mutableStateOf<ShareRequest?>(null)
        private set

    /** Renders the board as a PNG and saves it to the gallery. */
    fun saveToGallery(strokes: List<Stroke>, boardName: String, background: ImageBackground) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bitmap = renderImage(strokes, background)
            try {
                withContext(Dispatchers.IO) { ImageSaver.saveToGallery(context, bitmap, name) }
            } finally {
                bitmap.recycle()
            }
            message = context.getString(R.string.export_saved)
        }
    }

    /** Renders the board as a PNG, writes it to the cache and asks the UI to share it. */
    fun shareImage(strokes: List<Stroke>, boardName: String, background: ImageBackground) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bitmap = renderImage(strokes, background)
            val uri = try {
                withContext(Dispatchers.IO) { ImageSaver.writeToCache(context, bitmap, name) }
            } finally {
                bitmap.recycle()
            }
            shareRequest = ShareRequest(uri, ExportFormat.Png)
        }
    }

    /**
     * Generates a PDF or LaTeX document and saves it to Downloads/MathBoard.
     * [includeGrid] only applies to LaTeX.
     */
    fun saveDocument(
        strokes: List<Stroke>,
        boardName: String,
        format: ExportFormat,
        includeGrid: Boolean,
    ) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bytes = generateDocument(strokes, boardName, format, includeGrid)
            withContext(Dispatchers.IO) {
                ExportFiles.saveToDownloads(context, bytes, name, format)
            }
            message = context.getString(R.string.export_saved_downloads)
        }
    }

    /** Generates a PDF or LaTeX document, caches it and asks the UI to share it. */
    fun shareDocument(
        strokes: List<Stroke>,
        boardName: String,
        format: ExportFormat,
        includeGrid: Boolean,
    ) {
        launchExport {
            val name = ExportNames.fileName(boardName, System.currentTimeMillis())
            val bytes = generateDocument(strokes, boardName, format, includeGrid)
            val uri = withContext(Dispatchers.IO) {
                ExportFiles.writeToCache(context, bytes, name, format)
            }
            shareRequest = ShareRequest(uri, format)
        }
    }

    /** Recognised text awaiting correction in the preview dialog. */
    var textPreview by mutableStateOf<TextPreview?>(null)
        private set

    data class TextPreview(
        val text: String,
        val boardName: String,
        val kind: ExportKind,
        val language: RecognitionLanguage,
        val share: Boolean,
    )

    /** Recognises handwriting, then opens the preview/edit dialog. */
    fun startTextExport(
        strokes: List<Stroke>, boardName: String, choice: ExportChoice, share: Boolean,
    ) {
        if (busy) { message = context.getString(R.string.export_in_progress); return }
        busy = true
        scope.launch {
            try {
                val text = InkRecognizer.recognize(strokes, choice.language) {
                    message = context.getString(R.string.export_downloading_model)
                }
                if (text.isBlank()) {
                    message = context.getString(R.string.export_no_text)
                } else {
                    textPreview = TextPreview(text, boardName, choice.kind, choice.language, share)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ModelUnavailableException) {
                Log.e(TAG, "Recognition model unavailable", e)
                message = context.getString(R.string.export_model_unavailable)
            } catch (e: Exception) {
                Log.e(TAG, "Recognition failed", e)
                message = context.getString(R.string.export_failed)
            } finally {
                busy = false
            }
        }
    }

    /** Exports the (possibly corrected) preview text as PDF or LaTeX. */
    fun confirmTextExport(editedText: String) {
        val preview = textPreview ?: return
        textPreview = null
        launchExport {
            val name = ExportNames.fileName(preview.boardName, System.currentTimeMillis())
            val dateLabel = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())
            val bytes = withContext(Dispatchers.Default) {
                when (preview.kind) {
                    ExportKind.PdfText ->
                        TextPdfRenderer.render(preview.boardName, dateLabel, editedText)
                    ExportKind.TexText -> TextLatexExport.generate(
                        preview.boardName, dateLabel, editedText, preview.language.tag,
                    ).toByteArray(Charsets.UTF_8)
                    else -> throw IllegalArgumentException("Not a text export: ${preview.kind}")
                }
            }
            val format = preview.kind.format
            if (preview.share) {
                val uri = withContext(Dispatchers.IO) {
                    ExportFiles.writeToCache(context, bytes, name, format)
                }
                shareRequest = ShareRequest(uri, format)
            } else {
                withContext(Dispatchers.IO) {
                    ExportFiles.saveToDownloads(context, bytes, name, format)
                }
                message = context.getString(R.string.export_saved_downloads)
            }
        }
    }

    fun dismissTextPreview() { textPreview = null }

    fun consumeMessage() {
        message = null
    }

    fun consumeShare() {
        shareRequest = null
    }

    private suspend fun renderImage(strokes: List<Stroke>, background: ImageBackground) =
        withContext(Dispatchers.Default) { BoardImageRenderer.render(strokes, background) }

    private suspend fun generateDocument(
        strokes: List<Stroke>,
        boardName: String,
        format: ExportFormat,
        includeGrid: Boolean,
    ): ByteArray = withContext(Dispatchers.Default) {
        val dateLabel = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())
        when (format) {
            ExportFormat.Pdf -> BoardPdfRenderer.render(strokes, boardName, dateLabel)
            ExportFormat.Tex -> LatexExport.generate(
                strokes = strokes.toExportStrokes(),
                title = boardName,
                dateLabel = dateLabel,
                options = LatexOptions(includeGrid = includeGrid),
            ).toByteArray(Charsets.UTF_8)
            ExportFormat.Png ->
                throw IllegalArgumentException("PNG goes through saveToGallery/shareImage")
        }
    }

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
