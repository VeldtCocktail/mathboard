package com.example.mathboard.export

/**
 * A format a board can be exported as. Pure Kotlin (no Android types) so the
 * extension/MIME mapping is unit-testable and shared by the dialog, the
 * controller and the file saver.
 */
enum class ExportFormat(val extension: String, val mimeType: String) {
    Png("png", "image/png"),
    Pdf("pdf", "application/pdf"),

    /** LaTeX source. `text/x-tex` is the type TeX editors register for. */
    Tex("tex", "text/x-tex"),
}
