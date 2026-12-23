package io.github.tapskip.debug

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import io.github.tapskip.R
import io.github.tapskip.core.fixture.Anonymizer
import io.github.tapskip.core.fixture.Fixture
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Debug tools of the accessibility service: the screen capture of the regression fixtures.
 *
 * A notification offers to capture the YouTube screen 3 s later, which leaves time to close the
 * notification shade. The tree is anonymized in memory, then written to the app's private
 * storage, in `files/fixtures/`, where `adb exec-out run-as` can read it.
 *
 * @param service The running accessibility service.
 */
internal class DebugTools(
    private val service: AccessibilityService,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val notification = CaptureNotification(service)
    private var lastCheckAtMs = 0L
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed(::capture, CAPTURE_DELAY_MS)
            }
        }

    /** Shows the capture notification and listens to its action. */
    fun start() {
        service.registerReceiver(
            receiver,
            IntentFilter(CaptureNotification.ACTION_CAPTURE),
            Context.RECEIVER_NOT_EXPORTED,
        )
        notification.showIfMissing()
    }

    /** Puts the capture notification back if it went missing, checked every 2 s at most. */
    fun onEvent() {
        val now = SystemClock.uptimeMillis()
        if (now - lastCheckAtMs < CHECK_INTERVAL_MS) return
        lastCheckAtMs = now
        notification.showIfMissing()
    }

    /** Removes the notification and cancels a pending capture. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        service.unregisterReceiver(receiver)
        notification.cancel()
    }

    private fun capture() {
        val root = NodeCapture.youTubeRoot(service.windows)
        if (root == null) {
            toast(service.getString(R.string.debug_capture_no_youtube))
            return
        }
        val name = "capture-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val fixture =
            Fixture(
                youTubeVersion = youTubeVersion(),
                case = name,
                // No marker file exists yet: every text is masked.
                tree = Anonymizer(markers = null).anonymize(NodeCapture().capture(root)),
                expected = null,
            )
        val directory = File(service.filesDir, FIXTURES_DIRECTORY).apply { mkdirs() }
        File(directory, "$name.json").writeText(Fixture.encode(fixture))
        toast(service.getString(R.string.debug_capture_saved, "$name.json"))
    }

    private fun youTubeVersion(): String =
        try {
            service.packageManager.getPackageInfo(NodeCapture.YOUTUBE_PACKAGE, 0).versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } ?: UNKNOWN_VERSION

    private fun toast(message: String) {
        Toast.makeText(service, message, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 2_000L
        const val CAPTURE_DELAY_MS = 3_000L
        const val FIXTURES_DIRECTORY = "fixtures"
        const val UNKNOWN_VERSION = "unknown"
    }
}
