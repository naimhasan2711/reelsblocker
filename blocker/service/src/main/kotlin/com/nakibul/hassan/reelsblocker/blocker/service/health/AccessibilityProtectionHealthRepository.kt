package com.nakibul.hassan.reelsblocker.blocker.service.health

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import com.nakibul.hassan.reelsblocker.blocker.service.BlockerAccessibilityService
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ApplicationScope
import com.nakibul.hassan.reelsblocker.core.domain.repository.ProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Is our service enabled in system settings? Separate so tests can fake it. */
fun interface ServiceEnabledProbe {
    fun isEnabled(): Boolean
}

class AccessibilityManagerProbe
@Inject
constructor(@ApplicationContext private val context: Context) :
    ServiceEnabledProbe {
    override fun isEnabled(): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any {
                val info = it.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == BlockerAccessibilityService::class.java.name
            }
    }
}

/** Is the app exempt from battery optimization? Separate so tests can fake it. */
fun interface BatteryExemptionProbe {
    fun isExempt(): Boolean
}

class PowerManagerProbe
@Inject
constructor(@ApplicationContext private val context: Context) :
    BatteryExemptionProbe {
    override fun isExempt(): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
}

/**
 * Combines "enabled in settings" (re-read on [refresh] and whenever the service connects or
 * disconnects) with the service's runtime health (F6, acceptance criterion 5).
 */
@Singleton
class AccessibilityProtectionHealthRepository
@Inject
constructor(
    private val probe: ServiceEnabledProbe,
    private val battery: BatteryExemptionProbe,
    tracker: ServiceHealthTracker,
    @ApplicationScope scope: CoroutineScope
) : ProtectionHealthRepository {
    private val enabled = MutableStateFlow(probe.isEnabled())
    private val batteryExempt = MutableStateFlow(battery.isExempt())

    override val health: StateFlow<ProtectionHealth> =
        combine(enabled, batteryExempt, tracker.runtime) { isEnabled, exempt, runtime ->
            ProtectionHealth(
                serviceEnabled = isEnabled || runtime.running,
                serviceRunning = runtime.running,
                detectionNeedsUpdate = runtime.detectionNeedsUpdate,
                evaluationP95 = runtime.evaluationP95,
                batteryRestricted = !exempt
            )
        }.stateIn(scope, SharingStarted.Eagerly, ProtectionHealth(serviceEnabled = enabled.value))

    override fun refresh() {
        enabled.value = probe.isEnabled()
        batteryExempt.value = battery.isExempt()
    }
}
