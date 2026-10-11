package com.example.mathboard.tools

/** The preset pen colors (packed ARGB). A user-chosen custom color lives in [ToolSettings]. */
object PenPalette {
    val BLACK: Int = 0xFF000000.toInt()
    val BLUE: Int = 0xFF1976D2.toInt()
    val RED: Int = 0xFFD32F2F.toInt()
    val GREEN: Int = 0xFF388E3C.toInt()

    /** Initial custom color (purple) so the custom swatch isn't empty on first launch. */
    val DEFAULT_CUSTOM: Int = 0xFF8E24AA.toInt()

    val presets: List<Int> = listOf(BLACK, BLUE, RED, GREEN)
}
