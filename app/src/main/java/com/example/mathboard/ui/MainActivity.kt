package com.example.mathboard.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.mathboard.ui.theme.MathBoardTheme

/** Single activity; all screens are composables. */
class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // the board should use the whole screen
        setContent {
            MathBoardTheme {
                AppRoot(appViewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // The app may be killed at any time once it is in the background: save now.
        appViewModel.flush()
    }
}
