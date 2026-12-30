package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlinx.coroutines.launch

// Buttons whose press is part of the action (ADR-075): hold to confirm, and button to progress.

/**
 * Confirms only after being held for [holdMillis]: a fill crosses the button while the finger stays
 * down, and runs back if it lifts early. TalkBack, switch access and a keyboard can't hold, so for them
 * it is a normal button.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    holdMillis: Int = HOLD_MILLIS
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val confirm by rememberUpdatedState(onConfirm)
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    LaunchedEffect(enabled) { if (!enabled) fill.snapTo(0f) }
    val container = if (enabled) colors.primaryContainer else colors.onSurface.copy(alpha = DISABLED_FILL)
    Box(
        modifier =
            modifier
                .heightIn(min = ReelsTokens.spacing.minTouchTarget)
                .graphicsLayer {
                    // Gives a little under the finger as the fill builds up.
                    scaleX = 1f - HOLD_SQUEEZE * fill.value
                    scaleY = scaleX
                }.clip(CircleShape)
                .background(container)
                .drawWithContent {
                    drawRect(colors.primary, size = Size(size.width * fill.value, size.height), alpha = HOLD_FILL_ALPHA)
                    drawContent()
                }.pointerInput(enabled, holdMillis) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown()
                        val hold =
                            scope.launch {
                                val left = (holdMillis * (1f - fill.value)).toInt()
                                fill.animateTo(1f, tween(left, easing = LinearEasing))
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                confirm()
                                fill.animateTo(0f, tween(HOLD_RETURN_MILLIS))
                            }
                        waitForUpOrCancellation()
                        if (fill.value < 1f && hold.isActive) {
                            hold.cancel()
                            scope.launch { fill.animateTo(0f, tween(HOLD_RETURN_MILLIS)) }
                        }
                    }
                }.onKeyEvent {
                    val press = it.key == Key.Enter || it.key == Key.Spacebar || it.key == Key.DirectionCenter
                    if (enabled && press && it.type == KeyEventType.KeyUp) confirm()
                    press
                }.focusable(enabled)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    if (!enabled) disabled()
                    onClick {
                        if (enabled) confirm()
                        enabled
                    }
                }.padding(horizontal = ReelsTokens.spacing.xl, vertical = ReelsTokens.spacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) colors.onPrimaryContainer else colors.onSurface.copy(alpha = DISABLED_TEXT)
        )
    }
}

/** What a [ProgressButton] shows. */
enum class ButtonProgress { Idle, Running, Done, Failed }

/**
 * A button that becomes its own progress: it shrinks to a circle with a spinner while [progress] is
 * Running, shows a check or an error mark, and widens back to [text] when Idle. [statusText] is read
 * out while it isn't a button.
 */
@Composable
fun ProgressButton(
    text: String,
    progress: ButtonProgress,
    statusText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val motion = ReelsTokens.motion
    val idle = progress == ButtonProgress.Idle
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width by animateDpAsState(
            targetValue = if (idle) maxWidth else PROGRESS_SIZE.dp,
            animationSpec = if (motion.reduced) snap() else spring(PROGRESS_DAMPING, PROGRESS_STIFFNESS),
            label = "progressWidth"
        )
        Box(
            modifier =
                Modifier
                    .magnetic(idle)
                    .width(width)
                    .heightIn(min = PROGRESS_SIZE.dp)
                    .glass(PROGRESS_SIZE / 2, tint = colors.primary.copy(alpha = PROGRESS_GLASS))
                    .clip(CircleShape)
                    .then(
                        if (idle) {
                            Modifier.clickable(role = Role.Button, onClick = onClick)
                        } else {
                            Modifier.clearAndSetSemantics {
                                contentDescription = statusText
                                liveRegion = LiveRegionMode.Polite
                            }
                        }
                    ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = progress,
                transitionSpec = {
                    fadeIn(tween(motion.durationMedium)) togetherWith fadeOut(tween(motion.durationShort)) using
                        // Unclipped, or the label loses its ends while the button widens.
                        SizeTransform(clip = false)
                },
                contentAlignment = Alignment.Center,
                label = "progressContent"
            ) { shown ->
                when (shown) {
                    ButtonProgress.Idle ->
                        Text(
                            text,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onPrimary,
                            // One line even while the button is still narrow.
                            maxLines = 1,
                            softWrap = false
                        )

                    ButtonProgress.Running ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(ReelsSizes.icon),
                            color = colors.onPrimary,
                            strokeWidth = SPINNER_STROKE.dp
                        )

                    ButtonProgress.Done -> ProgressMark(ReelsIcons.Check)

                    ButtonProgress.Failed -> ProgressMark(ReelsIcons.Close)
                }
            }
        }
    }
}

@Composable
private fun ProgressMark(
    @DrawableRes icon: Int
) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(ReelsSizes.icon)
    )
}

private const val HOLD_MILLIS = 1_200
private const val HOLD_RETURN_MILLIS = 220
private const val HOLD_SQUEEZE = 0.04f
private const val HOLD_FILL_ALPHA = 0.55f
private const val DISABLED_FILL = 0.12f
private const val DISABLED_TEXT = 0.38f
private const val PROGRESS_SIZE = 56
private const val PROGRESS_GLASS = 0.88f
private const val PROGRESS_DAMPING = 0.78f
private const val PROGRESS_STIFFNESS = 380f
private const val SPINNER_STROKE = 2.5f
