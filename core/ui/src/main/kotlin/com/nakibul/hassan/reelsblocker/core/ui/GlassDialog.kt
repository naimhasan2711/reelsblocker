package com.nakibul.hassan.reelsblocker.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassBackdrop
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBackdropGlass
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProvideGlassAccessibility
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSurface
import com.nakibul.hassan.reelsblocker.core.designsystem.component.rememberGlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * A liquid glass dialog window (ADR-060, ADR-061). A dialog opens in its own window, which glass can't
 * sample, so this copies the screen underneath (PixelCopy) and refracts that: the app's own cards and
 * text bend through the card's edges, like content through the navigation dock. Until the copy is
 * ready, or if it fails, the ember backdrop shows instead. Glass elements inside (keypad keys,
 * buttons) refract only the ember glow, so app text never shows through them. "Reduce transparency"
 * draws solid. Tapping outside the card or Back calls [onDismissRequest].
 *
 * [content] places the card and gets the glass state the card should refract. With [scrollable] the
 * whole layer scrolls (a tall card on a short screen); otherwise the card gets the window's height and
 * scrolls its own content.
 */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    scrollable: Boolean = false,
    content: @Composable BoxScope.(cardGlass: GlassState) -> Unit
) {
    val screen = rememberScreenCopy()
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        ProvideGlassAccessibility {
            val cardGlass = rememberGlassState()
            val elementGlass = rememberGlassState()
            Box(Modifier.fillMaxSize()) {
                ScreenBackdrop(
                    screen = screen,
                    cardGlass = cardGlass,
                    elementGlass = elementGlass,
                    modifier = Modifier.pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } }
                )
                CompositionLocalProvider(
                    LocalBackdropGlass provides elementGlass,
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface
                ) {
                    // The card settles in: a short fade and lift, so the glass reads as a layer on top.
                    val appear = remember { MutableTransitionState(false) }.apply { targetState = true }
                    AnimatedVisibility(
                        visibleState = appear,
                        enter =
                            fadeIn(tween(CARD_IN_MILLIS)) +
                                scaleIn(tween(CARD_IN_MILLIS), initialScale = CARD_START_SCALE),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    ) {
                        Box(
                            Modifier.fillMaxSize().padding(ReelsTokens.spacing.lg),
                            contentAlignment = Alignment.Center
                        ) { content(cardGlass) }
                    }
                }
            }
        }
    }
}

/**
 * Drop-in liquid glass replacement for Material's AlertDialog: same slots, same layout (icon, title,
 * text, then buttons at the end), on a glass card in a [GlassDialog].
 */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    GlassDialog(onDismissRequest) { cardGlass ->
        val colors = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        Column(
            modifier =
                modifier
                    .widthIn(max = CARD_MAX_WIDTH.dp)
                    .fillMaxWidth()
                    .glassSurface(cardGlass, DIALOG_RADIUS, frost = CARD_FROST)
                    // Taps on the card itself must not reach the backdrop, which dismisses.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(DIALOG_PADDING.dp)
        ) {
            if (icon != null) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = ReelsTokens.spacing.md)) {
                    CompositionLocalProvider(LocalContentColor provides colors.primary, content = icon)
                }
            }
            if (title != null) {
                Box(
                    Modifier
                        .align(if (icon != null) Alignment.CenterHorizontally else Alignment.Start)
                        .padding(bottom = ReelsTokens.spacing.md)
                        .semantics { heading() }
                ) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                        ProvideTextStyle(type.headlineSmall, title)
                    }
                }
            }
            if (text != null) {
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .align(Alignment.Start)
                        .padding(bottom = ReelsTokens.spacing.lg)
                ) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                        ProvideTextStyle(type.bodyMedium, text)
                    }
                }
            }
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.primary) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

internal const val CARD_RADIUS = 32
internal const val CARD_MAX_WIDTH = 420

/** Same light frost as the dock, so the screen underneath still bends visibly through the card. */
internal const val CARD_FROST = 18
private const val DIALOG_RADIUS = 28
private const val DIALOG_PADDING = 24
private const val CARD_IN_MILLIS = 260
private const val CARD_START_SCALE = 0.94f
private const val SCRIM_ALPHA = 0.28f

/**
 * What the glass refracts. The card ([cardGlass]) bends the copied screen, faded in over the ember
 * backdrop, under a light scrim. Elements on the card ([elementGlass]) bend only the ember glow.
 */
@Composable
private fun ScreenBackdrop(
    screen: ImageBitmap?,
    cardGlass: GlassState,
    elementGlass: GlassState,
    modifier: Modifier
) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
    Box(modifier.fillMaxSize().glassSource(cardGlass)) {
        Box(Modifier.fillMaxSize().glassSource(elementGlass)) {
            GlassBackdrop(Modifier.fillMaxSize()) {}
            Box(Modifier.fillMaxSize().background(scrim))
        }
        Crossfade(targetState = screen, animationSpec = tween(CARD_IN_MILLIS), label = "screen") { shot ->
            if (shot != null) {
                Image(shot, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
        }
        Box(Modifier.fillMaxSize().background(scrim))
    }
}

/** A copy of the activity window as it is now; null until ready, outside an activity, or on failure. */
@Composable
private fun rememberScreenCopy(): ImageBitmap? {
    val view = LocalView.current
    var copy by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(view) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val root = window.decorView
        if (root.width <= 0 || root.height <= 0) return@LaunchedEffect
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val ok =
            runCatching {
                suspendCancellableCoroutine { cont ->
                    PixelCopy.request(
                        window,
                        bitmap,
                        { result -> cont.resume(result == PixelCopy.SUCCESS) },
                        Handler(Looper.getMainLooper())
                    )
                }
            }.getOrDefault(false)
        if (ok) copy = bitmap.asImageBitmap() else bitmap.recycle()
    }
    return copy
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
