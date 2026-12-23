package io.github.tapskip.core.screen

/**
 * What one scan of the screen found, the only input the state machine gets from the screen.
 *
 * @property youTubeForeground YouTube is in the foreground and not in picture-in-picture.
 * @property adActive A sign that an ad is playing was found.
 * @property skipButton Bounds of the "Skip" button, only if it is visible and enabled.
 * @property remainingMs Remaining time of the ad read from its countdown, or `null` if missing or
 * unreadable.
 */
public data class ScreenSnapshot(
    val youTubeForeground: Boolean,
    val adActive: Boolean,
    val skipButton: Rect?,
    val remainingMs: Long?,
) {
    /** Common snapshots. */
    public companion object {
        /** YouTube is not in the foreground: the screen is not read. */
        public val OUTSIDE_YOUTUBE: ScreenSnapshot =
            ScreenSnapshot(
                youTubeForeground = false,
                adActive = false,
                skipButton = null,
                remainingMs = null,
            )
    }
}
