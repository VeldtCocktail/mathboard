package com.example.mathboard.export

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.mathboard.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Getting a PNG out of the app: into the device gallery ([saveToGallery]) or to another app
 * through the share sheet ([writeToCache] + [shareIntent]). Blocking I/O; call off the main thread.
 */
object ImageSaver {
    private const val GALLERY_FOLDER = "MathBoard"
    private const val CACHE_SUBDIR = "exports"
    private const val CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000

    /**
     * Saves [bitmap] as `<fileName>.png` in the gallery via MediaStore.
     *
     * Android 10+: goes in Pictures/MathBoard and needs no permission (the file is "pending"
     * until fully written so the gallery never shows a half-written image).
     * Android 8 and 9: needs the WRITE_EXTERNAL_STORAGE permission, granted by the caller, and
     * lands in the root of Pictures (MediaStore offers no folder choice there).
     *
     * @return the content Uri of the saved image.
     */
    fun saveToGallery(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val resolver = context.contentResolver
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (modern) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$GALLERY_FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val collection = if (modern) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore refused the new image")
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("Could not open the new image")
            stream.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IOException("PNG encoding failed")
                }
            }
            if (modern) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null) // don't leave an empty/broken entry in the gallery
            throw e
        }
        return uri
    }

    /**
     * Writes [bitmap] to the app's cache folder and returns a shareable `content://` Uri for it
     * (through [FileProvider], see AndroidManifest.xml and res/xml/file_paths.xml). Exports older
     * than a day are deleted, so the cache doesn't grow forever.
     */
    fun writeToCache(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - CACHE_MAX_AGE_MS
        dir.listFiles()?.forEach { if (it.isFile && it.lastModified() < cutoff) it.delete() }

        // fileName comes from ExportNames.sanitize, but never trust a string that
        // becomes a path: strip any directory part before joining.
        val base = File(fileName).name.ifEmpty { "MathBoard" }
        var file = File(dir, "$base.png")
        var suffix = 1
        while (file.exists()) {
            // Two shares in the same second must not overwrite the file a
            // previous share sheet may still be reading.
            file = File(dir, "$base-${suffix++}.png")
        }
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IOException("PNG encoding failed")
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** A share-sheet chooser for the image at [uri]. */
    fun shareIntent(context: Context, uri: Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            // Lets the receiving app read our private file; clipData makes the grant reach
            // the app the user picks in the chooser on every Android version.
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.export_chooser_title))
    }
}
