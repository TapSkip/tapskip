package io.github.tapskip.network

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.tapskip.core.markers.RemoteMarkers
import io.github.tapskip.core.markers.RemoteMarkersResult
import io.github.tapskip.service.MarkersStorage
import io.github.tapskip.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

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
        val connection = URL(MARKERS_URL).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.instanceFollowRedirects = false
            // The default value names the phone model and the Android version.
            connection.setRequestProperty("User-Agent", "TapSkip")
            if (etag != null) connection.setRequestProperty("If-None-Match", etag)
            return RemoteMarkers.read(
                status = connection.responseCode,
                etag = connection.getHeaderField("ETag"),
                body = connection::getInputStream,
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val MARKERS_URL =
            "https://raw.githubusercontent.com/TapSkip/tapskip/main/markers/markers.json"
        private const val WORK_NAME = "markers"
        private const val TIMEOUT_MS = 10_000

        /** Keeps the daily check scheduled while the network setting is on, cancels it otherwise. */
        suspend fun followSetting(context: Context) {
            val settings = SettingsStore(context)
            settings.networkEnabled.collect { enabled ->
                val workManager = WorkManager.getInstance(context)
                if (enabled) {
                    val delayMs =
                        RemoteMarkers.nextCheckDelayMs(
                            settings.markersCheckedAt(),
                            System.currentTimeMillis(),
                        )
                    workManager.enqueueUniquePeriodicWork(
                        WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request(delayMs),
                    )
                } else {
                    workManager.cancelUniqueWork(WORK_NAME)
                }
            }
        }

        private fun request(delayMs: Long) =
            PeriodicWorkRequestBuilder<MarkersWorker>(
                RemoteMarkers.CHECK_INTERVAL_MS,
                TimeUnit.MILLISECONDS,
            ).setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            ).setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
    }
}
