package com.nakibul.hassan.reelsblocker.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Protects the window this is composed in while it stays in composition (THREAT_MODEL S2, I4; ADR-062):
 * - FLAG_SECURE keeps it out of screenshots, screen recordings, casting and the recents thumbnail, so
 *   a PIN being typed can't be captured;
 * - hidden overlays (Android 12+) stop other apps from drawing over it to trick taps;
 * - touches that arrive while another window covers the view are dropped (tapjacking).
 * Use one per window: on a PIN or lock-management screen, or inside a PIN dialog.
 */
@Composable
fun SecureWindow() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.hostWindow()
        val filtered = view.filterTouchesWhenObscured
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window?.hideOverlays(true)
        view.filterTouchesWhenObscured = true
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            window?.hideOverlays(false)
            view.filterTouchesWhenObscured = filtered
        }
    }
}

/** The window [this] view draws in: a Compose dialog's own window, else the activity's. */
private fun View.hostWindow(): Window? =
    (this as? DialogWindowProvider)?.window
        ?: (parent as? DialogWindowProvider)?.window
        ?: context.findActivity()?.window

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/** Hides other apps' overlays (Android 12+). Never fatal: FLAG_SECURE and touch filtering still apply. */
private fun Window.hideOverlays(hide: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    try {
        setHideOverlayWindows(hide)
    } catch (ignored: SecurityException) {
        // HIDE_OVERLAY_WINDOWS missing from the merged manifest (should not happen in the app).
    }
}
