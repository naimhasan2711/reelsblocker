package com.nakibul.hassan.reelsblocker.blocker.service.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform

/**
 * Full-screen Blocked screen drawn as a `TYPE_ACCESSIBILITY_OVERLAY` window (brief §5A.3, ADR-010b).
 * Needs no extra permission and, unlike starting an activity from the service, isn't subject to
 * background-activity-launch or app-switch rules — on a real Android 17 device those silently
 * dropped the Blocked activity. Must be used from the main thread.
 */
class BlockedOverlay(private val service: AccessibilityService) {
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    val isShowing: Boolean get() = view != null

    /**
     * @param platform the app that was closed; the screen names it.
     * @param lockInfo polled once a second; the overlay closes itself when the lock ends.
     */
    fun show(
        platform: ShortsPlatform,
        lockInfo: () -> LockInfo?
    ) {
        if (view != null) return
        val lifecycleOwner = OverlayOwner()
        val compose =
            ComposeView(service).apply {
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    ReelsTheme {
                        BlockedOverlayContent(lockInfo = lockInfo, onClose = ::hide, platform = platform)
                    }
                }
            }
        val params =
            WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE
            )
        lifecycleOwner.start()
        windowManager.addView(compose, params)
        view = compose
        owner = lifecycleOwner
    }

    fun hide() {
        view?.let { windowManager.removeView(it) }
        owner?.stop()
        view = null
        owner = null
    }

    /** Minimal lifecycle + saved-state owner so Compose can run outside an activity. */
    private class OverlayOwner :
        LifecycleOwner,
        SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        fun start() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
