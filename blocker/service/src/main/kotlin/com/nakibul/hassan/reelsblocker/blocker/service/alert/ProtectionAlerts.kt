package com.nakibul.hassan.reelsblocker.blocker.service.alert

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nakibul.hassan.reelsblocker.blocker.service.R
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.ProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Why protection is not working while the user expects it to (F22). */
enum class ProtectionProblem { ServiceDisabled, ServiceStopped }

/**
 * Pure rule: alert only when protection is switched on, the user wants alerts, and the service is
 * disabled in settings or stopped by the system (OEM battery savers, crashes).
 */
object ProtectionAlertRule {
    fun problem(
        protectionOn: Boolean,
        alertsOn: Boolean,
        health: ProtectionHealth
    ): ProtectionProblem? =
        when {
            !protectionOn || !alertsOn -> null
            !health.serviceEnabled -> ProtectionProblem.ServiceDisabled
            !health.serviceRunning -> ProtectionProblem.ServiceStopped
            else -> null
        }
}

/**
 * Posts and clears the "protection is off" notification. When the service was switched off, tapping
 * it opens Android's Accessibility settings straight away (one tap fewer to fix it); when the phone
 * stopped it, tapping opens the app, whose banner explains the battery fix.
 */
@Singleton
class ProtectionAlertNotifier
@Inject
constructor(@ApplicationContext private val context: Context) {
    fun show(problem: ProtectionProblem) {
        if (!canPost()) return
        ensureChannel()
        val text =
            when (problem) {
                ProtectionProblem.ServiceDisabled -> R.string.blocker_alert_disabled
                ProtectionProblem.ServiceStopped -> R.string.blocker_alert_stopped
            }
        val target =
            when (problem) {
                ProtectionProblem.ServiceDisabled ->
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                ProtectionProblem.ServiceStopped ->
                    context.packageManager.getLaunchIntentForPackage(context.packageName)
            }
        val launch =
            target?.let {
                PendingIntent.getActivity(
                    context,
                    0,
                    it,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(com.nakibul.hassan.reelsblocker.core.designsystem.R.drawable.ic_reels_shield)
                .setContentTitle(context.getString(R.string.blocker_alert_title))
                .setContentText(context.getString(text))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(text)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(launch)
                .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post: nothing to show.
        }
    }

    fun clear() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun canPost(): Boolean {
        val permitted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        return permitted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.blocker_alert_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = context.getString(R.string.blocker_alert_channel_description) }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "protection_status"
        private const val NOTIFICATION_ID = 1
    }
}

/** Evaluates the rule against current state and shows or clears the alert. */
class CheckProtectionAlert
@Inject
constructor(
    private val policies: PolicyRepository,
    private val preferences: PreferencesRepository,
    private val health: ProtectionHealthRepository,
    private val notifier: ProtectionAlertNotifier
) {
    suspend operator fun invoke() {
        health.refresh()
        val problem =
            ProtectionAlertRule.problem(
                protectionOn = policies.policy.first().enabled,
                alertsOn = preferences.preferences.first().protectionAlerts,
                health = health.health.value
            )
        if (problem == null) notifier.clear() else notifier.show(problem)
    }
}
