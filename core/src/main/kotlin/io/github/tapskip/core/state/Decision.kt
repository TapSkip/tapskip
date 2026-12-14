package io.github.tapskip.core.state

import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.tap.DelayRange
import io.github.tapskip.core.tap.TapAction

/** Something the app must do, as decided by [AdStateMachine]. */
public sealed interface Action {
    /**
     * Activate the "Skip" button now.
     *
     * @property action The gesture or click to perform.
     * @property bounds Bounds of the button, to find its node for a click or a fallback click.
     */
    public data class Tap(
        val action: TapAction,
        val bounds: Rect,
    ) : Action

    /** Mute the media sound, unless the user had already muted it. */
    public data object Mute : Action

    /** Restore the media sound muted by TapSkip, unless the user restored it already. */
    public data object Unmute : Action

    /**
     * Count one skipped ad.
     *
     * @property savedMs Estimated time saved, in ms.
     */
    public data class RecordSkip(
        val savedMs: Long,
    ) : Action

    /** Count one ad without a successful skip, played with the sound muted. */
    public data object RecordMuted : Action
}

/**
 * The outcome of one input of [AdStateMachine].
 *
 * @property actions What to do now, in order.
 * @property wakeUpAtMs When to scan the screen again even without an event, on the same clock as
 * the inputs; replaces any previous wake-up. `null` cancels the previous wake-up.
 */
public data class Decision(
    val actions: List<Action>,
    val wakeUpAtMs: Long?,
)

/**
 * The settings the state machine depends on.
 *
 * @property muteEnabled Whether ads are muted.
 * @property delayRange Range of the random delay before a tap.
 */
public data class MachineSettings(
    val muteEnabled: Boolean = true,
    val delayRange: DelayRange = DelayRange.DEFAULT,
)

/** States of [AdStateMachine]. */
public enum class AdState {
    /** YouTube is not in the foreground: another app, home screen, picture-in-picture. */
    OUTSIDE_YOUTUBE,

    /** YouTube is shown, without ad. */
    VIDEO,

    /** An ad is playing; no tap is pending. */
    AD,

    /** A tap is pending, its delay drawn. */
    TAP_SCHEDULED,

    /** A tap was performed; waiting for the button to disappear. */
    TAP_SENT,

    /** Two attempts had no effect: nothing more until the next ad. */
    GAVE_UP,

    /** The service is paused: no tap, no muting. */
    PAUSED,
}
