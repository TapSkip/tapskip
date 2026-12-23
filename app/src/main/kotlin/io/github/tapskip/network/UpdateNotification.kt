package io.github.tapskip.network

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import io.github.tapskip.R
import io.github.tapskip.core.SemanticVersion

/** The notification that announces a new version of TapSkip (F8). */
internal object UpdateNotification {
    private const val CHANNEL_ID = "updates"

    // 1 is the capture notification of the debug build.
    private const val NOTIFICATION_ID = 2

    /** Address of the release page of [version], built here and never read from an answer. */
    fun releaseUrl(version: SemanticVersion): String =
        "https://github.com/TapSkip/tapskip/releases/tag/${version.tag}"

    /** Announces [version]; returns `false` if the notifications of TapSkip are not allowed. */
    fun show(
        context: Context,
        version: SemanticVersion,
    ): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val openPage =
            PendingIntent.getActivity(
                context,
                0,
                Intent(Intent.ACTION_VIEW, releaseUrl(version).toUri()),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(context.getString(R.string.update_title, version.toString()))
                .setContentText(context.getString(R.string.update_notification_text))
                .setContentIntent(openPage)
                .setAutoCancel(true)
                .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }
}
