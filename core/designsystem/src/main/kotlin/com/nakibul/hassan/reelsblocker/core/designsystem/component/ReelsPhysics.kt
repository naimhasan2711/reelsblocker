package com.nakibul.hassan.reelsblocker.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

// Movement that answers the finger (ADR-075): gliding pill, magnetic buttons, scroll tilt.
// All of it is off with "Reduce motion".

/**
 * The highlight behind the selected one of [count] equal cells. It glides to [index] with its leading
 * edge ahead of the trailing one, so it stretches on the way and settles back. Put it before the row
 * of cells, in the same box; [content] draws the pill.
 */
@Composable
fun BoxScope.GlidingPill(
    index: Int,
    count: Int,
    content: @Composable BoxScope.() -> Unit
) {
    val reduced = ReelsTokens.motion.reduced
    val start = remember { Animatable(index.toFloat()) }
    val end = remember { Animatable(index + 1f) }
    LaunchedEffect(index, reduced) {
        val to = index.toFloat()
        if (reduced) {
            start.snapTo(to)
            end.snapTo(to + 1f)
        } else {
            val forward = to > start.value
            val lead = spring<Float>(PILL_DAMPING, PILL_LEAD_STIFFNESS)
            val trail = spring<Float>(PILL_DAMPING, PILL_TRAIL_STIFFNESS)
            launch { start.animateTo(to, if (forward) trail else lead) }
            launch { end.animateTo(to + 1f, if (forward) lead else trail) }
        }
    }
    Box(Modifier.matchParentSize()) {
        Box(
            Modifier.layout { measurable, constraints ->
                val cell = constraints.maxWidth.toFloat() / count
                val width = ((end.value - start.value) * cell).roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative((start.value * cell).roundToInt(), 0)
                }
            },
            content = content
        )
    }
}

/** Leans the element a few dp towards a pressing finger or a hovering pointer; it springs back after. */
@Composable
fun Modifier.magnetic(enabled: Boolean = true): Modifier {
    if (!enabled || ReelsTokens.motion.reduced) return this
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val limit = with(LocalDensity.current) { MAGNET_LIMIT.dp.toPx() }
    return this
        // Outside the moving layer, so the pull doesn't feed back into the finger position. It only
        // watches (Final pass, nothing consumed): clicks and scrolling work as before.
        .pointerInput(limit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.first()
                    val hovering = event.type == PointerEventType.Enter || event.type == PointerEventType.Move
                    val near = change.pressed || hovering
                    val target =
                        if (near && event.type != PointerEventType.Exit) {
                            Offset(
                                ((change.position.x / size.width - HALF) * 2 * limit).coerceIn(-limit, limit),
                                ((change.position.y / size.height - HALF) * limit).coerceIn(-limit, limit)
                            )
                        } else {
                            Offset.Zero
                        }
                    scope.launch {
                        pull.animateTo(target, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))
                    }
                }
            }
        }.graphicsLayer {
            translationX = pull.value.x
            translationY = pull.value.y
        }
}

/** How fast the surrounding list scrolls, -1..1; null where cards don't tilt. */
internal val LocalScrollTilt = staticCompositionLocalOf<State<Float>?> { null }

/** Cards inside lean back slightly with the speed of [scroll], and level out when it stops. */
@Composable
fun ProvideScrollTilt(
    scroll: ScrollState,
    content: @Composable () -> Unit
) {
    val fullSpeed = with(LocalDensity.current) { TILT_FULL_SPEED.dp.toPx() }
    val tilt = remember { Animatable(0f) }
    val reduced = ReelsTokens.motion.reduced
    if (!reduced) {
        LaunchedEffect(scroll, fullSpeed) {
            snapshotFlow { scroll.isScrollInProgress }.collectLatest { scrolling ->
                if (scrolling) {
                    var position = scroll.value
                    var time = withFrameNanos { it }
                    while (true) {
                        val now = withFrameNanos { it }
                        val speed = (scroll.value - position) * NANOS_PER_SECOND / (now - time).coerceAtLeast(1L)
                        val target = (speed / fullSpeed).coerceIn(-1f, 1f)
                        tilt.snapTo(tilt.value + (target - tilt.value) * TILT_SMOOTHING)
                        position = scroll.value
                        time = now
                    }
                } else {
                    tilt.animateTo(0f, spring(TILT_DAMPING, Spring.StiffnessLow))
                }
            }
        }
    }
    CompositionLocalProvider(LocalScrollTilt provides if (reduced) null else tilt.asState(), content = content)
}

@Composable
internal fun Modifier.scrollTilt(): Modifier {
    val tilt = LocalScrollTilt.current ?: return this
    return graphicsLayer {
        rotationX = -MAX_TILT_DEGREES * tilt.value
        // Compose scales this by the screen density itself.
        cameraDistance = TILT_CAMERA
    }
}

private const val PILL_DAMPING = 0.82f
private const val PILL_LEAD_STIFFNESS = 700f
private const val PILL_TRAIL_STIFFNESS = 260f
private const val MAGNET_LIMIT = 7
private const val HALF = 0.5f
private const val TILT_FULL_SPEED = 2_600
private const val TILT_SMOOTHING = 0.3f
private const val TILT_DAMPING = 0.6f
private const val MAX_TILT_DEGREES = 5f
private const val TILT_CAMERA = 8f
private const val NANOS_PER_SECOND = 1_000_000_000f
