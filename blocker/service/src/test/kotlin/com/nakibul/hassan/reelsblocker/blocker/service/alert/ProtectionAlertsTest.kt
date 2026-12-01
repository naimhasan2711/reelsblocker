package com.nakibul.hassan.reelsblocker.blocker.service.alert

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeProtectionHealthRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ProtectionAlertsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val running = ProtectionHealth(serviceEnabled = true, serviceRunning = true)

    @Test
    fun ruleAlertsOnlyWhenProtectionIsExpectedButNotWorking() {
        assertNull(ProtectionAlertRule.problem(protectionOn = false, alertsOn = true, health = ProtectionHealth()))
        assertNull(ProtectionAlertRule.problem(protectionOn = true, alertsOn = false, health = ProtectionHealth()))
        assertNull(ProtectionAlertRule.problem(protectionOn = true, alertsOn = true, health = running))
        assertEquals(ProtectionProblem.ServiceDisabled, ProtectionAlertRule.problem(true, true, ProtectionHealth()))
        assertEquals(
            ProtectionProblem.ServiceStopped,
            ProtectionAlertRule.problem(true, true, ProtectionHealth(serviceEnabled = true, serviceRunning = false))
        )
    }

    @Test
    fun checkPostsAndClearsTheNotification() =
        runTest {
            shadowOf(
                ApplicationProvider.getApplicationContext<android.app.Application>()
            ).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            val policies = FakePolicyRepository(BlockingPolicy(enabled = true))
            val health = FakeProtectionHealthRepository(ProtectionHealth())
            val check =
                CheckProtectionAlert(
                    policies,
                    FakePreferencesRepository(AppPreferences()),
                    health,
                    ProtectionAlertNotifier(context)
                )
            check()
            assertEquals(1, health.refreshes)
            val posted = shadowOf(manager).allNotifications.single()
            assertTrue(shadowOf(posted).contentText.contains("turned off"))
            assertEquals(ProtectionAlertNotifier.CHANNEL_ID, posted.channelId)
            health.state.value = running
            check()
            assertTrue(shadowOf(manager).allNotifications.isEmpty())
        }

    @Test
    fun nothingIsPostedWithoutPermission() =
        runTest {
            shadowOf(
                ApplicationProvider.getApplicationContext<android.app.Application>()
            ).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
            ProtectionAlertNotifier(context).show(ProtectionProblem.ServiceStopped)
            assertTrue(shadowOf(manager).allNotifications.isEmpty())
        }

    @Test
    fun watchdogIsScheduledOnceAsPeriodicWork() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        val workManager = WorkManager.getInstance(context)
        ProtectionWatchdogWorker.schedule(workManager)
        ProtectionWatchdogWorker.schedule(workManager)
        val infos = workManager.getWorkInfosForUniqueWork(ProtectionWatchdogWorker.UNIQUE_NAME).get()
        assertEquals(1, infos.size)
        assertTrue(infos.single().periodicityInfo != null)
    }
}
