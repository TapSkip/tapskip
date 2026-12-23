package io.github.tapskip.core.tap

import io.github.tapskip.core.screen.Rect
import kotlin.math.roundToLong
import kotlin.random.Random

/** How to activate the "Skip" button. */
public sealed interface TapAction {
    /**
     * A touch gesture: a single point held for [durationMs].
     *
     * @property x Horizontal position, in screen pixels.
     * @property y Vertical position, in screen pixels.
     * @property durationMs How long the point is held, in ms.
     */
    public data class Gesture(
        val x: Float,
        val y: Float,
        val durationMs: Long,
    ) : TapAction

    /** An accessibility click on the node, for a button too small for a precise gesture. */
    public data object Click : TapAction
}

/**
 * Draws the random parts of a tap: the delay before it, and where and how long it touches.
 *
 * The draws aim to look like a person's tap rather than a robot's: mostly quick reactions with a
 * few slower ones, around the center of the button but never at the exact same place.
 *
 * @param random The source of randomness, injected so that tests are deterministic.
 */
public class TapRandomizer(
    private val random: Random,
) {
    /**
     * Draws a delay in [range], in ms: `min + (max − min) × X` with `X ~ Beta(2, 5)`.
     *
     * The mode is at 20 % of the range and the mean at 29 %. Returns `min` when the range is a
     * single value.
     */
    public fun delayMs(range: DelayRange): Long {
        if (range.minMs == range.maxMs) return range.minMs
        return range.minMs + ((range.maxMs - range.minMs) * betaTwoFive()).roundToLong()
    }

    /**
     * Plans the tap of a button with [bounds].
     *
     * Returns a [TapAction.Gesture] at a point of the central quarter of the button's area,
     * denser toward its center, held for 40 to 120 ms; or [TapAction.Click] if the button is
     * smaller than [MIN_GESTURE_SIZE_PX] on a side.
     */
    public fun tap(bounds: Rect): TapAction {
        if (bounds.width < MIN_GESTURE_SIZE_PX || bounds.height < MIN_GESTURE_SIZE_PX) {
            return TapAction.Click
        }
        return TapAction.Gesture(
            x = coordinate(bounds.left, bounds.width),
            y = coordinate(bounds.top, bounds.height),
            durationMs = random.nextLong(MIN_DURATION_MS, MAX_DURATION_MS + 1),
        )
    }

    // For integer parameters, Beta(a, b) is the a-th smallest of a + b − 1 uniform draws, which
    // avoids a statistics library.
    private fun betaTwoFive(): Double = DoubleArray(BETA_DRAWS) { random.nextDouble() }.sorted()[1]

    // Mean of two uniform draws in the central half of the side: a triangular distribution,
    // denser in the center, that never reaches the edges.
    private fun coordinate(
        start: Int,
        length: Int,
    ): Float {
        val areaStart = start + length * EDGE_MARGIN
        val areaLength = length * (1 - 2 * EDGE_MARGIN)
        val position = (random.nextDouble() + random.nextDouble()) / 2
        return (areaStart + areaLength * position).toFloat()
    }

    /** Fixed parameters of the draws. */
    public companion object {
        /** Smallest button side, in pixels, tapped with a gesture rather than a click. */
        public const val MIN_GESTURE_SIZE_PX: Int = 8

        /** Shortest gesture, in ms. */
        public const val MIN_DURATION_MS: Long = 40

        /** Longest gesture, in ms. */
        public const val MAX_DURATION_MS: Long = 120

        private const val BETA_DRAWS = 6
        private const val EDGE_MARGIN = 0.25
    }
}
