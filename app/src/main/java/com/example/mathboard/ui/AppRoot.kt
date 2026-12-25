package com.example.mathboard.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import com.example.mathboard.R
import com.example.mathboard.export.ExportFiles

/**
 * Root of the UI. There are only two screens, so instead of a navigation library this just
 * shows the open board if there is one and the board list otherwise. Back from a board
 * saves it and returns to the list.
 *
 * Export results (a toast, or the share sheet) are handled here rather than in the board
 * screen, so they still show up if you leave the board while an export is running.
 */
@Composable
fun AppRoot(viewModel: AppViewModel) {
    val session = viewModel.session
    val exporter = viewModel.exporter
    val context = LocalContext.current

    val exportMessage = exporter.message
    LaunchedEffect(exportMessage) {
        if (exportMessage != null) {
            Toast.makeText(context, exportMessage, Toast.LENGTH_LONG).show()
            exporter.consumeMessage()
        }
    }

    val shareRequest = exporter.shareRequest
    LaunchedEffect(shareRequest) {
        if (shareRequest != null) {
            try {
                context.startActivity(
                    ExportFiles.shareIntent(context, shareRequest.uri, shareRequest.format),
                )
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, R.string.export_no_share_target, Toast.LENGTH_LONG).show()
            }
            exporter.consumeShare()
        }
    }

    BackHandler(enabled = session != null) { viewModel.closeBoard() }

    if (session == null) {
        BoardListScreen(viewModel)
    } else {
        // key(): a different board gets a fresh canvas (live stroke, eraser) state.
        key(session.id) {
            BoardScreen(
                session = session,
                settings = viewModel.toolSettings,
                exporter = exporter,
                saveFailed = viewModel.saveFailed,
                onBack = viewModel::closeBoard,
            )
        }
    }
}
