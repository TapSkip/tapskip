package io.github.tapskip.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import io.github.tapskip.core.state.Action
import io.github.tapskip.debug.DebugTools
import io.github.tapskip.network.DailyWork
import io.github.tapskip.settings.SettingsStore
import io.github.tapskip.tile.PauseTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * The accessibility service of TapSkip, enabled by the user in the accessibility settings.
 *
 * It turns YouTube's screen into snapshots for the state machine, taps the "Skip" button and mutes
 * the ads as the machine decides. The screen is read and the taps are made on the main thread;
 * muting and the settings writes run off it, one at a time, in the order of the decisions.
 */
class TapSkipService : AccessibilityService() {
    private var session: Session? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        session?.stop()
        session = Session().also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        session?.onEvent()
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        stopSession()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopSession()
        super.onDestroy()
    }

    private fun stopSession() {
        session?.stop()
        session = null
    }

    // Everything that lives from the connection of the service to its unbinding.
    private inner class Session {
        private val handler = Handler(Looper.getMainLooper())
        private val settings = SettingsStore(this@TapSkipService)
        private val mute = MuteController(getSystemService(AudioManager::class.java), settings)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val jobs = Channel<suspend () -> Unit>(Channel.UNLIMITED)
        private var watchers: Job? = null
        private val debugTools = DebugTools(this@TapSkipService)

        val engine =
            SkipEngine(
                handler = handler,
                scan = { scanner -> YouTubeScreen.scan(windows, scanner) },
                tapper = Tapper(this@TapSkipService, handler),
                effects = { actions, periodOver -> jobs.trySend { perform(actions, periodOver) } },
            )

        fun start() {
            scope.launch {
                for (job in jobs) {
                    try {
                        job()
                    } catch (e: IOException) {
                        // One failed write must not stop the next ones, such as the restore.
                    }
                }
            }
            // The sound may still be muted from before a crash or a phone restart.
            jobs.trySend { mute.restore() }
            watchers =
                scope.launch {
                    launch {
                        val loader = MarkersLoader(this@TapSkipService)
                        // Loads once at the start, then after every download.
                        MarkersStorage.changes.collect {
                            val markers = loader.load()?.markers
                            handler.post { engine.onMarkers(markers) }
                        }
                    }
                    launch { DailyWork.followSetting(this@TapSkipService) }
                    settings.serviceSettings.collect { value ->
                        handler.post { engine.onSettings(value) }
                        // The pause may have changed from the app's screen.
                        PauseTileService.requestUpdate(this@TapSkipService)
                    }
                }
            debugTools.start()
            PauseTileService.requestUpdate(this@TapSkipService)
        }

        fun onEvent() {
            engine.onEvent()
            debugTools.onEvent()
        }

        fun stop() {
            debugTools.stop()
            watchers?.cancel()
            engine.stop()
            handler.removeCallbacksAndMessages(null)
            // Restores the sound before the queue closes; the queue then ends by itself.
            jobs.trySend { mute.restore() }
            jobs.close()
            PauseTileService.requestUpdate(this@TapSkipService)
        }

        private suspend fun perform(
            actions: List<Action>,
            periodOver: Boolean,
        ) {
            for (action in actions) {
                when (action) {
                    Action.Mute -> mute.mute()
                    Action.Unmute -> mute.restore()
                    is Action.RecordSkip -> settings.recordSkip(action.savedMs)
                    // Only an ad TapSkip muted itself counts: not one the user had muted.
                    Action.RecordMuted -> if (mute.mutedThisPeriod) settings.recordMuted()
                    is Action.Tap -> Unit
                }
            }
            if (periodOver) mute.endPeriod()
        }
    }
}
