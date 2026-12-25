package com.example.mathboard.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mathboard.R
import com.example.mathboard.canvas.ViewState
import com.example.mathboard.export.BoardDocument
import com.example.mathboard.export.BoardInfo
import com.example.mathboard.export.BoardStore
import com.example.mathboard.tools.ToolSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * App-wide state: the list of boards, the open board (if any), the toolbar selection, and
 * saving.
 *
 * All disk access runs on ONE background thread. Because that thread is FIFO, operations
 * happen in the order they were requested: a board is never loaded before an earlier save of
 * it has finished, and the list refresh after closing a board sees the save it follows.
 *
 * Saving: edits schedule a save after a short pause ([SAVE_DEBOUNCE_MS]) so a burst of
 * strokes is one write. [flush] saves immediately and is called when the app goes to the
 * background and when a board is closed. Nothing is lost if the process is killed while the
 * app is in the background.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val store = BoardStore(File(application.filesDir, "boards"))

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mathboard-io").apply { isDaemon = true }
    }
    private val ioDispatcher = executor.asCoroutineDispatcher()

    /** The toolbar selection; shared by every board. */
    val toolSettings = ToolSettings()

    /** Image export (save to gallery / share). */
    val exporter = ExportController(application, viewModelScope)

    /** Boards for the list screen, most recently edited first. */
    var boards by mutableStateOf<List<BoardInfo>>(emptyList())
        private set

    /** The open board, or null when the list is showing. */
    var session by mutableStateOf<BoardSession?>(null)
        private set

    /** A one-off message to show (shown once, then cleared by [dismissMessage]). */
    var message by mutableStateOf<String?>(null)
        private set

    /** True if the last save failed; the board screen shows a warning. */
    var saveFailed by mutableStateOf(false)
        private set

    private var opening = false
    private var saveJob: Job? = null

    /**
     * Bumped every time a session starts. Async save results carry the
     * generation they belong to, so a slow save of a board the user has
     * already closed cannot mark the *next* board as unsaved (or saved).
     */
    private var sessionGeneration = 0

    // What was last handed to the writer, to skip saves when nothing changed.
    private var savedRevision = 0
    private var savedView = ViewState.Identity

    init {
        refreshBoards()
    }

    // ------------------------------------------------------------------ list actions

    fun createBoard() {
        if (session != null || opening) return
        val now = System.currentTimeMillis()
        val doc = BoardDocument(
            id = UUID.randomUUID().toString(),
            name = string(R.string.default_board_name, nextBoardNumber()),
            createdAt = now,
            modifiedAt = now,
            view = ViewState.Identity,
            strokes = emptyList(),
        )
        startSession(doc)
        persist(doc) // write the empty board now so it appears in the list
    }

    /** Smallest positive N whose "Board N" is not already taken (deletions leave gaps). */
    private fun nextBoardNumber(): Int {
        val taken = boards.mapTo(HashSet()) { it.name }
        var n = 1
        while (string(R.string.default_board_name, n) in taken) n++
        return n
    }

    fun openBoard(id: String) {
        if (session != null || opening) return
        opening = true
        viewModelScope.launch {
            try {
                startSession(withContext(ioDispatcher) { store.load(id) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not open board $id", e)
                message = string(R.string.error_open_board)
            } finally {
                opening = false
            }
        }
    }

    fun deleteBoard(id: String) {
        if (session?.id == id || opening) return
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    store.delete(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not delete board $id", e)
                    false
                }
            }
            if (!ok) message = string(R.string.error_delete)
            refreshBoards()
        }
    }

    fun renameBoard(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    store.save(store.load(id).copy(name = trimmed))
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Could not rename board $id", e)
                    false
                }
            }
            if (!ok) message = string(R.string.error_rename)
            refreshBoards()
        }
    }

    fun dismissMessage() {
        message = null
    }

    // ------------------------------------------------------------- open-board actions

    /** Saves and returns to the list. */
    fun closeBoard() {
        flush()
        session = null
        refreshBoards() // queued after the save on the same thread, so it sees it
    }

    /** Saves right now if anything changed. Call when the app goes to the background. */
    fun flush() {
        saveJob?.cancel()
        saveJob = null
        saveNow()
    }

    private fun startSession(doc: BoardDocument) {
        sessionGeneration++
        savedRevision = 0
        savedView = doc.view
        saveFailed = false
        session = BoardSession(doc, onEdited = ::scheduleSave)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            saveNow()
        }
    }

    private fun saveNow() {
        val current = session ?: return
        val view = current.viewport.snapshot()
        if (current.revision == savedRevision && view == savedView) return
        val doc = current.toDocument() // snapshot on the main thread; strokes are immutable
        savedRevision = current.revision
        savedView = doc.view
        persist(doc)
    }

    private fun persist(doc: BoardDocument) {
        val generation = sessionGeneration
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) {
                try {
                    store.save(doc)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Save failed", e)
                    false
                }
            }
            // Only the still-open board's result may touch its save state.
            // A failure for a board already closed is still worth reporting.
            if (generation != sessionGeneration) {
                if (!ok) message = string(R.string.save_failed)
                return@launch
            }
            saveFailed = !ok
            if (!ok) savedRevision = -1 // forces a retry on the next flush
        }
    }

    private fun refreshBoards() {
        viewModelScope.launch {
            boards = withContext(ioDispatcher) { store.list() }
        }
    }

    private fun string(resId: Int, vararg args: Any): String =
        getApplication<Application>().getString(resId, *args)

    override fun onCleared() {
        // Lets already-queued saves finish, then stops the thread.
        executor.shutdown()
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val SAVE_DEBOUNCE_MS = 800L
    }
}
