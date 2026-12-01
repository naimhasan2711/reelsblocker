package com.nakibul.hassan.reelsblocker.core.domain.repository

import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import kotlinx.coroutines.flow.StateFlow

/** Implemented by `blocker:service`; observed by the home screen (F6). */
interface ProtectionHealthRepository {
    val health: StateFlow<ProtectionHealth>

    /** Re-reads system state (call when the app returns to the foreground: criterion 5, ≤ 1 s). */
    fun refresh()
}
