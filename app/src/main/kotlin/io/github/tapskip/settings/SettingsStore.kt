package io.github.tapskip.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.tapskip.core.state.MachineSettings
import io.github.tapskip.core.tap.DelayRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("settings")

/**
 * The settings and state of TapSkip kept in DataStore Preferences.
 *
 * Only the keys used so far exist; a missing or unreadable value reads as its default.
 *
 * @param context Any context of the app.
 */
internal class SettingsStore(
    context: Context,
) {
    private val dataStore = context.applicationContext.settingsDataStore

    private val preferences: Flow<Preferences> =
        dataStore.data.catch { error ->
            // A corrupted file must not stop the service: run on the defaults.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    /** What the service depends on, emitted again on every change. */
    val serviceSettings: Flow<ServiceSettings> =
        preferences
            .map { prefs ->
                ServiceSettings(
                    paused = prefs[PAUSED] ?: false,
                    machine =
                        MachineSettings(
                            muteEnabled = prefs[MUTE_ENABLED] ?: true,
                            delayRange = delayRange(prefs),
                        ),
                )
            }.distinctUntilChanged()

    /** What the main screen shows, emitted again on every change. */
    val screenSettings: Flow<ScreenSettings> =
        preferences
            .map { prefs ->
                ScreenSettings(
                    paused = prefs[PAUSED] ?: false,
                    muteEnabled = prefs[MUTE_ENABLED] ?: true,
                    delayRange = delayRange(prefs),
                    networkEnabled = prefs[NETWORK_ENABLED] ?: true,
                    updateNotifications = prefs[UPDATE_NOTIFICATIONS] ?: true,
                    updateLatestTag = prefs[UPDATE_LATEST_TAG],
                    statistics =
                        Statistics(
                            skipped = prefs[STAT_SKIPPED] ?: 0L,
                            muted = prefs[STAT_MUTED] ?: 0L,
                            savedMs = prefs[STAT_SAVED_MS] ?: 0L,
                        ),
                )
            }.distinctUntilChanged()

    /** Whether TapSkip may connect to the Internet, emitted again on every change. */
    val networkEnabled: Flow<Boolean> =
        preferences.map { it[NETWORK_ENABLED] ?: true }.distinctUntilChanged()

    /** Whether the onboarding was completed, emitted again on every change. */
    val onboardingDone: Flow<Boolean> =
        preferences.map { it[ONBOARDING_DONE] ?: false }.distinctUntilChanged()

    /** Records that the onboarding was completed. */
    suspend fun setOnboardingDone() {
        dataStore.edit { it[ONBOARDING_DONE] = true }
    }

    /** Pauses or resumes TapSkip. */
    suspend fun setPaused(paused: Boolean) {
        dataStore.edit { it[PAUSED] = paused }
    }

    /** Turns the muting of ads on or off. */
    suspend fun setMuteEnabled(enabled: Boolean) {
        dataStore.edit { it[MUTE_ENABLED] = enabled }
    }

    /** Saves the range of the random delay before a tap. */
    suspend fun setDelayRange(range: DelayRange) {
        dataStore.edit {
            it[DELAY_MIN_MS] = range.minMs.toInt()
            it[DELAY_MAX_MS] = range.maxMs.toInt()
        }
    }

    /** Allows or forbids every connection to the Internet. */
    suspend fun setNetworkEnabled(enabled: Boolean) {
        dataStore.edit { it[NETWORK_ENABLED] = enabled }
    }

    /** The `ETag` of the downloaded marker file, or `null`. */
    suspend fun markersEtag(): String? = preferences.first()[MARKERS_ETAG]

    /** Saves the `ETag` of the downloaded marker file. */
    suspend fun setMarkersEtag(etag: String?) {
        dataStore.edit { if (etag == null) it.remove(MARKERS_ETAG) else it[MARKERS_ETAG] = etag }
    }

    /** When the remote marker file was last checked, in ms since the epoch, or `null`. */
    suspend fun markersCheckedAt(): Long? = preferences.first()[MARKERS_CHECKED_AT]

    /** Saves when the remote marker file was last checked, in ms since the epoch. */
    suspend fun setMarkersCheckedAt(timeMs: Long) {
        dataStore.edit { it[MARKERS_CHECKED_AT] = timeMs }
    }

    /** Whether a new version is announced by a notification. */
    suspend fun updateNotifications(): Boolean = preferences.first()[UPDATE_NOTIFICATIONS] ?: true

    /** Turns the notification of new versions on or off. */
    suspend fun setUpdateNotifications(enabled: Boolean) {
        dataStore.edit { it[UPDATE_NOTIFICATIONS] = enabled }
    }

    /** When the latest release was last checked, in ms since the epoch, or `null`. */
    suspend fun updateCheckedAt(): Long? = preferences.first()[UPDATE_CHECKED_AT]

    /** Saves when the latest release was last checked, in ms since the epoch. */
    suspend fun setUpdateCheckedAt(timeMs: Long) {
        dataStore.edit { it[UPDATE_CHECKED_AT] = timeMs }
    }

    /** Saves the tag of the latest known release. */
    suspend fun setUpdateLatestTag(tag: String) {
        dataStore.edit { it[UPDATE_LATEST_TAG] = tag }
    }

    /** The tag of the last release announced by a notification, or `null`. */
    suspend fun updateNotifiedTag(): String? = preferences.first()[UPDATE_NOTIFIED_TAG]

    /** Saves the tag of the last release announced by a notification. */
    suspend fun setUpdateNotifiedTag(tag: String) {
        dataStore.edit { it[UPDATE_NOTIFIED_TAG] = tag }
    }

    /** Sets every statistics counter back to zero. */
    suspend fun resetStatistics() {
        dataStore.edit {
            it.remove(STAT_SKIPPED)
            it.remove(STAT_MUTED)
            it.remove(STAT_SAVED_MS)
        }
    }

    /** Whether the media sound is currently muted by TapSkip, to restore it after a crash. */
    suspend fun mutedByTapSkip(): Boolean = preferences.first()[MUTED_BY_TAPSKIP] ?: false

    /** Saves whether the media sound is currently muted by TapSkip. */
    suspend fun setMutedByTapSkip(muted: Boolean) {
        dataStore.edit { it[MUTED_BY_TAPSKIP] = muted }
    }

    /** Counts one skipped ad and the time it saved. */
    suspend fun recordSkip(savedMs: Long) {
        dataStore.edit {
            it[STAT_SKIPPED] = (it[STAT_SKIPPED] ?: 0L) + 1
            it[STAT_SAVED_MS] = (it[STAT_SAVED_MS] ?: 0L) + savedMs
        }
    }

    /** Counts one ad played with the sound muted and not skipped. */
    suspend fun recordMuted() {
        dataStore.edit { it[STAT_MUTED] = (it[STAT_MUTED] ?: 0L) + 1 }
    }

    private fun delayRange(prefs: Preferences): DelayRange {
        val min = prefs[DELAY_MIN_MS]?.toLong() ?: DelayRange.DEFAULT.minMs
        val max = prefs[DELAY_MAX_MS]?.toLong() ?: DelayRange.DEFAULT.maxMs
        // A stored range the setting could not have produced falls back to the default.
        val valid = min in 0..DelayRange.MAX_MS && max in min..DelayRange.MAX_MS
        return if (valid) DelayRange(min, max) else DelayRange.DEFAULT
    }

    private companion object {
        val PAUSED = booleanPreferencesKey("paused")
        val MUTE_ENABLED = booleanPreferencesKey("muteEnabled")
        val DELAY_MIN_MS = intPreferencesKey("delayMinMs")
        val DELAY_MAX_MS = intPreferencesKey("delayMaxMs")
        val MUTED_BY_TAPSKIP = booleanPreferencesKey("mutedByTapSkip")
        val STAT_SKIPPED = longPreferencesKey("statSkipped")
        val STAT_MUTED = longPreferencesKey("statMuted")
        val STAT_SAVED_MS = longPreferencesKey("statSavedMs")
        val NETWORK_ENABLED = booleanPreferencesKey("networkEnabled")
        val MARKERS_ETAG = stringPreferencesKey("markersEtag")
        val MARKERS_CHECKED_AT = longPreferencesKey("markersCheckedAt")
        val UPDATE_NOTIFICATIONS = booleanPreferencesKey("updateNotifications")
        val UPDATE_CHECKED_AT = longPreferencesKey("updateCheckedAt")
        val UPDATE_LATEST_TAG = stringPreferencesKey("updateLatestTag")
        val UPDATE_NOTIFIED_TAG = stringPreferencesKey("updateNotifiedTag")
        val ONBOARDING_DONE = booleanPreferencesKey("onboardingDone")
    }
}

/**
 * The settings the accessibility service applies.
 *
 * @property paused Whether the user paused TapSkip.
 * @property machine The settings of the state machine.
 */
internal data class ServiceSettings(
    val paused: Boolean,
    val machine: MachineSettings,
)

/**
 * The counters of skipped and muted ads (F7).
 *
 * @property skipped Ads skipped by a tap.
 * @property muted Ads played with the sound muted and not skipped.
 * @property savedMs Estimated time saved by the skips, in ms.
 */
internal data class Statistics(
    val skipped: Long,
    val muted: Long,
    val savedMs: Long,
)

/**
 * What the main screen shows and changes.
 *
 * @property paused Whether the user paused TapSkip.
 * @property muteEnabled Whether ads are muted.
 * @property delayRange Range of the random delay before a tap.
 * @property networkEnabled Whether TapSkip may connect to the Internet.
 * @property updateNotifications Whether a new version is announced by a notification.
 * @property updateLatestTag The tag of the latest known release, or `null`.
 * @property statistics The statistics counters.
 */
internal data class ScreenSettings(
    val paused: Boolean,
    val muteEnabled: Boolean,
    val delayRange: DelayRange,
    val networkEnabled: Boolean,
    val updateNotifications: Boolean,
    val updateLatestTag: String?,
    val statistics: Statistics,
)
