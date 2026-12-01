package com.nakibul.hassan.reelsblocker.core.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ApplicationScope
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.shareIn

/**
 * Clock / time-zone / date change broadcasts (brief §4.2 anti-bypass). The receiver is registered
 * only while someone collects and is not exported; the system still delivers its own broadcasts.
 */
@Singleton
class BroadcastTimeChangeSignal
@Inject
constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope
) : TimeChangeSignal {
    override val changes: Flow<Unit> =
        callbackFlow {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent
                    ) {
                        if (intent.action in ACTIONS) trySend(Unit)
                    }
                }
            val filter = IntentFilter().apply { ACTIONS.forEach(::addAction) }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            awaitClose { context.unregisterReceiver(receiver) }
        }.shareIn(scope, SharingStarted.WhileSubscribed())

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED)
    }
}
