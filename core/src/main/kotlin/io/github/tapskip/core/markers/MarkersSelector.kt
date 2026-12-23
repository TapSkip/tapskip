package io.github.tapskip.core.markers

/** Chooses the marker set the service uses, between the bundled file and the downloaded one. */
public object MarkersSelector {
    /**
     * Returns the active marker set.
     *
     * The [downloaded] set wins only if it is newer than the [bundled] one and if the installed
     * versions meet its minimums; otherwise the bundled set is used. Returns `null` when neither
     * can be used.
     *
     * @param bundled The set shipped in the APK, or `null` if the APK has none.
     * @param downloaded The valid cached copy of the remote set, or `null`.
     * @param appVersionCode The `versionCode` of the installed TapSkip.
     * @param youTubeVersionCode The `versionCode` of the installed YouTube, or `null` if unknown.
     */
    public fun select(
        bundled: Markers?,
        downloaded: Markers?,
        appVersionCode: Int,
        youTubeVersionCode: Long?,
    ): Markers? {
        if (downloaded == null) return bundled
        val newer = bundled == null || downloaded.markersVersion > bundled.markersVersion
        val appOk = appVersionCode >= downloaded.minAppVersionCode
        // An unknown YouTube version meets only the "every version" minimum.
        val youTubeOk = (youTubeVersionCode ?: 0L) >= downloaded.minYouTubeVersionCode
        return if (newer && appOk && youTubeOk) downloaded else bundled
    }
}
