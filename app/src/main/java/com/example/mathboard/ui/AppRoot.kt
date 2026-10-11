package com.example.mathboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key

/**
 * Root of the UI. There are only two screens, so instead of a navigation library this just
 * shows the open board if there is one and the board list otherwise. Back from a board
 * saves it and returns to the list.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    val session = viewModel.session

    BackHandler(enabled = session != null) { viewModel.closeBoard() }

    if (session == null) {
        BoardListScreen(viewModel)
    } else {
        // key(): a different board gets a fresh canvas (live stroke, eraser) state.
        key(session.id) {
            BoardScreen(
                session = session,
                settings = viewModel.toolSettings,
                saveFailed = viewModel.saveFailed,
                onBack = viewModel::closeBoard,
            )
        }
    }
}
