package io.github.tapskip.service

import android.media.AudioManager
import io.github.tapskip.settings.SettingsStore

/**
 * Mutes and restores the media sound for the ads, without overriding the user's own choice.
 *
 * Calls are made one at a time, in the order of the decisions, off the main thread.
 *
 * @param audioManager The system audio service.
 * @param settings Where the muting is recorded, to restore it after a crash.
 */
internal class MuteController(
    private val audioManager: AudioManager,
    private val settings: SettingsStore,
) {
    /** Whether TapSkip muted the sound during the current ad period. */
    var mutedThisPeriod: Boolean = false
        private set

    /** Mutes the media sound, unless the user had already muted it. */
    suspend fun mute() {
        if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) return
        // Saved first: if the process dies before the call, the restore at the next start
        // has no effect, whereas the other order could leave the sound muted for good.
        settings.setMutedByTapSkip(true)
        audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
        mutedThisPeriod = true
    }

    /** Restores the media sound if TapSkip muted it; also used after a restart. */
    suspend fun restore() {
        if (!settings.mutedByTapSkip()) return
        // The user may have restored the sound already: then TapSkip only forgets its muting.
        if (audioManager.isStreamMute(AudioManager.STREAM_MUSIC)) {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_UNMUTE,
                0,
            )
        }
        settings.setMutedByTapSkip(false)
    }

    /** Starts a new ad period. */
    fun endPeriod() {
        mutedThisPeriod = false
    }
}
