package com.example.mathboard.export

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** File naming for exported images. Pure Kotlin so it can be unit-tested. */
object ExportNames {
    private const val MAX_BASE_LENGTH = 60
    private const val FALLBACK = "MathBoard"

    /**
     * Makes [name] safe to use as a file name: letters and digits (any language) are kept,
     * `-` `_` `.` are kept, whitespace runs become `_`, everything else becomes `_`.
     * Falls back to "MathBoard" if nothing usable is left.
     */
    fun sanitize(name: String): String {
        val cleaned = buildString {
            for (c in name.trim()) {
                append(
                    when {
                        c.isLetterOrDigit() || c == '-' || c == '.' -> c
                        else -> '_' // includes whitespace and path separators
                    },
                )
            }
        }
            .replace(Regex("_+"), "_")
            .trim('_', '.')
            .let { truncateCodePoints(it, MAX_BASE_LENGTH) }
            .trim('_', '.')
        return cleaned.ifEmpty { FALLBACK }
    }

    /**
     * Cuts to at most [max] UTF-16 units without splitting a surrogate pair
     * (a lone surrogate makes an invalid file name on some filesystems).
     */
    private fun truncateCodePoints(s: String, max: Int): String {
        if (s.length <= max) return s
        var end = max
        if (end > 0 && s[end - 1].isHighSurrogate()) end--
        return s.substring(0, end)
    }

    /** "<board name>-<yyyyMMdd-HHmmss>" (no extension). Same-second exports share a name;
     *  the gallery renames duplicates and [com.example.mathboard.export.ImageSaver]
     *  uniquifies cache files, so nothing is silently overwritten. */
    fun fileName(boardName: String, timeMillis: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timeMillis))
        return "${sanitize(boardName)}-$stamp"
    }
}
