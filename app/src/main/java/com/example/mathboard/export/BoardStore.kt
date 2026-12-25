package com.example.mathboard.export

import android.util.Log
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Plain-file storage: one `<id>.json` per board inside [directory].
 *
 * Blocking I/O; call from a background thread. Saves are atomic (write a temp file, flush it
 * to disk, then rename over the old one), so a crash or kill mid-save leaves the previous
 * version intact instead of a half-written file.
 */
class BoardStore(private val directory: File) {

    init {
        directory.mkdirs()
    }

    /** Summaries of all readable boards, most recently edited first. Unreadable files are skipped. */
    fun list(): List<BoardInfo> {
        val files = directory.listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty()
        return files.mapNotNull { file ->
            try {
                file.bufferedReader().use { it.readLine() }?.let(BoardJson::decodeInfo)
            } catch (e: Exception) {
                Log.w(TAG, "Skipping unreadable board file ${file.name}", e)
                null
            }
        }.sortedByDescending { it.modifiedAt }
    }

    /** @throws BoardFormatException or java.io.IOException if it can't be read. */
    fun load(id: String): BoardDocument = BoardJson.decode(fileFor(id).readText(Charsets.UTF_8))

    /** Atomically writes [doc]. Synchronized so two saves of the same board can't interleave. */
    @Synchronized
    fun save(doc: BoardDocument) {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Cannot create board directory ${directory.name}")
        }
        val target = fileFor(doc.id)
        val temp = File(directory, "${doc.id}.json.tmp")
        try {
            FileOutputStream(temp).use { stream ->
                val writer = BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8))
                BoardJson.write(doc, writer)
                writer.flush()
                stream.fd.sync() // make sure the bytes are on disk before we rename
            }
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                // Some filesystems cannot rename atomically; a plain replace
                // is still far better than failing every save.
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            // No-op after a successful move; removes the partial file after a failure.
            temp.delete()
        }
    }

    /** @return true if the board file is gone afterwards. */
    fun delete(id: String): Boolean {
        File(directory, "$id.json.tmp").delete()
        val file = fileFor(id)
        return !file.exists() || file.delete()
    }

    /** Ids are UUIDs we generate, but never trust a string that becomes a file name. */
    private fun fileFor(id: String): File {
        require(ID_PATTERN.matches(id)) { "Invalid board id" }
        return File(directory, "$id.json")
    }

    private companion object {
        const val TAG = "BoardStore"
        val ID_PATTERN = Regex("[A-Za-z0-9-]+")
    }
}
