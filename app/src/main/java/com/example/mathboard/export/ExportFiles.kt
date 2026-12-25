package com.example.mathboard.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import com.example.mathboard.R
import java.io.File
import java.io.IOException

/**
 * Getting an exported document (PDF / LaTeX, and the PNG share path) out of
 * the app: saved to Downloads ([saveToDownloads]) or handed to another app
 * through the share sheet ([writeToCache] + [shareIntent]).
 *
 * This mirrors [ImageSaver]'s gallery flow: MediaStore on Android 10+ (no
 * permission needed), a direct file write on Android 8–9 (the caller asks
 * for WRITE_EXTERNAL_STORAGE first), and a FileProvider cache file for
 * sharing. Blocking I/O; call off the main thread.
 */
object ExportFiles {
    private const val DOWNLOADS_FOLDER = "MathBoard"
    private const val CACHE_SUBDIR = "exports"
    private const val CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000

    /**
     * Saves [bytes] as `<fileName>.<ext>` in Downloads/MathBoard.
     *
     * Android 10+: via the MediaStore Downloads collection, no permission,
     * "pending" until fully written so nothing sees a half-written file.
     * Android 8 and 9: a plain file in the public Downloads folder; needs
     * the WRITE_EXTERNAL_STORAGE permission, granted by the caller.
     *
     * @return the Uri of the saved file.
     */
    fun saveToDownloads(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        format: ExportFormat,
    ): Uri {
        val displayName = "${safeBaseName(fileName)}.${format.extension}"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToDownloadsMediaStore(context, bytes, displayName, format)
        } else {
            saveToDownloadsLegacy(bytes, displayName)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToDownloadsMediaStore(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        format: ExportFormat,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_FOLDER",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore refused the new file")
        try {
            val stream = resolver.openOutputStream(uri)
                ?: throw IOException("Could not open the new file")
            stream.use { it.write(bytes) }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // don't leave an empty/broken entry behind
            throw e
        }
        return uri
    }

    @Suppress("DEPRECATION") // Only called on Android 8-9, where this is the way.
    private fun saveToDownloadsLegacy(bytes: ByteArray, displayName: String): Uri {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            DOWNLOADS_FOLDER,
        )
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Could not create the Downloads folder")
        }
        val file = uniquified(dir, displayName)
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    /**
     * Writes [bytes] to the app's cache folder and returns a shareable
     * `content://` Uri for it (through [FileProvider], see AndroidManifest.xml
     * and res/xml/file_paths.xml). Exports older than a day are deleted, so
     * the cache doesn't grow forever.
     */
    fun writeToCache(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        format: ExportFormat,
    ): Uri {
        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - CACHE_MAX_AGE_MS
        dir.listFiles()?.forEach { if (it.isFile && it.lastModified() < cutoff) it.delete() }

        val file = uniquified(dir, "${safeBaseName(fileName)}.${format.extension}")
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** A share-sheet chooser for the file at [uri], typed by [format]. */
    fun shareIntent(context: Context, uri: Uri, format: ExportFormat): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            // Lets the receiving app read our private file; clipData makes the grant reach
            // the app the user picks in the chooser on every Android version.
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.export_chooser_title))
    }

    /**
     * fileName comes from ExportNames.sanitize, but never trust a string that
     * becomes a path: strip any directory part before joining.
     */
    private fun safeBaseName(fileName: String): String =
        File(fileName).name.ifEmpty { "MathBoard" }

    /** [displayName] in [dir], with a `-1`, `-2`, … suffix if taken, so two
     *  exports in the same second never overwrite each other (or a file a
     *  previous share sheet may still be reading). */
    private fun uniquified(dir: File, displayName: String): File {
        var file = File(dir, displayName)
        if (!file.exists()) return file
        val dot = displayName.lastIndexOf('.')
        val base = if (dot > 0) displayName.substring(0, dot) else displayName
        val extension = if (dot > 0) displayName.substring(dot) else ""
        var suffix = 1
        while (file.exists()) {
            file = File(dir, "$base-${suffix++}$extension")
        }
        return file
    }
}
