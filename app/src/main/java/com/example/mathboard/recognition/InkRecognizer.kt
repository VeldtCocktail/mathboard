package com.example.mathboard.recognition

import com.example.mathboard.canvas.Stroke
import com.example.mathboard.canvas.StrokeKind
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Recognition languages offered in the export dialog. */
enum class RecognitionLanguage(val tag: String) {
    French("fr-FR"),
    English("en-US"),
}

/** The language model could not be obtained (offline, no space, …). */
class ModelUnavailableException(cause: Throwable?) :
    Exception("Recognition model unavailable", cause)

/**
 * On-device handwriting recognition via ML Kit Digital Ink Recognition.
 *
 * Flow: ensure the language model is downloaded (~20 MB per language,
 * needs network the first time; afterwards fully offline), group the
 * board's freehand strokes into lines ([LineGrouping]), recognise each
 * line separately with a writing area and the previous line as
 * pre-context, and join the results (blank line at paragraph breaks).
 *
 * Arrow strokes are shapes, not handwriting, so they are skipped.
 * Coordinates are normalised per line; timestamps are made strictly
 * increasing (synthetic when the stored ones are unusable).
 */
object InkRecognizer {

    suspend fun recognize(
        strokes: List<Stroke>,
        language: RecognitionLanguage,
        onDownloadingModel: () -> Unit = {},
    ): String {
        val freehand = strokes.filter { it.kind == StrokeKind.Freehand && it.points.isNotEmpty() }
        if (freehand.isEmpty()) return ""

        val model = modelFor(language)
        ensureDownloaded(model, onDownloadingModel)

        val boxes = freehand.mapIndexed { i, s ->
            StrokeBox(
                index = i,
                left = s.bounds.left.toDouble(), top = s.bounds.top.toDouble(),
                right = s.bounds.right.toDouble(), bottom = s.bounds.bottom.toDouble(),
            )
        }
        val lines = LineGrouping.group(boxes)
        val recognizer = DigitalInkRecognition.getClient(
            DigitalInkRecognizerOptions.builder(model).build(),
        )
        try {
            val out = StringBuilder()
            var preContext = ""
            for (line in lines) {
                val ink = inkFor(line, freehand)
                val context = RecognitionContext.builder()
                    .setPreContext(preContext.takeLast(20))
                    .setWritingArea(
                        WritingArea(line.width.toFloat().coerceAtLeast(1f),
                            line.height.toFloat().coerceAtLeast(1f)),
                    )
                    .build()
                val result = try {
                    recognizer.recognize(ink, context).awaitTask()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw ModelUnavailableException(e)
                }
                val text = result.candidates.firstOrNull()?.text?.trim().orEmpty()
                if (line.paragraphBreakBefore && out.isNotEmpty()) out.append('\n')
                if (out.isNotEmpty() && !out.endsWith("\n")) out.append('\n')
                out.append(text)
                if (text.isNotEmpty()) preContext = text
            }
            return out.toString().trim()
        } finally {
            recognizer.close()
        }
    }

    private fun modelFor(language: RecognitionLanguage): DigitalInkRecognitionModel {
        val identifier = try {
            DigitalInkRecognitionModelIdentifier.fromLanguageTag(language.tag)
        } catch (e: MlKitException) {
            throw ModelUnavailableException(e)
        } ?: throw ModelUnavailableException(null)
        return DigitalInkRecognitionModel.builder(identifier).build()
    }

    private suspend fun ensureDownloaded(
        model: DigitalInkRecognitionModel,
        onDownloadingModel: () -> Unit,
    ) {
        val manager = RemoteModelManager.getInstance()
        val downloaded = try {
            manager.isModelDownloaded(model).awaitTask()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ModelUnavailableException(e)
        }
        if (downloaded == true) return
        onDownloadingModel()
        try {
            manager.download(model, DownloadConditions.Builder().build()).awaitTask()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ModelUnavailableException(e)
        }
    }

    private fun inkFor(line: LineGroup, strokes: List<Stroke>): Ink {
        val builder = Ink.builder()
        var clock = 0L
        for (index in line.strokeIndices) {
            val stroke = strokes[index]
            val strokeBuilder = Ink.Stroke.builder()
            var lastT = Long.MIN_VALUE
            for (point in stroke.points) {
                // Stored timestamps are event times; keep relative gaps but
                // guarantee strictly increasing values ML Kit can use.
                val t = maxOf(point.timestamp, lastT + 1, clock)
                lastT = t
                strokeBuilder.addPoint(
                    Ink.Point.create(
                        (point.x - line.left).toFloat(),
                        (point.y - line.top).toFloat(),
                        t,
                    ),
                )
            }
            clock = lastT + 50
            builder.addStroke(strokeBuilder.build())
        }
        return builder.build()
    }
}

/** Awaits a Play-services [Task] without the extra coroutines-play-services dep. */
private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { value -> if (cont.isActive) cont.resume(value) }
    addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
    addOnCanceledListener { cont.cancel() }
}
