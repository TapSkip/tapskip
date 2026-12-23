package io.github.tapskip.core.tap

/**
 * The range of the random delay before a tap, as set by the user.
 *
 * @property minMs Shortest delay, in ms, from 0 to [MAX_MS].
 * @property maxMs Longest delay, in ms, from [minMs] to [MAX_MS].
 * @throws IllegalArgumentException if a bound is out of range or [minMs] is above [maxMs].
 */
public data class DelayRange(
    val minMs: Long,
    val maxMs: Long,
) {
    init {
        require(minMs in 0..MAX_MS && maxMs in 0..MAX_MS) {
            "Delay bounds must be between 0 and $MAX_MS ms"
        }
        require(minMs <= maxMs) { "The shortest delay must not exceed the longest" }
    }

    /** Limits and default of the setting. */
    public companion object {
        /** Largest bound the user can set, in ms. */
        public const val MAX_MS: Long = 5_000

        /** Range used until the user changes it: 0.4 s to 1.5 s. */
        public val DEFAULT: DelayRange = DelayRange(minMs = 400, maxMs = 1_500)
    }
}
