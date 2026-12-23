package io.github.tapskip.debug

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.tapskip.R

/**
 * The permanent notification of the debug build, which carries the screen capture action.
 *
 * @param context The running accessibility service, or any context of the app.
 */
internal class CaptureNotification(
    private val context: Context,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /**
     * Shows the notification unless it is already there or the notifications are not allowed.
     *
     * To call again regularly: the permission may be granted after the service started, and since
     * Android 14 the user can swipe away an ongoing notification. Neither is announced to the app.
     */
    fun showIfMissing() {
        if (!manager.areNotificationsEnabled()) return
        if (manager.activeNotifications.any { it.id == NOTIFICATION_ID }) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.debug_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.notify(NOTIFICATION_ID, build())
    }

    /** Removes the notification. */
    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }

    private fun build() =
        NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(context.getString(R.string.debug_notification_title))
            .setContentText(context.getString(R.string.debug_notification_text))
            .setOngoing(true)
            .addAction(
                0,
                context.getString(R.string.debug_action_capture),
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(ACTION_CAPTURE).setPackage(context.packageName),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            ).build()

    companion object {
        /** Broadcast sent by the capture action. */
        const val ACTION_CAPTURE = "io.github.tapskip.debug.CAPTURE"

        /** Id of the notification. */
        const val NOTIFICATION_ID = 1

        private const val CHANNEL_ID = "debug"
    }
}
