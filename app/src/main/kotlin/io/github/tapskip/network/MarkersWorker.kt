package io.github.tapskip.network

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.tapskip.core.markers.RemoteMarkers
import io.github.tapskip.core.markers.RemoteMarkersResult
import io.github.tapskip.service.MarkersStorage
import io.github.tapskip.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Downloads the marker file from the TapSkip repository once a day (F6).
 *
 * A failed check is not retried before the next day: TapSkip promises to connect at most once a
 * day, and the markers in use keep working.
 */
internal class MarkersWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        // The setting may have been turned off just before the work started.
        if (!settings.networkEnabled.first()) return Result.success()
        val storage = MarkersStorage(applicationContext)
        try {
            settings.setMarkersCheckedAt(System.currentTimeMillis())
            // Without the file, a "not modified" answer would leave TapSkip with nothing.
            val etag = if (storage.exists()) settings.markersEtag() else null
            val result = withContext(Dispatchers.IO) { download(etag) }
            if (result is RemoteMarkersResult.Updated) {
                withContext(Dispatchers.IO) { storage.replace(result.bytes) }
                // After the file: if this write fails, the file is only downloaded once more.
                settings.setMarkersEtag(result.etag)
            }
        } catch (e: IOException) {
            // No connection or a failed write: the previous file stays until the next check.
        }
        return Result.success()
    }

    private fun download(etag: String?): RemoteMarkersResult {
        val headers =
            buildMap {
                // The default value names the phone model and the Android version.
                put("User-Agent", "TapSkip")
                if (etag != null) put("If-None-Match", etag)
            }
        return GitHubConnection.get(MARKERS_URL, headers) { connection ->
            RemoteMarkers.read(
                status = connection.responseCode,
                etag = connection.getHeaderField("ETag"),
                body = connection::getInputStream,
            )
        }
    }

    private companion object {
        const val MARKERS_URL =
            "https://raw.githubusercontent.com/TapSkip/tapskip/main/markers/markers.json"
    }
}
