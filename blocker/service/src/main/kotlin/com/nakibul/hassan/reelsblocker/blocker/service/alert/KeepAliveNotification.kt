package com.nakibul.hassan.reelsblocker.blocker.service.alert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.nakibul.hassan.reelsblocker.blocker.service.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The quiet, ongoing "Reels Blocker is on" notification (ADR-056). Showing it runs the blocker as a
 * foreground service, which phone makers' battery managers are much less likely to close.
 */
@Singleton
class KeepAliveNotification
@Inject
constructor(@ApplicationContext private val context: Context) {
    fun build(): Notification {
        ensureChannel()
        val launch =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        return NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(com.nakibul.hassan.reelsblocker.core.designsystem.R.drawable.ic_reels_shield)
            .setContentTitle(context.getString(R.string.blocker_keep_alive_title))
            .setContentText(context.getString(R.string.blocker_keep_alive_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(launch)
            .build()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.blocker_keep_alive_channel),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = context.getString(R.string.blocker_keep_alive_channel_description)
                setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "keep_alive"
        const val NOTIFICATION_ID = 2
    }
}
