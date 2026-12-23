package io.github.tapskip

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.net.toUri
import io.github.tapskip.network.MarkersWorker
import io.github.tapskip.service.MarkersLoader
import io.github.tapskip.service.ServiceStatus
import io.github.tapskip.settings.SettingsStore
import io.github.tapskip.ui.MainScreen
import io.github.tapskip.ui.OnboardingScreen
import io.github.tapskip.ui.TapSkipTheme
import kotlinx.coroutines.launch

/** Entry point of the user interface: the onboarding on first launch, then the main screen. */
class MainActivity : ComponentActivity() {
    // Read again on every return to the app: the user may have changed it in the system settings.
    private val serviceEnabled = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = SettingsStore(this)
        val appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        setContent {
            TapSkipTheme {
                val onboardingDone by settings.onboardingDone.collectAsState(initial = null)
                val scope = rememberCoroutineScope()
                when (onboardingDone) {
                    // Nothing to show until the flag is read: it takes a few milliseconds.
                    null -> Unit
                    false ->
                        OnboardingScreen(
                            serviceEnabled = serviceEnabled.value,
                            onOpenAppInfo = {
                                open(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        "package:$packageName".toUri(),
                                    ),
                                )
                            },
                            onOpenAccessibilitySettings = ::openAccessibilitySettings,
                            onFinish = { scope.launch { settings.setOnboardingDone() } },
                        )
                    true -> {
                        // Also while the service is off; not before the onboarding has said it.
                        LaunchedEffect(Unit) { MarkersWorker.followSetting(this@MainActivity) }
                        MainScreen(
                            settings = settings,
                            serviceEnabled = serviceEnabled.value,
                            appVersion = appVersion,
                            loadMarkers = { MarkersLoader(this@MainActivity).load() },
                            onOpenAccessibilitySettings = ::openAccessibilitySettings,
                            onOpenLink = { url -> open(Intent(Intent.ACTION_VIEW, url.toUri())) },
                        )
                    }
                }
            }
        }
    }

    private fun openAccessibilitySettings() {
        open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    override fun onResume() {
        super.onResume()
        serviceEnabled.value = ServiceStatus.isEnabled(this)
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // No browser or settings screen to open: nothing more TapSkip can do.
        }
    }
}
