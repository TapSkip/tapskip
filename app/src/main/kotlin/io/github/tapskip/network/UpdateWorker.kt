package io.github.tapskip.network

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.tapskip.core.LatestRelease
import io.github.tapskip.core.SemanticVersion
import io.github.tapskip.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Looks for a new version of TapSkip once a day (F8), and announces each one once.
 *
 * TapSkip never downloads the version itself: the banner and the notification open its page.
 */
internal class UpdateWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        // The setting may have been turned off just before the work started.
        if (!settings.networkEnabled.first()) return Result.success()
        try {
            settings.setUpdateCheckedAt(System.currentTimeMillis())
            val installed = AppVersion.name(applicationContext)
            val latest = withContext(Dispatchers.IO) { latestRelease(installed) }
            if (latest != null) {
                // Kept for the banner, which also shows when the notifications are refused.
                settings.setUpdateLatestTag(latest.tag)
                LatestRelease.newerThan(installed, latest.tag)?.let { announce(it, settings) }
            }
        } catch (e: IOException) {
            // No connection or a failed write: the next daily check tries again.
        }
        return Result.success()
    }

    private suspend fun announce(
        version: SemanticVersion,
        settings: SettingsStore,
    ) {
        if (!settings.updateNotifications() || settings.updateNotifiedTag() == version.tag) return
        // Saved only once shown: allowing the notifications later still announces this version.
        if (UpdateNotification.show(applicationContext, version)) {
            settings.setUpdateNotifiedTag(version.tag)
        }
    }

    private fun latestRelease(installed: String): SemanticVersion? {
        val headers =
            mapOf(
                "Accept" to "application/vnd.github+json",
                "User-Agent" to "TapSkip/$installed",
            )
        return GitHubConnection.get(LATEST_RELEASE_URL, headers) { connection ->
            LatestRelease.read(connection.responseCode, connection::getInputStream)
        }
    }

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/TapSkip/tapskip/releases/latest"
    }
}
