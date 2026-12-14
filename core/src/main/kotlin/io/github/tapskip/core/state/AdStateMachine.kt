package io.github.tapskip.core.state

import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.screen.ScreenSnapshot
import io.github.tapskip.core.tap.TapAction
import io.github.tapskip.core.tap.TapRandomizer

/**
 * Decides, from successive screen snapshots, when to tap the "Skip" button and when to mute.
 *
 * The machine never sees an Android object and never reads a clock: every input carries the
 * current time, and every [Decision] says when the app must scan again. The app keeps a single
 * timer, replaced by each decision, and scans when it fires, so that all timing rules live here.
 *
 * Not thread-safe: the app calls it from a single thread.
 *
 * @param settings Initial settings.
 * @param randomizer Source of the delays and gestures.
 */
public class AdStateMachine(
    settings: MachineSettings,
    private val randomizer: TapRandomizer,
) {
    private var settings = settings

    /** Current state, for the app's status and logs. */
    public var state: AdState = AdState.OUTSIDE_YOUTUBE
        private set

    // Whether this machine asked to mute and has not restored the sound yet.
    private var muted = false

    // Per ad period: from the first ad sign to 500 ms without any.
    private var skippedThisAd = false
    private var adMissingSinceMs: Long? = null
    private var attempts = 0

    // Skip button tracking, until it stays still for two scans.
    private var buttonBounds: Rect? = null
    private var buttonFirstSeenMs = 0L
    private var stillCheckAtMs = 0L

    // Pending or sent tap.
    private var tapBounds: Rect? = null
    private var tapAction: TapAction? = null
    private var tapDueAtMs = 0L
    private var tapSentAtMs = 0L
    private var remainingAtTapMs: Long? = null

    /** Handles a scan of the screen made at [nowMs]. */
    public fun onSnapshot(
        snapshot: ScreenSnapshot,
        nowMs: Long,
    ): Decision {
        val actions = mutableListOf<Action>()
        when {
            state == AdState.PAUSED -> Unit
            !snapshot.youTubeForeground -> leaveYouTube(actions, AdState.OUTSIDE_YOUTUBE)
            state == AdState.OUTSIDE_YOUTUBE || state == AdState.VIDEO -> {
                state = AdState.VIDEO
                if (snapshot.adActive) {
                    enterAd(actions)
                    onAdSnapshot(snapshot, nowMs, actions)
                }
            }
            else -> onAdSnapshot(snapshot, nowMs, actions)
        }
        return Decision(actions, nextWakeUp(nowMs))
    }

    /**
     * Pauses or resumes the machine at [nowMs].
     *
     * Pausing restores the sound muted by TapSkip and drops any pending tap. Resuming asks for a
     * scan right away, which puts the machine back in place.
     */
    public fun onPausedChanged(
        paused: Boolean,
        nowMs: Long,
    ): Decision {
        val actions = mutableListOf<Action>()
        if (paused && state != AdState.PAUSED) {
            leaveYouTube(actions, AdState.PAUSED)
            return Decision(actions, null)
        }
        if (!paused && state == AdState.PAUSED) {
            state = AdState.OUTSIDE_YOUTUBE
            return Decision(actions, nowMs)
        }
        return Decision(actions, nextWakeUp(nowMs))
    }

    /**
     * Applies new [settings] at [nowMs].
     *
     * Turning muting off during an ad restores the sound now; turning it on mutes now. A new delay
     * range applies from the next drawn delay.
     */
    public fun onSettingsChanged(
        settings: MachineSettings,
        nowMs: Long,
    ): Decision {
        this.settings = settings
        val actions = mutableListOf<Action>()
        if (inAd()) {
            if (settings.muteEnabled && !muted) {
                actions += Action.Mute
                muted = true
            } else if (!settings.muteEnabled && muted) {
                actions += Action.Unmute
                muted = false
            }
        }
        return Decision(actions, nextWakeUp(nowMs))
    }

    private fun onAdSnapshot(
        snapshot: ScreenSnapshot,
        nowMs: Long,
        actions: MutableList<Action>,
    ) {
        if (snapshot.adActive) {
            adMissingSinceMs = null
        } else {
            val since = adMissingSinceMs ?: nowMs.also { adMissingSinceMs = it }
            if (nowMs - since >= END_OF_AD_MS) {
                endAd(actions)
                return
            }
        }
        when (state) {
            AdState.AD -> trackButton(snapshot, nowMs, actions)
            AdState.TAP_SCHEDULED -> if (nowMs >= tapDueAtMs) onTapDue(snapshot, nowMs, actions)
            AdState.TAP_SENT -> afterTap(snapshot, nowMs, actions)
            else -> Unit
        }
    }

    private fun trackButton(
        snapshot: ScreenSnapshot,
        nowMs: Long,
        actions: MutableList<Action>,
    ) {
        val bounds = snapshot.skipButton
        if (bounds == null) {
            buttonBounds = null
            return
        }
        // Never schedule a tap without a sign of an ad in the same snapshot.
        if (!snapshot.adActive) return
        if (bounds == buttonBounds) {
            schedule(snapshot, bounds, fromMs = buttonFirstSeenMs, nowMs = nowMs, actions)
            return
        }
        if (buttonBounds == null) buttonFirstSeenMs = nowMs
        buttonBounds = bounds
        stillCheckAtMs = nowMs + STILL_CHECK_MS
    }

    // The delay runs from [fromMs]: for a new button, the wait until it stands still counts
    // toward it, so that the tap stays within the configured range.
    private fun schedule(
        snapshot: ScreenSnapshot,
        bounds: Rect,
        fromMs: Long,
        nowMs: Long,
        actions: MutableList<Action>,
    ) {
        state = AdState.TAP_SCHEDULED
        tapBounds = bounds
        tapAction = randomizer.tap(bounds)
        tapDueAtMs = maxOf(fromMs + randomizer.delayMs(settings.delayRange), nowMs)
        if (tapDueAtMs <= nowMs) onTapDue(snapshot, nowMs, actions)
    }

    private fun onTapDue(
        snapshot: ScreenSnapshot,
        nowMs: Long,
        actions: MutableList<Action>,
    ) {
        // Checked again when the tap is due: wait for the ad sign or for the end of the ad.
        if (!snapshot.adActive) return
        val bounds = snapshot.skipButton
        when {
            bounds == null -> backToAd()
            bounds != tapBounds -> {
                attempts++
                if (attempts >= MAX_ATTEMPTS) {
                    state = AdState.GAVE_UP
                } else {
                    schedule(snapshot, bounds, fromMs = nowMs, nowMs = nowMs, actions)
                }
            }
            else -> {
                actions += Action.Tap(checkNotNull(tapAction), bounds)
                attempts++
                tapSentAtMs = nowMs
                remainingAtTapMs = snapshot.remainingMs
                state = AdState.TAP_SENT
            }
        }
    }

    private fun afterTap(
        snapshot: ScreenSnapshot,
        nowMs: Long,
        actions: MutableList<Action>,
    ) {
        val bounds = snapshot.skipButton
        if (bounds == null) {
            actions += Action.RecordSkip(remainingAtTapMs ?: DEFAULT_SAVED_MS)
            skippedThisAd = true
            // Another ad may follow in the same ad period: it gets its own attempts.
            attempts = 0
            backToAd()
            return
        }
        if (nowMs - tapSentAtMs < TAP_CHECK_MS) return
        if (attempts >= MAX_ATTEMPTS) {
            state = AdState.GAVE_UP
        } else if (snapshot.adActive) {
            schedule(snapshot, bounds, fromMs = nowMs, nowMs = nowMs, actions)
        }
    }

    private fun enterAd(actions: MutableList<Action>) {
        resetAd()
        state = AdState.AD
        if (settings.muteEnabled && !muted) {
            actions += Action.Mute
            muted = true
        }
    }

    private fun endAd(actions: MutableList<Action>) {
        if (muted) {
            actions += Action.Unmute
            muted = false
            if (!skippedThisAd) actions += Action.RecordMuted
        }
        resetAd()
        state = AdState.VIDEO
    }

    private fun leaveYouTube(
        actions: MutableList<Action>,
        newState: AdState,
    ) {
        if (muted) {
            actions += Action.Unmute
            muted = false
        }
        resetAd()
        state = newState
    }

    private fun backToAd() {
        state = AdState.AD
        buttonBounds = null
        tapBounds = null
        tapAction = null
    }

    private fun resetAd() {
        skippedThisAd = false
        adMissingSinceMs = null
        attempts = 0
        buttonBounds = null
        tapBounds = null
        tapAction = null
        remainingAtTapMs = null
    }

    private fun inAd(): Boolean =
        state == AdState.AD ||
            state == AdState.TAP_SCHEDULED ||
            state == AdState.TAP_SENT ||
            state == AdState.GAVE_UP

    private fun nextWakeUp(nowMs: Long): Long? {
        if (!inAd()) return null
        // During an ad, a scan at least every second notices YouTube leaving the foreground,
        // whose events the service does not always receive.
        val candidates = mutableListOf(nowMs + WATCH_INTERVAL_MS)
        adMissingSinceMs?.let { candidates += it + END_OF_AD_MS }
        when (state) {
            AdState.AD -> if (buttonBounds != null) candidates += stillCheckAtMs
            AdState.TAP_SCHEDULED -> candidates += tapDueAtMs
            AdState.TAP_SENT -> candidates += tapSentAtMs + TAP_CHECK_MS
            else -> Unit
        }
        // A deadline already passed is waiting for another condition: the watch scan covers it.
        return candidates.filter { it > nowMs }.min()
    }

    /** Timing rules of the machine. */
    public companion object {
        /** Time without any ad sign after which the ad is over, in ms. */
        public const val END_OF_AD_MS: Long = 500

        /** Delay of the scan that checks whether a new skip button stands still, in ms. */
        public const val STILL_CHECK_MS: Long = 150

        /** Time after a tap after which a button still shown means the tap failed, in ms. */
        public const val TAP_CHECK_MS: Long = 1_000

        /** Longest time between two scans during an ad, in ms. */
        public const val WATCH_INTERVAL_MS: Long = 1_000

        /** Attempts per ad: gestures, clicks or moves of the button at tap time. */
        public const val MAX_ATTEMPTS: Int = 2

        /** Time saved counted for a skip when the remaining time was not readable, in ms. */
        public const val DEFAULT_SAVED_MS: Long = 10_000
    }
}
