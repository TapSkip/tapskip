package io.github.tapskip.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tapskip.R
import io.github.tapskip.core.LatestRelease
import io.github.tapskip.core.SemanticVersion
import io.github.tapskip.core.tap.DelayRange
import io.github.tapskip.network.UpdateNotification
import io.github.tapskip.service.ActiveMarkers
import io.github.tapskip.service.MarkersStorage
import io.github.tapskip.settings.ScreenSettings
import io.github.tapskip.settings.SettingsStore
import io.github.tapskip.settings.Statistics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToLong

private const val REPOSITORY_URL = "https://github.com/TapSkip/tapskip"
private const val ISSUES_URL = "$REPOSITORY_URL/issues"
private const val LICENSE_URL = "$REPOSITORY_URL/blob/main/LICENSE"

// The slider moves by 0.1 s, from 0 to 5 s.
private const val DELAY_STEP_MS = 100L
private const val MS_PER_SECOND = 1_000f
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/**
 * The main screen: service state, settings, statistics and information about TapSkip.
 *
 * @param settings Where the settings are read and saved.
 * @param serviceEnabled Whether the service is enabled in the accessibility settings.
 * @param appVersion The version name of TapSkip.
 * @param loadMarkers Returns the marker set in use, or `null`; reads files.
 * @param onOpenAccessibilitySettings Opens the accessibility settings of the system.
 * @param onOpenLink Opens a web page.
 */
@Composable
internal fun MainScreen(
    settings: SettingsStore,
    serviceEnabled: Boolean,
    appVersion: String,
    loadMarkers: () -> ActiveMarkers?,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val state by settings.screenSettings.collectAsState(initial = null)
    var markers by remember { mutableStateOf<ActiveMarkers?>(null) }
    LaunchedEffect(Unit) {
        MarkersStorage.changes.collect {
            markers = withContext(Dispatchers.IO) { loadMarkers() }
        }
    }
    val scope = rememberCoroutineScope()

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            // Nothing to show until the settings are read: it takes a few milliseconds.
            val current = state ?: return@Column
            LatestRelease.newerThan(appVersion, current.updateLatestTag)?.let { version ->
                UpdateCard(version = version, onOpenLink = onOpenLink)
            }
            StatusCard(
                serviceEnabled = serviceEnabled,
                paused = current.paused,
                onPausedChange = { paused -> scope.launch { settings.setPaused(paused) } },
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            )
            SettingsCard(
                state = current,
                onMuteChange = { enabled -> scope.launch { settings.setMuteEnabled(enabled) } },
                onDelayRangeChange = { range -> scope.launch { settings.setDelayRange(range) } },
                onNetworkChange = { enabled ->
                    scope.launch { settings.setNetworkEnabled(enabled) }
                },
                onUpdateNotificationsChange = { enabled ->
                    scope.launch { settings.setUpdateNotifications(enabled) }
                },
            )
            StatisticsCard(
                statistics = current.statistics,
                onReset = { scope.launch { settings.resetStatistics() } },
            )
            AboutCard(
                appVersion = appVersion,
                markers = markers,
                onOpenLink = onOpenLink,
            )
        }
    }
}

@Composable
private fun UpdateCard(
    version: SemanticVersion,
    onOpenLink: (String) -> Unit,
) {
    Section(title = stringResource(R.string.update_title, version.toString())) {
        Text(
            text = stringResource(R.string.update_banner_text),
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { onOpenLink(UpdateNotification.releaseUrl(version)) }) {
            Text(stringResource(R.string.update_open))
        }
    }
}

@Composable
private fun StatusCard(
    serviceEnabled: Boolean,
    paused: Boolean,
    onPausedChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    Section(title = stringResource(R.string.status_title)) {
        val status =
            when {
                !serviceEnabled -> R.string.status_disabled
                paused -> R.string.status_paused
                else -> R.string.status_active
            }
        Text(text = stringResource(status), style = MaterialTheme.typography.bodyLarge)
        if (!serviceEnabled) {
            Text(
                text = stringResource(R.string.status_disabled_help),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onOpenAccessibilitySettings) {
                Text(stringResource(R.string.status_open_accessibility_settings))
            }
        }
        SwitchRow(
            label = stringResource(R.string.setting_pause),
            checked = paused,
            onCheckedChange = onPausedChange,
        )
    }
}

@Composable
private fun SettingsCard(
    state: ScreenSettings,
    onMuteChange: (Boolean) -> Unit,
    onDelayRangeChange: (DelayRange) -> Unit,
    onNetworkChange: (Boolean) -> Unit,
    onUpdateNotificationsChange: (Boolean) -> Unit,
) {
    Section(title = stringResource(R.string.settings_title)) {
        SwitchRow(
            label = stringResource(R.string.setting_mute),
            checked = state.muteEnabled,
            onCheckedChange = onMuteChange,
        )
        // Follows the finger while dragging; saved only when the finger is lifted.
        val slider =
            remember(state.delayRange) {
                RangeSliderState(
                    state.delayRange.minMs.toFloat(),
                    state.delayRange.maxMs.toFloat(),
                    (DelayRange.MAX_MS / DELAY_STEP_MS).toInt() - 1,
                    0f..DelayRange.MAX_MS.toFloat(),
                )
            }
        val range = (slider.startValue..slider.endValue).toDelayRange()
        val rangeText =
            stringResource(
                R.string.setting_delay_value,
                range.minMs / MS_PER_SECOND,
                range.maxMs / MS_PER_SECOND,
            )
        val label = stringResource(R.string.setting_delay)
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        Text(text = rangeText, style = MaterialTheme.typography.bodyMedium)
        RangeSlider(
            state = slider,
            onValueChange = { value ->
                slider.startValue = value.start
                slider.endValue = value.endInclusive
            },
            onValueChangeFinished = {
                onDelayRangeChange((slider.startValue..slider.endValue).toDelayRange())
            },
        )
        Text(
            text = stringResource(R.string.setting_delay_help),
            style = MaterialTheme.typography.bodySmall,
        )
        SwitchRow(
            label = stringResource(R.string.setting_network),
            checked = state.networkEnabled,
            onCheckedChange = onNetworkChange,
        )
        Text(
            text = stringResource(R.string.setting_network_help),
            style = MaterialTheme.typography.bodySmall,
        )
        SwitchRow(
            label = stringResource(R.string.setting_update_notifications),
            checked = state.updateNotifications,
            onCheckedChange = onUpdateNotificationsChange,
            // Without the network, no new version is ever found.
            enabled = state.networkEnabled,
        )
    }
}

@Composable
private fun StatisticsCard(
    statistics: Statistics,
    onReset: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    Section(title = stringResource(R.string.statistics_title)) {
        ValueRow(stringResource(R.string.statistics_skipped), statistics.skipped.toString())
        ValueRow(stringResource(R.string.statistics_muted), statistics.muted.toString())
        ValueRow(stringResource(R.string.statistics_saved), duration(statistics.savedMs))
        TextButton(onClick = { confirming = true }) {
            Text(stringResource(R.string.statistics_reset))
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.statistics_reset_title)) },
            text = { Text(stringResource(R.string.statistics_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onReset()
                    },
                ) { Text(stringResource(R.string.statistics_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun AboutCard(
    appVersion: String,
    markers: ActiveMarkers?,
    onOpenLink: (String) -> Unit,
) {
    Section(title = stringResource(R.string.about_title)) {
        ValueRow(stringResource(R.string.about_app_version), appVersion)
        ValueRow(
            stringResource(R.string.about_markers_version),
            markers?.markers?.markersVersion?.toString()
                ?: stringResource(R.string.about_markers_none),
        )
        markers?.downloadedAtMs?.let { timeMs ->
            ValueRow(
                stringResource(R.string.about_markers_updated),
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(timeMs)),
            )
        }
        TextButton(onClick = { onOpenLink(REPOSITORY_URL) }) {
            Text(stringResource(R.string.about_source_code))
        }
        TextButton(onClick = { onOpenLink(ISSUES_URL) }) {
            Text(stringResource(R.string.about_report_issue))
        }
        TextButton(onClick = { onOpenLink(LICENSE_URL) }) {
            Text(stringResource(R.string.about_license))
        }
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

// The whole row is one switch for TalkBack, and a tap anywhere on it toggles it.
@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun ValueRow(
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun duration(ms: Long): String {
    val seconds = ms / MS_PER_SECOND.toLong()
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    return when {
        hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, minutes)
        minutes > 0 ->
            stringResource(R.string.duration_minutes_seconds, minutes, seconds % SECONDS_PER_MINUTE)
        else -> stringResource(R.string.duration_seconds, seconds)
    }
}

private fun ClosedFloatingPointRange<Float>.toDelayRange(): DelayRange {
    fun snap(value: Float) =
        ((value / DELAY_STEP_MS).roundToLong() * DELAY_STEP_MS).coerceIn(0, DelayRange.MAX_MS)
    val min = snap(start)
    return DelayRange(min, snap(endInclusive).coerceAtLeast(min))
}
