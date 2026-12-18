package io.github.tapskip.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.tapskip.MainActivity
import io.github.tapskip.R
import io.github.tapskip.service.ServiceStatus
import io.github.tapskip.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The "TapSkip" quick settings tile (F5): pauses or resumes TapSkip in one tap.
 *
 * The tile is in active mode: Android binds it only when [requestUpdate] asks, which happens on
 * every change of the pause and of the accessibility service.
 */
class PauseTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings by lazy { SettingsStore(this) }

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { show(paused()) }
    }

    override fun onClick() {
        super.onClick()
        if (!ServiceStatus.isEnabled(this)) {
            // The pause means nothing while the service is off: lead to the screen that fixes it.
            if (isLocked) unlockAndRun(::openApp) else openApp()
            return
        }
        scope.launch {
            val paused = !paused()
            settings.setPaused(paused)
            show(paused)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun paused(): Boolean = settings.screenSettings.first().paused

    private fun show(paused: Boolean) {
        val tile = qsTile ?: return
        val enabled = ServiceStatus.isEnabled(this)
        // Not STATE_UNAVAILABLE for a disabled service: Android ignores taps on such a tile, and
        // this one must open the app.
        tile.state =
            if (enabled && !paused) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle =
            getString(
                when {
                    !enabled -> R.string.tile_disabled
                    paused -> R.string.tile_paused
                    else -> R.string.tile_active
                },
            )
        tile.updateTile()
    }

    // Lint flags the Intent overload, which Android 13 still requires; Android 14 and later take
    // the PendingIntent one.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent =
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    /** Requests of the tile. */
    companion object {
        /** Asks Android to refresh the tile, if the user added it. */
        fun requestUpdate(context: Context) {
            requestListeningState(context, ComponentName(context, PauseTileService::class.java))
        }
    }
}
