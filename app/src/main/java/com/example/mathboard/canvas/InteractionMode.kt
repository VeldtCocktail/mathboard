package com.example.mathboard.canvas

/**
 * What single-pointer "finger" touches do. Capacitive pens (the kind with a rubber ball
 * tip) are reported by Android as fingers, so the user chooses explicitly.
 */
enum class InteractionMode {
    /** Finger / ball-tip pen draws. Only one pointer draws at a time; extra touches are ignored. */
    Draw,

    /** One finger pans; two or more fingers pan and pinch-zoom. */
    Navigate,
}
