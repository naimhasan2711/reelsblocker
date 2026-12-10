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
 * PIN entry driven by [PinPromptState], as a liquid glass card in a [GlassDialog] (ADR-060).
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
    GlassDialog(onDismissRequest = onDismiss, scrollable = true) { cardGlass ->
        SecureWindow()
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
        PinDots(
            entered = pin.length,
            error = error != null && pin.isEmpty(),
            description = pluralStringResource(R.plurals.core_ui_pin_entered, pin.length, pin.length)
        )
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
