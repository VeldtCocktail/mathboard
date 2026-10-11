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
            .take(MAX_BASE_LENGTH)
            .trim('_', '.')
        return cleaned.ifEmpty { FALLBACK }
    }

    /** "<board name>-<yyyyMMdd-HHmmss>" (no extension), so repeated exports never collide. */
    fun fileName(boardName: String, timeMillis: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timeMillis))
        return "${sanitize(boardName)}-$stamp"
    }
}
