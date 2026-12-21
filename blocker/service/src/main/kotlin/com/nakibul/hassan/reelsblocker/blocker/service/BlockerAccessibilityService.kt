package com.nakibul.hassan.reelsblocker.blocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.app.ServiceCompat
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockAction
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockReason
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import com.nakibul.hassan.reelsblocker.blocker.service.alert.CheckProtectionAlert
import com.nakibul.hassan.reelsblocker.blocker.service.alert.KeepAliveNotification
import com.nakibul.hassan.reelsblocker.blocker.service.alert.ProtectionAlertNotifier
import com.nakibul.hassan.reelsblocker.blocker.service.overlay.BlockedOverlay
import com.nakibul.hassan.reelsblocker.blocker.service.overlay.LockInfo
import com.nakibul.hassan.reelsblocker.blocker.service.screen.AccessibilityScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.service.screen.AndroidNodeView
import com.nakibul.hassan.reelsblocker.blocker.service.screen.ClosableScreenQuery
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ApplicationScope
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.keepAliveOn
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Thin Android adapter (brief §3.1, §3.3, §5A). Observes target-package windows and performs global
 * actions; all decisions live in the pure engine behind [BlockerController]. It never reads,
 * stores or logs screen text beyond the in-memory engine evaluation (THREAT_MODEL I1).
 */
@AndroidEntryPoint
class BlockerAccessibilityService :
    AccessibilityService(),
    BlockerHost {
    @Inject lateinit var controller: BlockerController

    @Inject lateinit var alerts: ProtectionAlertNotifier

    @Inject lateinit var checkAlert: CheckProtectionAlert

    @Inject lateinit var keepAlive: KeepAliveNotification

    @Inject lateinit var preferences: PreferencesRepository

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    private val main = Handler(Looper.getMainLooper())
    private val overlay by lazy { BlockedOverlay(this) }
    private var lastToastAt = 0L
    private var keepAliveJob: Job? = null

    /** The latest display settings, for the Blocked screen. */
    @Volatile private var look: AppPreferences? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        controller.start(this)
        alerts.clear()
        keepAliveJob?.cancel()
        keepAliveJob =
            appScope.launch {
                preferences.preferences
                    .onEach { look = it }
                    .map { it.keepAliveOn(Build.MANUFACTURER) }
                    .distinctUntilChanged()
                    .collect { on -> main.post { setKeepAlive(on) } }
            }
    }

    /**
     * Runs the service in the foreground with a quiet notification (ADR-056), so phone makers'
     * battery managers are less likely to close it. Failures (a phone refusing it) are harmless.
     */
    private fun setKeepAlive(on: Boolean) {
        runCatching {
            if (on) {
                val type =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else {
                        0
                    }
                ServiceCompat.startForeground(this, KeepAliveNotification.NOTIFICATION_ID, keepAlive.build(), type)
            } else {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val packageName = event.packageName?.toString() ?: return
        val kind =
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> EventKind.WINDOW_STATE_CHANGED
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> EventKind.WINDOW_CONTENT_CHANGED
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> EventKind.VIEW_SCROLLED
                else -> return
            }
        val scroll = if (kind ==
            EventKind.VIEW_SCROLLED
        ) {
            ScrollInfo(event.fromIndex, event.toIndex, event.itemCount)
        } else {
            null
        }
        val delay = (SystemClock.uptimeMillis() - event.eventTime).coerceAtLeast(0)
        controller.onEvent(
            RawEvent(packageName, kind, scroll, delay, { event.source?.let(::viewIdOf) }, event.className?.toString())
        )
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        keepAliveJob?.cancel()
        setKeepAlive(false)
        controller.stop()
        // Unbound while protection is on (usually: switched off in Accessibility settings): tell the user.
        appScope.launch { checkAlert() }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        keepAliveJob?.cancel()
        if (overlay.isShowing) overlay.hide()
        controller.stop()
        super.onDestroy()
    }

    // region BlockerHost

    override fun setTargetPackages(packages: Set<String>) {
        main.post {
            val info = serviceInfo ?: return@post
            info.packageNames = packages.toTypedArray()
            serviceInfo = info
        }
    }

    override fun isFocused(packageName: String): Boolean =
        rootInActiveWindow?.packageName?.toString() == packageName && !isInPictureInPicture(packageName)

    override fun openScreen(packageName: String): ClosableScreenQuery? {
        // Screen off: nothing is being watched (and watch-time re-checks must not count it).
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive == false) return null
        val root = windowRootOf(packageName)
        if (root == null) {
            pictureInPicture(packageName)
            return null
        }
        return AccessibilityScreenQuery(AndroidNodeView(root))
    }

    /**
     * A floating player is never read: a vertical ad or a live stream there counted as a Short. Under
     * "pause all of YouTube" it is closed (media keys don't stop YouTube's ads), found on a Galaxy S9,
     * ADR-071. Android's own picture-in-picture window offers "dismiss" to accessibility services.
     */
    private fun pictureInPicture(packageName: String) {
        if (controller.locksAllOf(packageName)) main.post { closePictureInPicture() }
    }

    /** Closes every floating YouTube player; it sends few events, so a lock starting also calls this. */
    private fun closePictureInPicture() {
        windows.filter { it.isInPictureInPictureMode }.forEach { window ->
            val root = window.root ?: return@forEach
            val pkg = root.packageName?.toString() ?: return@forEach
            if (!controller.isYouTubeApp(pkg)) return@forEach
            val closed = root.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS.id)
            controller.logPictureInPicture(pkg, closed)
            if (!closed) pauseMedia()
        }
    }

    override fun perform(
        decision: BlockDecision,
        packageName: String,
        platform: ShortsPlatform?
    ) {
        val app = platform ?: ShortsPlatform.YouTube
        main.post {
            val focused = rootInActiveWindow?.packageName?.toString() == packageName
            if (decision.reason == BlockReason.ChannelBlocked) stopChannelVideo(packageName)
            when {
                // Picture-in-picture: silence it, but never cover the screen the user is actually using.
                !focused && isInPictureInPicture(packageName) -> pauseMedia()

                decision.action == BlockAction.LockApp -> lockApp(goHome = true, app)

                // Split screen / freeform: a global BACK would hit the other app (brief §5A.4).
                !focused -> lockApp(goHome = false, app)

                decision.action == BlockAction.Back -> performGlobalAction(GLOBAL_ACTION_BACK)

                decision.action == BlockAction.Home -> performGlobalAction(GLOBAL_ACTION_HOME)
            }
            when {
                decision.reason == BlockReason.ShortBlocked -> showFeedback(R.string.blocker_shorts_blocked_toast)

                decision.reason == BlockReason.ChannelBlocked -> showFeedback(R.string.blocker_channel_blocked_toast)

                // Shorts-only limits close the Short with BACK and no Blocked screen: say why, or
                // the Short just vanishing looks like a glitch (found on device, ADR-070).
                decision.action == BlockAction.Back && focused -> showFeedback(R.string.blocker_limit_reached_toast)
            }
        }
    }

    // endregion

    private fun isInPictureInPicture(packageName: String): Boolean =
        windows.any { window -> window.isInPictureInPictureMode && window.root?.packageName?.toString() == packageName }

    /** The window of [packageName]: the active one, or any other window except picture-in-picture (split screen). */
    private fun windowRootOf(packageName: String): AccessibilityNodeInfo? {
        rootInActiveWindow?.takeIf { it.packageName?.toString() == packageName }?.let { return it }
        return windows.firstNotNullOfOrNull { window ->
            window.takeUnless {
                it.isInPictureInPictureMode
            }?.root?.takeIf { it.packageName?.toString() == packageName }
        }
    }

    /**
     * Pause media, leave YouTube (unless split screen) and show the Blocked screen as an
     * accessibility overlay (brief §5A.3, ADR-010b).
     */
    private fun lockApp(
        goHome: Boolean,
        platform: ShortsPlatform
    ) {
        pauseMedia()
        // "Pause all of YouTube" (the only lock that goes home) also closes a floating YouTube player.
        if (goHome && platform == ShortsPlatform.YouTube) closePictureInPicture()
        if (goHome) performGlobalAction(GLOBAL_ACTION_HOME)
        overlay.show(platform, look) { currentLock(platform) }
    }

    /** The closed app's own lock (ADR-053), not YouTube's. */
    private fun currentLock(platform: ShortsPlatform): LockInfo? =
        (controller.states.of(platform) as? BlockingState.LockedOut)?.let {
            LockInfo(
                it.remaining,
                platform == ShortsPlatform.YouTube && it.action == LimitAction.LockAllYouTube,
                forChild = controller.forChild
            )
        }

    /**
     * A blocked channel's video keeps playing after BACK: YouTube shrinks it to the mini player, or
     * into a floating window when BACK leaves the app (device-verified on the vivo, ADR-073). Pause it
     * now, and once YouTube has moved it, close the floating window or the mini player, where it could
     * otherwise be played again without opening its page.
     */
    private fun stopChannelVideo(packageName: String) {
        pauseMedia()
        main.postDelayed({
            closePictureInPicture()
            closeMiniPlayer(packageName)
        }, FLOATING_PLAYER_DELAY_MS)
    }

    private fun closeMiniPlayer(packageName: String) {
        val root = windowRootOf(packageName) ?: return
        root
            .findAccessibilityNodeInfosByViewId("$packageName:id/$MINI_PLAYER_CLOSE")
            .firstOrNull { it.isVisibleToUser }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun pauseMedia() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
    }

    private fun showFeedback(@androidx.annotation.StringRes message: Int) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastToastAt < TOAST_INTERVAL_MS) return
        lastToastAt = now
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    @Suppress("DEPRECATION")
    private fun viewIdOf(node: AccessibilityNodeInfo): String? =
        node.viewIdResourceName.also {
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) node.recycle()
        }

    private companion object {
        const val TOAST_INTERVAL_MS = 3_000L
        const val FLOATING_PLAYER_DELAY_MS = 700L

        /** The mini player's close button (YouTube 21.50.522, vivo dump, ADR-073). */
        const val MINI_PLAYER_CLOSE = "modern_miniplayer_close"
    }
}
