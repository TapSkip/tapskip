package io.github.tapskip.core

/** The timing of the daily connections (F6, F8). */
public object DailyCheck {
    /** Time between two checks, in ms: 24 hours. */
    public const val INTERVAL_MS: Long = 24 * 60 * 60 * 1_000L

    /**
     * Returns how long to wait before the next check, in ms, so that turning the network
     * connections off and on again does not connect more than once a day.
     *
     * @param lastCheckAtMs Time of the last check, or `null` if there was none.
     * @param nowMs The current time, on the same clock.
     */
    public fun nextDelayMs(
        lastCheckAtMs: Long?,
        nowMs: Long,
    ): Long {
        if (lastCheckAtMs == null) return 0
        // The clock may have been set back since the last check: never wait more than a day.
        return (lastCheckAtMs + INTERVAL_MS - nowMs).coerceIn(0, INTERVAL_MS)
    }
}
