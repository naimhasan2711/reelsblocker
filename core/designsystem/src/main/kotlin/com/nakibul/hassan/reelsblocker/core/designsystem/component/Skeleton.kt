package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlinx.coroutines.delay

/**
 * Hands over from [skeleton] to [content] in place (ADR-075): the real screen fades and lifts in while
 * the placeholder fades out over it. The placeholder waits [SKELETON_DELAY_MILLIS] first, so the usual
 * near-instant load never flashes grey boxes.
 */
@Composable
fun SkeletonHandoff(
    loading: Boolean,
    skeleton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = ReelsTokens.motion
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(SKELETON_DELAY_MILLIS)
            late = true
        }
    }
    val handoff = tween<Float>(motion.durationMedium, easing = motion.emphasizedDecelerate)
    val shown by animateFloatAsState(if (loading) 0f else 1f, handoff, label = "handoff")
    val placeholder by animateFloatAsState(if (loading && late) 1f else 0f, handoff, label = "skeleton")
    Box(modifier) {
        if (!loading) {
            Box(
                Modifier.graphicsLayer {
                    alpha = shown
                    translationY = if (motion.reduced) 0f else (1f - shown) * HANDOFF_LIFT.dp.toPx()
                }
            ) { content() }
        }
        if (placeholder > 0f) {
            Box(Modifier.graphicsLayer { alpha = placeholder }.clearAndSetSemantics { }) { skeleton() }
        }
    }
}

/** One grey block of a skeleton with a soft light passing over it (still with "Reduce motion"). */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    radius: Int = SKELETON_RADIUS
) {
    val base = MaterialTheme.colorScheme.onSurface
    val still = ReelsTokens.motion.reduced
    val sweep by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MILLIS, easing = LinearEasing)),
        label = "shimmerSweep"
    )
    Box(
        modifier.clip(RoundedCornerShape(radius.dp)).drawBehind {
            drawRect(base.copy(alpha = SKELETON_ALPHA))
            if (!still) {
                val x = size.width * (sweep * 2 - HALF_WIDTH)
                drawRect(
                    Brush.linearGradient(
                        listOf(base.copy(alpha = 0f), base.copy(alpha = SHIMMER_ALPHA), base.copy(alpha = 0f)),
                        start = Offset(x - size.width * HALF_WIDTH, 0f),
                        end = Offset(x + size.width * HALF_WIDTH, 0f)
                    )
                )
            }
        }
    )
}

private const val SKELETON_DELAY_MILLIS = 120L
private const val HANDOFF_LIFT = 12
private const val SKELETON_RADIUS = 24
private const val SKELETON_ALPHA = 0.08f
private const val SHIMMER_ALPHA = 0.10f
private const val SHIMMER_MILLIS = 1_300
private const val HALF_WIDTH = 0.5f
