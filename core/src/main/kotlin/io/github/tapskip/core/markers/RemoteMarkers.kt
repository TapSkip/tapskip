package io.github.tapskip.core.markers

import java.io.InputStream
import java.net.HttpURLConnection

/** The rules of the daily download of the marker file (F6), without the network itself. */
public object RemoteMarkers {
    /** Time between two checks of the remote file, in ms: 24 hours. */
    public const val CHECK_INTERVAL_MS: Long = 24 * 60 * 60 * 1_000L

    /**
     * Reads the answer of the server.
     *
     * @param status The HTTP status code.
     * @param etag The `ETag` header of the answer, or `null`.
     * @param body Opens the body; called only for a `200` answer, and closed after reading.
     */
    public fun read(
        status: Int,
        etag: String?,
        body: () -> InputStream,
    ): RemoteMarkersResult =
        when (status) {
            HttpURLConnection.HTTP_OK -> {
                // One byte over the limit is enough for the parser to reject the file.
                val bytes = body().use { it.readNBytes(MarkersParser.MAX_SIZE_BYTES + 1) }
                when (val result = MarkersParser.parse(bytes)) {
                    is MarkersResult.Valid -> RemoteMarkersResult.Updated(bytes, etag)
                    is MarkersResult.Invalid -> RemoteMarkersResult.Rejected(result.reason)
                }
            }
            HttpURLConnection.HTTP_NOT_MODIFIED -> RemoteMarkersResult.NotModified
            else -> RemoteMarkersResult.Rejected("HTTP status $status")
        }

    /**
     * Returns how long to wait before the next check, in ms, so that turning the network
     * connections off and on again does not connect more than once a day.
     *
     * @param lastCheckAtMs Time of the last check, or `null` if there was none.
     * @param nowMs The current time, on the same clock.
     */
    public fun nextCheckDelayMs(
        lastCheckAtMs: Long?,
        nowMs: Long,
    ): Long {
        if (lastCheckAtMs == null) return 0
        // The clock may have been set back since the last check: never wait more than a day.
        return (lastCheckAtMs + CHECK_INTERVAL_MS - nowMs).coerceIn(0, CHECK_INTERVAL_MS)
    }
}

/** What to do after a check of the remote marker file. */
public sealed interface RemoteMarkersResult {
    /**
     * A valid file, to store in place of the previous one.
     *
     * @property bytes The raw content of the file.
     * @property etag The `ETag` to send with the next check, or `null`.
     */
    public class Updated(
        public val bytes: ByteArray,
        public val etag: String?,
    ) : RemoteMarkersResult

    /** The file did not change since the last download. */
    public data object NotModified : RemoteMarkersResult

    /**
     * No usable file: the previous one stays.
     *
     * @property reason Why, for debugging.
     */
    public data class Rejected(
        public val reason: String,
    ) : RemoteMarkersResult
}
