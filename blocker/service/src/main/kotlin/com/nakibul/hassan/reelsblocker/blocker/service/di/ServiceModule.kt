package com.nakibul.hassan.reelsblocker.blocker.service.di

import com.nakibul.hassan.reelsblocker.blocker.service.health.AccessibilityManagerProbe
import com.nakibul.hassan.reelsblocker.blocker.service.health.AccessibilityProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.blocker.service.health.BatteryExemptionProbe
import com.nakibul.hassan.reelsblocker.blocker.service.health.PowerManagerProbe
import com.nakibul.hassan.reelsblocker.blocker.service.health.ServiceEnabledProbe
import com.nakibul.hassan.reelsblocker.core.domain.repository.ProtectionHealthRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface ServiceModule {
    @Binds
    fun protectionHealth(impl: AccessibilityProtectionHealthRepository): ProtectionHealthRepository

    @Binds
    fun enabledProbe(impl: AccessibilityManagerProbe): ServiceEnabledProbe

    @Binds
    fun batteryProbe(impl: PowerManagerProbe): BatteryExemptionProbe
}
