package com.example.mathboard.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException

/**
 * Getting a PNG out of the app: into the device gallery ([saveToGallery]) or to another app
 * through the share sheet ([writeToCache] + [shareIntent]). Blocking I/O; call off the main thread.
 */
object ImageSaver {
    private const val GALLERY_FOLDER = "MathBoard"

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
     * Writes [bitmap] to the app's cache folder and returns a shareable `content://` Uri for it.
     * Delegates to [ExportFiles] so PNG, PDF and LaTeX share one cache/share implementation.
     */
    fun writeToCache(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val out = java.io.ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            throw IOException("PNG encoding failed")
        }
        return ExportFiles.writeToCache(context, out.toByteArray(), fileName, ExportFormat.Png)
    }

    /** A share-sheet chooser for the image at [uri]. */
    fun shareIntent(context: Context, uri: Uri): Intent =
        ExportFiles.shareIntent(context, uri, ExportFormat.Png)
}
