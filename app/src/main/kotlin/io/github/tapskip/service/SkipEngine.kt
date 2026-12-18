package io.github.tapskip.service

import android.os.Handler
import android.os.SystemClock
import io.github.tapskip.core.markers.Markers
import io.github.tapskip.core.screen.ScreenScanner
import io.github.tapskip.core.screen.ScreenSnapshot
import io.github.tapskip.core.state.Action
import io.github.tapskip.core.state.AdState
import io.github.tapskip.core.state.AdStateMachine
import io.github.tapskip.core.state.Decision
import io.github.tapskip.core.state.MachineSettings
import io.github.tapskip.core.tap.TapRandomizer
import io.github.tapskip.settings.ServiceSettings
import kotlin.random.Random

/**
 * Runs the state machine on the main thread: feeds it the scans, keeps its single wake-up timer
 * and executes its decisions.
 *
 * Nothing is scanned until both the settings and a marker set are known.
 *
 * @param handler Handler of the main thread.
 * @param scan Scans the screen with the given scanner.
 * @param tapper Performs the taps.
 * @param effects Runs the other actions off the main thread, in order; `periodOver` is `true`
 * when the decision ended the ad period.
 */
internal class SkipEngine(
    private val handler: Handler,
    private val scan: (ScreenScanner) -> ScreenSnapshot,
    private val tapper: Tapper,
    private val effects: (actions: List<Action>, periodOver: Boolean) -> Unit,
) {
    private val machine = AdStateMachine(MachineSettings(), TapRandomizer(Random.Default))
    private var scanner: ScreenScanner? = null
    private var settings: ServiceSettings? = null
    private var inAdPeriod = false

    // Settings or markers loaded off the main thread may arrive after the service stopped.
    private var stopped = false

    private var scanPending = false
    private var lastScanAtMs = Long.MIN_VALUE / 2
    private val eventScan = Runnable { scanNow() }
    private val wakeUp = Runnable { scanNow() }

    /** Uses [markers] from now on, or stops scanning when `null`. */
    fun onMarkers(markers: Markers?) {
        if (stopped) return
        scanner = markers?.let(::ScreenScanner)
        if (markers != null) onEvent()
    }

    /** Applies new [settings]. */
    fun onSettings(settings: ServiceSettings) {
        if (stopped) return
        val previous = this.settings
        this.settings = settings
        val now = now()
        if (previous == null || settings.machine != previous.machine) {
            execute(machine.onSettingsChanged(settings.machine, now))
        }
        if (settings.paused != (previous?.paused ?: false)) {
            execute(machine.onPausedChanged(settings.paused, now))
        }
    }

    /** Asks for a scan after an accessibility event, at most once every 100 ms. */
    fun onEvent() {
        if (stopped || scanPending) return
        scanPending = true
        handler.postAtTime(eventScan, maxOf(now(), lastScanAtMs + MIN_SCAN_INTERVAL_MS))
    }

    /** Cancels the pending scans; the engine is not used afterwards. */
    fun stop() {
        stopped = true
        handler.removeCallbacks(eventScan)
        handler.removeCallbacks(wakeUp)
        scanPending = false
    }

    private fun scanNow() {
        scanPending = false
        handler.removeCallbacks(eventScan)
        val scanner = scanner ?: return
        if (settings == null) return
        val snapshot = scan(scanner)
        val now = now()
        lastScanAtMs = now
        execute(machine.onSnapshot(snapshot, now))
    }

    private fun execute(decision: Decision) {
        handler.removeCallbacks(wakeUp)
        decision.wakeUpAtMs?.let { handler.postAtTime(wakeUp, it) }

        val others = mutableListOf<Action>()
        for (action in decision.actions) {
            if (action is Action.Tap) tapper.tap(action.action, action.bounds) else others += action
        }
        val wasInAdPeriod = inAdPeriod
        inAdPeriod = machine.state in AD_PERIOD_STATES
        val periodOver = wasInAdPeriod && !inAdPeriod
        if (others.isNotEmpty() || periodOver) effects(others, periodOver)
    }

    // Same clock as Handler.postAtTime.
    private fun now(): Long = SystemClock.uptimeMillis()

    private companion object {
        const val MIN_SCAN_INTERVAL_MS = 100L

        val AD_PERIOD_STATES =
            setOf(AdState.AD, AdState.TAP_SCHEDULED, AdState.TAP_SENT, AdState.GAVE_UP)
    }
}
