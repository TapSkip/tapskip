package io.github.tapskip.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.InputStream
import java.net.HttpURLConnection

/** The rules of the daily check for a new version of TapSkip (F8), without the network itself. */
public object LatestRelease {
    /** Largest accepted answer, in bytes: release notes and asset lists stay far below. */
    public const val MAX_SIZE_BYTES: Int = 1024 * 1024

    /**
     * Reads the version of the latest release from the answer of GitHub.
     *
     * Only `tag_name` is used. Returns `null` if there is no release, if the answer cannot be read
     * or if the tag does not follow the `vX.Y.Z` format.
     *
     * @param status The HTTP status code.
     * @param body Opens the body; called only for a `200` answer, and closed after reading.
     */
    public fun read(
        status: Int,
        body: () -> InputStream,
    ): SemanticVersion? {
        if (status != HttpURLConnection.HTTP_OK) return null
        val bytes = body().use { it.readNBytes(MAX_SIZE_BYTES + 1) }
        if (bytes.size > MAX_SIZE_BYTES) return null
        val root =
            try {
                Json.parseToJsonElement(bytes.decodeToString())
            } catch (e: SerializationException) {
                return null
            }
        val tag = (root as? JsonObject)?.get("tag_name") as? JsonPrimitive
        return tag?.takeIf { it.isString }?.let { SemanticVersion.parseTag(it.content) }
    }

    /**
     * Returns the version to offer to the user, or `null` if there is none.
     *
     * @param installed The `versionName` of the installed TapSkip.
     * @param latestTag The tag of the latest known release, or `null`.
     */
    public fun newerThan(
        installed: String,
        latestTag: String?,
    ): SemanticVersion? {
        val current = SemanticVersion.parse(installed) ?: return null
        return latestTag?.let(SemanticVersion::parseTag)?.takeIf { it > current }
    }
}
