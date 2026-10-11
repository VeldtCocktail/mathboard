package com.example.mathboard.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.mathboard.ui.theme.MathBoardTheme

/** Single activity; all screens are composables. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // the board should use the whole screen
        setContent {
            MathBoardTheme {
                BoardScreen()
            }
        }
    }
}
