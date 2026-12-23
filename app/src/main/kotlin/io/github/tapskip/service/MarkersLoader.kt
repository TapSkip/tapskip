package io.github.tapskip.service

import android.content.Context
import android.content.pm.PackageManager
import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.MarkersParser
import io.github.tapskip.core.markers.MarkersResult
import io.github.tapskip.core.markers.MarkersSelector
import java.io.IOException
import java.io.InputStream

/**
 * Loads the active marker set: the file bundled in the APK, or the downloaded copy when it is
 * newer and fits the installed versions.
 *
 * Reads files: call it off the main thread.
 *
 * @param context Any context of the app.
 */
internal class MarkersLoader(
    context: Context,
) {
    private val context = context.applicationContext

    private val storage = MarkersStorage(context)

    /** Returns the active marker set, or `null` when no valid set is available. */
    fun load(): ActiveMarkers? {
        val downloaded = read(storage::open)
        val active =
            MarkersSelector.select(
                bundled = read { context.assets.open(MarkersStorage.FILE_NAME) },
                downloaded = downloaded,
                appVersionCode = versionCode(context.packageName)?.toInt() ?: 0,
                youTubeVersionCode = versionCode(YouTubeScreen.PACKAGE),
            ) ?: return null
        return ActiveMarkers(
            markers = active,
            downloadedAtMs = if (active === downloaded) storage.downloadedAtMs() else null,
        )
    }

    private fun read(open: () -> InputStream): Markers? =
        try {
            when (val result = open().use(MarkersParser::parse)) {
                is MarkersResult.Valid -> result.markers
                // An invalid file is ignored as a whole; the other one may still be used.
                is MarkersResult.Invalid -> null
            }
        } catch (e: IOException) {
            // Also a missing file: no file bundled yet, or nothing downloaded.
            null
        }

    private fun versionCode(packageName: String): Long? =
        try {
            context.packageManager.getPackageInfo(packageName, 0).longVersionCode
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
}

/**
 * The marker set in use.
 *
 * @property markers The markers.
 * @property downloadedAtMs When they were downloaded, in ms since the epoch, or `null` if they are
 * the ones bundled in the APK.
 */
internal data class ActiveMarkers(
    val markers: Markers,
    val downloadedAtMs: Long?,
)
