package com.nakibul.hassan.reelsblocker.core.datastore

import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts

/* Mappers for the app preferences (prefs.pb) and PIN (pin.pb) files. */

internal fun StoredPreferences.toModel() =
    AppPreferences(
        onboardingCompleted = onboardingCompleted,
        dynamicColor = dynamicColor,
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        protectionAlerts = !protectionAlertsOff
    )

internal fun AppPreferences.toStored() =
    StoredPreferences(
        onboardingCompleted = onboardingCompleted,
        dynamicColor = dynamicColor,
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        protectionAlertsOff = !protectionAlerts
    )

internal fun StoredPin.attempts() = PinAttempts(failed = failedAttempts, lockedUntil = lockedUntil?.toModel())
