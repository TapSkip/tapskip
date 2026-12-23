package io.github.tapskip.debug

import android.Manifest
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Regression test of the capture notification that did not come back once missing. */
@RunWith(AndroidJUnit4::class)
class CaptureNotificationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notification = CaptureNotification(context)

    @Before
    fun allowNotifications() {
        instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName,
            Manifest.permission.POST_NOTIFICATIONS,
        )
        notification.cancel()
        awaitCount(0)
    }

    @After
    fun removeNotification() {
        notification.cancel()
    }

    @Test
    fun comesBackOnceDismissed() {
        notification.showIfMissing()
        awaitCount(1)
        manager.cancelAll()
        awaitCount(0)

        notification.showIfMissing()

        awaitCount(1)
    }

    @Test
    fun staysTheSameWhenAlreadyShown() {
        notification.showIfMissing()
        awaitCount(1)
        val postedAt = shown().single().postTime

        notification.showIfMissing()
        SystemClock.sleep(POLL_MS)

        assertEquals(postedAt, shown().single().postTime)
    }

    private fun shown() =
        manager.activeNotifications.filter { it.id == CaptureNotification.NOTIFICATION_ID }

    // The system posts and removes notifications asynchronously.
    private fun awaitCount(expected: Int) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MS
        while (shown().size != expected && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(POLL_MS)
        }
        assertEquals(expected, shown().size)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
        const val POLL_MS = 100L
    }
}
