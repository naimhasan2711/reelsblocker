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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GLASS_ACCENT_ALPHA
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassBackdrop
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBackdropGlass
import com.nakibul.hassan.reelsblocker.core.designsystem.component.PinDots
import com.nakibul.hassan.reelsblocker.core.designsystem.component.PinPad
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProvideGlassAccessibility
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glass
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSurface
import com.nakibul.hassan.reelsblocker.core.designsystem.component.rememberGlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.PinPromptError
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Longest PIN the pad accepts; matches the domain rule (4–8 digits). */
const val MAX_PIN_LENGTH = 8
const val MIN_PIN_LENGTH = 4

/**
 * PIN entry driven by [PinPromptState], as liquid glass like the navigation dock (ADR-060). A dialog
 * opens in its own window, which glass can't sample, so the prompt copies the screen underneath
 * (PixelCopy) and refracts that: the app's own cards and text bend through the card's edges. Until the
 * copy is ready, or if it fails, the ember backdrop shows instead. "Reduce transparency" draws solid.
 * Typed digits stay in this composable only and are cleared after every attempt; a wrong PIN gives
 * haptic feedback and a spoken message.
 */
@Composable
fun PinPromptDialog(
    state: PinPromptState,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(R.string.core_ui_pin_title),
    body: String? = stringResource(R.string.core_ui_pin_body)
) {
    if (!state.visible) return
    var pin by rememberSaveable { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.error) {
        pin = ""
        if (state.error != null) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    val screen = rememberScreenCopy()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        ProvideGlassAccessibility {
            val cardGlass = rememberGlassState()
            val keyGlass = rememberGlassState()
            Box(Modifier.fillMaxSize()) {
                ScreenBackdrop(screen, cardGlass, keyGlass)
                CompositionLocalProvider(
                    LocalBackdropGlass provides keyGlass,
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground
                ) {
                    // The card settles in: a short fade and lift, so the glass reads as a layer over the light.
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
                                .verticalScroll(rememberScrollState())
                    ) {
                        Box(
                            Modifier.fillMaxSize().padding(ReelsTokens.spacing.lg),
                            contentAlignment = Alignment.Center
                        ) {
                            PinGlassCard(title = title, glass = cardGlass) {
                                PinEntry(
                                    pin = pin,
                                    error = state.error,
                                    body = body,
                                    onChange = { pin = it },
                                    onConfirm = { onSubmit(pin) }
                                )
                                TextButton(onClick = onDismiss) { Text(stringResource(R.string.core_ui_cancel)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The PIN glass card: key badge, title, then [content]. Shared by the PIN prompt and PIN setup.
 * [glass] is what the card refracts; by default the window's ember backdrop.
 */
@Composable
fun PinGlassCard(
    title: String,
    modifier: Modifier = Modifier,
    glass: GlassState? = LocalBackdropGlass.current,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .widthIn(max = CARD_MAX_WIDTH.dp)
                .fillMaxWidth()
                .then(
                    if (glass != null) {
                        Modifier.glassSurface(glass, CARD_RADIUS, frost = CARD_FROST)
                    } else {
                        Modifier.glass(CARD_RADIUS)
                    }
                )
                .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        IconBadge(
            icon = ReelsIcons.Key,
            container = colors.primary.copy(alpha = GLASS_ACCENT_ALPHA),
            content = colors.primary
        )
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        content()
    }
}

private const val CARD_RADIUS = 32
private const val CARD_MAX_WIDTH = 420
private const val CARD_IN_MILLIS = 260
private const val CARD_START_SCALE = 0.94f

/** Same light frost as the dock, so the screen underneath still bends visibly through the card. */
private const val CARD_FROST = 18
private const val SCRIM_ALPHA = 0.28f

/**
 * What the glass refracts. The card ([cardGlass]) bends the copied screen, faded in over the ember
 * backdrop, under a light scrim. The keypad keys ([keyGlass]) bend only the ember glow, so app text
 * doesn't show through the digits and the keypad stays calm.
 */
@Composable
private fun ScreenBackdrop(
    screen: ImageBitmap?,
    cardGlass: GlassState,
    keyGlass: GlassState
) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)
    Box(Modifier.fillMaxSize().glassSource(cardGlass)) {
        Box(Modifier.fillMaxSize().glassSource(keyGlass)) {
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

/** Dots, message and keypad. Reused by the PIN setup screen. */
@Composable
fun PinEntry(
    pin: String,
    error: PinPromptError?,
    body: String?,
    onChange: (String) -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locked = error is PinPromptError.LockedOut
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.lg)
    ) {
        val message = error?.let { pinErrorText(it) } ?: body
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (error !=
                    null
                ) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        PinDots(entered = pin.length, error = error != null && pin.isEmpty())
        PinPad(
            onDigit = { if (!locked && pin.length < MAX_PIN_LENGTH) onChange(pin + it) },
            onBackspace = { onChange(pin.dropLast(1)) },
            onConfirm = onConfirm,
            backspaceLabel = stringResource(R.string.core_ui_pin_backspace),
            confirmLabel = stringResource(R.string.core_ui_pin_confirm),
            confirmEnabled = !locked && pin.length >= MIN_PIN_LENGTH
        )
    }
}

@Composable
private fun pinErrorText(error: PinPromptError): String =
    when (error) {
        is PinPromptError.Wrong ->
            pluralStringResource(R.plurals.core_ui_pin_wrong, error.attemptsBeforeLockout, error.attemptsBeforeLockout)

        is PinPromptError.LockedOut -> stringResource(R.string.core_ui_pin_locked, readableDuration(error.remaining))
    }
