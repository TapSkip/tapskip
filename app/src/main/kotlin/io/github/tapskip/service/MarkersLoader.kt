package io.github.tapskip.service

import android.content.Context
import android.content.pm.PackageManager
import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.markers.MarkersParser
import io.github.tapskip.core.markers.MarkersResult
import io.github.tapskip.core.markers.MarkersSelector
import java.io.File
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

    /** Returns the active marker set, or `null` when no valid set is available. */
    fun load(): Markers? =
        MarkersSelector.select(
            bundled = read { context.assets.open(FILE_NAME) },
            downloaded = read { File(context.filesDir, FILE_NAME).inputStream() },
            appVersionCode = versionCode(context.packageName)?.toInt() ?: 0,
            youTubeVersionCode = versionCode(YouTubeScreen.PACKAGE),
        )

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

    private companion object {
        const val FILE_NAME = "markers.json"
    }
}
