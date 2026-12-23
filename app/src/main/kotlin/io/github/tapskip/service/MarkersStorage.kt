package io.github.tapskip.service

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The downloaded copy of the marker file, in the private storage of the app.
 *
 * Reads and writes files: call it off the main thread.
 *
 * @param context Any context of the app.
 */
internal class MarkersStorage(
    context: Context,
) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    /** Whether a file was downloaded. */
    fun exists(): Boolean = file.exists()

    /** Opens the downloaded file; throws an `IOException` if there is none. */
    fun open(): InputStream = file.inputStream()

    /** When the file was downloaded, in ms since the epoch. */
    fun downloadedAtMs(): Long = file.lastModified()

    /** Replaces the file with [bytes] in one step, then tells the observers of [changes]. */
    fun replace(bytes: ByteArray) {
        val temporary = File(file.path + ".tmp")
        temporary.writeBytes(bytes)
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        mutableChanges.update { it + 1 }
    }

    companion object {
        /** Name of the marker file, in the assets and in the private storage. */
        const val FILE_NAME = "markers.json"

        // Shared by the whole process: the worker, the service and the screen all run in it.
        private val mutableChanges = MutableStateFlow(0)

        /** Changes each time a new file is stored; the current value is emitted at once. */
        val changes: StateFlow<Int> = mutableChanges.asStateFlow()
    }
}
