package io.github.tapskip

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.net.toUri
import io.github.tapskip.service.MarkersLoader
import io.github.tapskip.service.ServiceStatus
import io.github.tapskip.settings.SettingsStore
import io.github.tapskip.ui.MainScreen
import io.github.tapskip.ui.TapSkipTheme

/** Entry point of the app's user interface: the main screen. */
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
                MainScreen(
                    settings = settings,
                    serviceEnabled = serviceEnabled.value,
                    appVersion = appVersion,
                    loadMarkersVersion = { MarkersLoader(this).load()?.markersVersion },
                    onOpenAccessibilitySettings = {
                        open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenLink = { url -> open(Intent(Intent.ACTION_VIEW, url.toUri())) },
                )
            }
        }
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
