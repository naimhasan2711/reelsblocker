package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * A heart filled with liquid up to [level] (0..1), with a slow wave on the surface (ADR-075). It fills
 * when it appears, and a tap makes it pop and slosh; the tap does nothing else. Still and flat with
 * "Reduce motion".
 */
@Composable
fun LiquidHeart(
    level: Float,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = ReelsSizes.badgeLarge
) {
    val colors = MaterialTheme.colorScheme
    val reduced = ReelsTokens.motion.reduced
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }
    val slosh = remember { Animatable(0f) }
    LaunchedEffect(level, reduced) {
        val to = level.coerceIn(0f, 1f)
        if (reduced) fill.snapTo(to) else fill.animateTo(to, spring(FILL_DAMPING, Spring.StiffnessVeryLow))
    }
    val phase by rememberInfiniteTransition(label = "heart").animateFloat(
        initialValue = 0f,
        targetValue = 2 * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(WAVE_MILLIS, easing = LinearEasing)),
        label = "heartWave"
    )
    val splash = {
        scope.launch {
            pop.snapTo(POP_FROM)
            pop.animateTo(1f, spring(POP_DAMPING, Spring.StiffnessMediumLow))
        }
        scope.launch {
            slosh.snapTo(1f)
            slosh.animateTo(0f, tween(SLOSH_MILLIS))
        }
        Unit
    }
    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = description }
            .pointerInput(reduced) { if (!reduced) detectTapGestures { splash() } }
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
    ) {
        val heart = heartPath(this.size)
        clipPath(heart) {
            drawRect(colors.onSurface.copy(alpha = EMPTY_ALPHA))
            val height = this.size.height
            val wave = if (reduced) 0f else height * (WAVE_HEIGHT + SLOSH_HEIGHT * slosh.value)
            // Full and empty hearts stay full and empty: the wave can't cross the edges.
            val surface = height * (1f - fill.value) - if (fill.value >= FULL) wave else 0f
            val light = lerp(colors.primary, Color.White, LIQUID_LIGHTEN)
            if (fill.value > 0f) {
                drawPath(
                    wavePath(this.size, surface, wave, -phase),
                    colors.primary.copy(alpha = BACK_WAVE_ALPHA)
                )
                drawPath(
                    wavePath(this.size, surface, wave, phase),
                    Brush.verticalGradient(listOf(light, colors.primary), startY = surface, endY = height)
                )
            }
        }
        drawPath(heart, colors.primary, style = Stroke(OUTLINE.dp.toPx()))
    }
}

private fun heartPath(size: Size): Path {
    val w = size.width
    val h = size.height
    return Path().apply {
        moveTo(w * 0.5f, h * 0.90f)
        cubicTo(w * 0.12f, h * 0.62f, w * 0.06f, h * 0.44f, w * 0.06f, h * 0.33f)
        cubicTo(w * 0.06f, h * 0.18f, w * 0.17f, h * 0.10f, w * 0.29f, h * 0.10f)
        cubicTo(w * 0.38f, h * 0.10f, w * 0.46f, h * 0.15f, w * 0.5f, h * 0.24f)
        cubicTo(w * 0.54f, h * 0.15f, w * 0.62f, h * 0.10f, w * 0.71f, h * 0.10f)
        cubicTo(w * 0.83f, h * 0.10f, w * 0.94f, h * 0.18f, w * 0.94f, h * 0.33f)
        cubicTo(w * 0.94f, h * 0.44f, w * 0.88f, h * 0.62f, w * 0.5f, h * 0.90f)
        close()
    }
}

/** The liquid below a sine surface at [top], [amplitude] high. */
private fun wavePath(
    size: Size,
    top: Float,
    amplitude: Float,
    phase: Float
): Path =
    Path().apply {
        moveTo(0f, size.height)
        for (step in 0..WAVE_STEPS) {
            val x = size.width * step / WAVE_STEPS
            lineTo(x, top + amplitude * sin(2 * PI.toFloat() * step / WAVE_STEPS + phase))
        }
        lineTo(size.width, size.height)
        close()
    }

private const val FILL_DAMPING = 0.7f
private const val POP_FROM = 0.8f
private const val POP_DAMPING = 0.35f
private const val SLOSH_MILLIS = 1_100
private const val WAVE_MILLIS = 2_600
private const val WAVE_STEPS = 24
private const val WAVE_HEIGHT = 0.035f
private const val SLOSH_HEIGHT = 0.09f
private const val FULL = 0.99f
private const val EMPTY_ALPHA = 0.08f
private const val BACK_WAVE_ALPHA = 0.45f
private const val LIQUID_LIGHTEN = 0.35f
private const val OUTLINE = 2
