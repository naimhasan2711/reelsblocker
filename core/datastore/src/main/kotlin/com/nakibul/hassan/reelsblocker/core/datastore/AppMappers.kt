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
        protectionAlerts = !protectionAlertsOff,
        keepAliveNotification =
            when (keepAlive) {
                KEEP_ALIVE_ON -> true
                KEEP_ALIVE_OFF -> false
                else -> null
            },
        recentsTipSeen = recentsTipSeen
    )

internal fun AppPreferences.toStored() =
    StoredPreferences(
        onboardingCompleted = onboardingCompleted,
        dynamicColor = dynamicColor,
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        protectionAlertsOff = !protectionAlerts,
        keepAlive =
            when (keepAliveNotification) {
                true -> KEEP_ALIVE_ON
                false -> KEEP_ALIVE_OFF
                null -> 0
            },
        recentsTipSeen = recentsTipSeen
    )

private const val KEEP_ALIVE_ON = 1
private const val KEEP_ALIVE_OFF = 2

internal fun StoredPin.attempts() = PinAttempts(failed = failedAttempts, lockedUntil = lockedUntil?.toModel())
